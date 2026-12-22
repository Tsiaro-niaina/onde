package fr.onde;

import java.nio.ByteBuffer;

class CameraGeometryTest {
  // Same scene, in the order each sensor would deliver the eight pixels.
  // Values 1..8 encode distinct luminance samples, with padding on every row.
  private static void upright(int sensor, int turns, int width, int expected, String input) {
    int height = 8 / width;
    CameraGeometry view = new CameraGeometry(sensor, turns, width, height);
    assert view.rotation == expected;
    assert view.width == 4 && view.height == 2 && view.aspect == 2f;
    ByteBuffer y = Main.buf((width + 2) * height);
    ByteBuffer chroma = Main.buf(8);
    ByteBuffer result = Main.buf(32);
    for (int i = 0; i < 8; i++) {
      int value = (input.charAt(i) - '0') * 20;
      y.put(i + 2 * (i / width), (byte) (16 + value));
      chroma.put(i, (byte) 128);
    }
    Main.convert(y, chroma, chroma, result, width, height, width + 2, 4, 2, view.rotation);
    for (int i = 0; i < 8; i++) {
      int want = (298 * (i + 1) * 20 + 128) >> 8;
      assert (result.getInt(i * 4) & 255) == want : "rotation " + expected + " pixel " + i;
    }
  }

  public static void main(String[] args) {
    System.loadLibrary("onde");
    // Portrait-native phones in both landscape positions, both sensor mounts.
    upright(270, 1, 4, 0, "12345678");
    upright(270, 3, 4, 180, "87654321");
    upright(90, 1, 4, 180, "87654321");
    upright(90, 3, 4, 0, "12345678");
    // Landscape-native devices, including sensors delivering portrait frames.
    upright(0, 0, 4, 0, "12345678");
    upright(0, 2, 4, 180, "87654321");
    upright(90, 0, 2, 90, "48372615");
    upright(90, 2, 2, 270, "51627384");
    for (int turns : new int[] {1, 3}) {
      CameraGeometry view = new CameraGeometry(270, turns, 640, 480);
      for (int width : new int[] {640, 1080, 2400}) {
        float fit = view.fitWidth(width, 650);
        assert fit <= width && fit / view.aspect <= 650;
        float x = CameraGeometry.mirrorX(.75f, width, fit);
        assert x < width / 2f && x >= 0;
        // A 120-pixel diagonal remains at 45 degrees on every screen.
        float dx = x - CameraGeometry.mirrorX(.75f + 120f / 640, width, fit);
        float dy = 120f / 480 * fit / view.aspect;
        assert Math.abs(dx - dy) < 0.001f;
      }
    }
    System.out.println("Landscape YUV, mirror and aspect OK");
  }
}
