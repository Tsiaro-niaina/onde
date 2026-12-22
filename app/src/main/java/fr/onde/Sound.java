package fr.onde;

import android.media.*;
import java.io.*;
import java.nio.*;
import java.util.concurrent.locks.LockSupport;

final class Sound extends Thread {
  volatile boolean active = true, recording;
  volatile int command, skips, delay, queued, lost, bufferFrames;
  volatile long lastFrame;
  volatile String error;
  private final int rate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
  private final int frames = Math.max(96, rate / 250);
  private final byte[][] ring = new byte[256][frames * 2];
  private volatile int head, tail;
  private Thread writer;

  volatile boolean sleeping;
  private volatile long handTime;

  void publish(int cmd, long stamp, boolean present) {
    command = cmd;
    lastFrame = stamp;
    if (present || cmd != 0) {
      handTime = stamp;
      if (sleeping) LockSupport.unpark(this);
    }
  }

  void shutdown() {
    active = false;
    recording = false;
    LockSupport.unpark(this);
  }

  public void run() {
    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
    AudioTrack track = null;
    try {
      ByteBuffer state = ByteBuffer.allocateDirect(256),
          pcm = ByteBuffer.allocateDirect(frames * 2);
      track =
          new AudioTrack.Builder()
              .setAudioAttributes(
                  new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
              .setAudioFormat(
                  new AudioFormat.Builder()
                      .setSampleRate(rate)
                      .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                      .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                      .build())
              .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
              .setBufferSizeInBytes(
                  Math.max(
                      frames * 8,
                      AudioTrack.getMinBufferSize(
                          rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)))
              .build();
      bufferFrames = track.setBufferSizeInFrames(frames * 3);
      boolean running = false;
      long sent = 0, seen = 0;
      int tick = 0;
      while (active) {
        // Suspend only after release, never during a WAV. Announce sleep
        // before the second check so a concurrent wake cannot be lost.
        if (Policy.rest(System.nanoTime(), handTime, recording)) {
          sleeping = true;
          if (running) {
            track.pause();
            track.flush();
            running = false;
            queued = 0;
            sent = 0;
            delay = 0;
          }
          while (active && Policy.rest(System.nanoTime(), handTime, recording))
            LockSupport.park(this);
          sleeping = false;
          continue;
        }
        long stamp = lastFrame, now = System.nanoTime();
        if (stamp != seen) {
          delay = (int) ((now - stamp) / 1000000);
          seen = stamp;
        }
        Main.render(state, pcm, frames, rate, now - stamp < 450000000L ? command : 0);
        pcm.clear();
        if (recording) {
          if (head - tail < 256) {
            pcm.get(ring[head & 255]);
            head++;
            pcm.rewind();
          } else lost++;
        }
        while (active && pcm.hasRemaining()) {
          // Prime the stream before playback. Never block on an unstarted track.
          int n =
              track.write(
                  pcm,
                  pcm.remaining(),
                  running ? AudioTrack.WRITE_BLOCKING : AudioTrack.WRITE_NON_BLOCKING);
          if (!running && n >= 0 && (n == 0 || sent + n / 2 >= 2L * frames)) {
            track.play();
            running = true;
            if (n == 0) continue;
          }
          if (n <= 0) throw new IllegalStateException("AudioTrack " + n);
          sent += n / 2;
        }
        if (++tick % 32 == 0) {
          int count = track.getUnderrunCount();
          if (count > skips && bufferFrames > 0 && bufferFrames < frames * 4)
            bufferFrames = track.setBufferSizeInFrames(frames * 4);
          skips = count;
          queued =
              (int)
                  ((sent - Integer.toUnsignedLong(track.getPlaybackHeadPosition())) * 1000 / rate);
        }
      }
    } catch (Exception ex) {
      error = ex.toString();
      active = false;
    } finally {
      if (track != null) track.release();
      recording = false;
    }
  }

  static void le(RandomAccessFile f, int n) throws IOException {
    f.writeInt(Integer.reverseBytes(n));
  }

  void record(File file) {
    if (recording) {
      recording = false;
      return;
    }
    if (writer != null && writer.isAlive()) return;
    tail = head;
    lost = 0;
    recording = true;
    LockSupport.unpark(this);
    writer =
        new Thread(
            () -> {
              try (RandomAccessFile f = new RandomAccessFile(file, "rw")) {
                f.setLength(0);
                f.writeBytes("RIFF");
                le(f, 0);
                f.writeBytes("WAVEfmt ");
                le(f, 16);
                le(f, 65537);
                le(f, rate);
                le(f, rate * 2);
                le(f, 16 << 16 | 2);
                f.writeBytes("data");
                le(f, 0);
                while (recording || tail != head) {
                  if (tail == head) {
                    Thread.sleep(12);
                    continue;
                  }
                  f.write(ring[tail & 255]);
                  tail++;
                  if (f.length() > 2000000000L) recording = false;
                }
                int n = (int) f.length();
                f.seek(4);
                le(f, n - 8);
                f.seek(40);
                le(f, n - 44);
              } catch (Exception ex) {
                error = ex.toString();
                recording = false;
              }
            },
            "WAV");
    writer.start();
  }
}
