package android.media;

import java.nio.ByteBuffer;
import java.util.concurrent.locks.LockSupport;

// Host-only PCM sink. Emulates short writes and back pressure; no hardware timings.
public class AudioTrack {
  public static final int PERFORMANCE_MODE_LOW_LATENCY = 1,
      WRITE_BLOCKING = 0,
      WRITE_NON_BLOCKING = 1;

  public static int getNativeOutputSampleRate(int s) {
    return 48000;
  }

  public static int getMinBufferSize(int rate, int channels, int encoding) {
    return 768;
  }

  public static class Builder {
    public Builder setAudioAttributes(AudioAttributes a) {
      return this;
    }

    public Builder setAudioFormat(AudioFormat f) {
      return this;
    }

    public Builder setPerformanceMode(int m) {
      return this;
    }

    public Builder setBufferSizeInBytes(int b) {
      return this;
    }

    public AudioTrack build() {
      return new AudioTrack();
    }
  }

  public static volatile int audible, starts, pauses, underruns;
  private int written;
  private boolean playing;

  public int setBufferSizeInFrames(int n) {
    return n;
  }

  public void play() {
    assert written >= 384;
    playing = true;
    starts++;
  }

  public void pause() {
    playing = false;
    pauses++;
  }

  public void flush() {
    written = 0;
  }

  public void release() {}

  public int getUnderrunCount() {
    return underruns;
  }

  public int getPlaybackHeadPosition() {
    return Math.max(0, written - 576);
  }

  public int write(ByteBuffer b, int len, int mode) {
    assert playing == (mode == WRITE_BLOCKING);
    if (playing) LockSupport.parkNanos(1000000);
    int n = Math.min(192, len);
    boolean nonzero = false;
    for (int i = 0; i < n; i++) nonzero |= b.get() != 0;
    if (nonzero) audible++;
    written += n / 2;
    return n;
  }
}
