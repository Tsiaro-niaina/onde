package fr.onde;

// Low-resolution RGB image of the instrument UI. No camera buffer or audio data.
final class GlassOptics {
  // Two separable box filters approximate a soft Gaussian. Running sums keep
  // the cost linear and the scratch buffer is only needed while opening a menu.
  private static void blur(int[] src, int[] dst, int w, int h, boolean horizontal) {
    int span = horizontal ? w : h, stride = horizontal ? 1 : w;
    for (int line = 0; line < (horizontal ? h : w); line++) {
      int start = horizontal ? line * w : line;
      int rb = 0, g = 0;
      for (int i = -4; i < span; i++) {
        int add = src[start + Math.max(0, Math.min(i + 2, span - 1)) * stride];
        rb += add & 0xff00ff;
        g += add & 0xff00;
        if (i < 0) continue;
        dst[start + i * stride] =
            0xff000000 | ((rb >>> 16) / 5 << 16) | (g / 5 & 0xff00) | (rb & 65535) / 5;
        int sub = src[start + Math.max(0, i - 2) * stride];
        rb -= sub & 0xff00ff;
        g -= sub & 0xff00;
      }
    }
  }

  static void frost(int[] pixels, int w, int h) {
    int[] temp = new int[w * h];
    for (int i = 0; i < 2; i++) {
      blur(pixels, temp, w, h, true);
      blur(temp, pixels, w, h, false);
    }
    // Bend the sampled image inward at the rim. Interior pixels stay in place.
    int depth = Math.min(10, Math.min(w, h) / 4);
    if (depth == 0) return;
    System.arraycopy(pixels, 0, temp, 0, pixels.length);
    for (int y = 0; y < h; y++) {
      int sy = bend(y, h, depth);
      for (int x = 0; x < w; x++) {
        if (sy != y || x < depth || x >= w - depth)
          pixels[y * w + x] = temp[sy * w + bend(x, w, depth)];
      }
    }
  }

  private static int bend(int p, int size, int depth) {
    int edge = Math.min(p, size - 1 - p);
    if (edge >= depth) return p;
    int delta = (depth - edge) * (depth - edge) / (2 * depth);
    return p < depth ? p + delta : p - delta;
  }
}
