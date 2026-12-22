package fr.onde;

import java.nio.*;

class Main {
  static native long gesture(
      ByteBuffer state,
      ByteBuffer hands,
      boolean swap,
      int key,
      int patch,
      long ms,
      float aspect,
      int shift);

  static native void render(ByteBuffer state, ByteBuffer pcm, int frames, int rate, int command);

  static native void convert(
      ByteBuffer y,
      ByteBuffer u,
      ByteBuffer v,
      ByteBuffer out,
      int w,
      int h,
      int ys,
      int cs,
      int stride,
      int rotation);

  static ByteBuffer buf(int n) {
    return ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder());
  }

  public static void main(String[] args) {
    System.loadLibrary("onde");
    ByteBuffer gate = buf(64), hand = buf(336), synth = buf(256), pcm = buf(384);
    for (int i = 0; i < 84; i++) hand.putFloat(i * 4, i % 42 == 17 ? 0.1f : 0.5f);
    hand.putFloat(4, 0.7f);
    hand.putFloat(43 * 4, 0.7f);
    assert (gesture(gate, hand, false, 0, 0, 0, 1f, 0) & 65535) == 17;
    int command = (int) gesture(gate, hand, false, 0, 0, 40, 1f, 0);
    assert (command & 65535) == 17;
    render(synth, pcm, 192, 48000, command);
    int peak = 0;
    for (int i = 0; i < 384; i += 2) peak = Math.max(peak, Math.abs(pcm.getShort(i)));
    assert peak > 10;
    ByteBuffer y = buf(6), uv = buf(1), dst = buf(16);
    y.put(0, (byte) 235);
    uv.put(0, (byte) 128);
    convert(y, uv, uv, dst, 2, 2, 4, 2, 2, 90);
    assert dst.getInt(4) == -1 && dst.getInt(0) == 0xff000000;
    System.out.println("JNI OK");
  }
}
