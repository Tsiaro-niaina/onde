package fr.onde;

import java.util.Arrays;

class GlassOpticsTest {
  public static void main(String[] args) {
    for (int w : new int[] {1, 2, 4, 13, 198, 220}) {
      for (int h : new int[] {1, 3, 6, 19, 150}) {
        int[] data = new int[w * h];
        Arrays.fill(data, 0xff91eed0);
        GlassOptics.frost(data, w, h);
        for (int pixel : data) assert pixel == 0xff91eed0 : "constant color";
      }
    }
    int w = 81, center = w / 2;
    int[] data = new int[w * w];
    for (int y = 0; y < w; y++) data[y * w + center] = 0xffff0000;
    GlassOptics.frost(data, w, w);
    int peak = data[center] >> 16 & 255;
    assert peak > 0 && peak < 255 : "blurred edge";
    for (int x = 0; x < w; x++) {
      assert data[x] == data[w - 1 - x] : "symmetry";
      assert (data[x] & 65535) == 0 : "channel isolation";
    }
    for (int i = 0; i < data.length; i++) data[i] = 0xff000000 | (i % w);
    GlassOptics.frost(data, w, w);
    assert (data[0] & 255) > 2 : "rim bends towards the inside";
    assert (data[center] & 255) == center : "undistorted center";
    System.out.println("Glass blur, rim and color channels OK");
  }
}
