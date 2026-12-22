package fr.onde;

import android.media.AudioTrack;
import java.io.*;
import java.nio.file.Files;
import java.util.function.BooleanSupplier;

class AudioTest {
  static void await(BooleanSupplier goal) throws InterruptedException {
    long deadline = System.nanoTime() + 4000000000L;
    while (!goal.getAsBoolean()) {
      if (System.nanoTime() > deadline) throw new AssertionError("timeout");
      Thread.sleep(10);
    }
  }

  public static void main(String[] args) throws Exception {
    System.loadLibrary("onde");
    Sound s = new Sound();
    File f = Files.createTempFile("onde-test-", ".wav").toFile();
    f.deleteOnExit();
    int chord = 17 | (127 << 16) | (127 << 24);
    s.start();
    try {
      await(() -> s.sleeping);
      s.publish(chord, System.nanoTime(), true);
      await(() -> AudioTrack.audible > 4);
      AudioTrack.underruns = 1;
      await(() -> s.bufferFrames == 768);
      s.publish(0, System.nanoTime(), false);
      await(() -> s.sleeping && AudioTrack.pauses == 1);
      int previous = AudioTrack.audible;
      s.record(f);
      await(() -> AudioTrack.starts == 2 && f.length() > 44);
      s.publish(chord, System.nanoTime(), true);
      await(() -> AudioTrack.audible > previous + 4);
      s.record(f);
      try (RandomAccessFile wav = new RandomAccessFile(f, "r")) {
        await(
            () -> {
              try {
                wav.seek(40);
                return Integer.reverseBytes(wav.readInt()) == wav.length() - 44;
              } catch (IOException ex) {
                throw new AssertionError(ex);
              }
            });
        wav.seek(0);
        assert wav.readInt() == 0x52494646;
        assert Integer.reverseBytes(wav.readInt()) == wav.length() - 8;
      }
      assert s.error == null && s.lost == 0;
    } finally {
      s.shutdown();
      s.join(1000);
    }
    assert !s.isAlive();
    System.out.println("PCM, veille, reprise, écriture WAV simulées OK");
  }
}
