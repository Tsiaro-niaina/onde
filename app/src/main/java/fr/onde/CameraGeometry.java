package fr.onde;

// Immutable snapshot shared by capture, inference and drawing. A new snapshot
// invalidates in-flight results, even if the device turns twice in succession.
final class CameraGeometry {
  final int display, rotation, width, height;
  final float aspect;

  CameraGeometry(int sensorDegrees, int displayTurns, int w, int h) {
    display = displayTurns;
    // Front camera, unmirrored YUV. Main.convert rotates clockwise.
    rotation = (sensorDegrees + 90 * displayTurns) % 360;
    boolean transpose = rotation % 180 != 0;
    width = transpose ? h : w;
    height = transpose ? w : h;
    aspect = (float) width / height;
  }

  // Mirror once for the player. Fit the entire frame without changing angles.
  float fitWidth(float spaceW, float spaceH) {
    return Math.min(spaceW, spaceH * aspect);
  }

  static float mirrorX(float x, float spaceW, float fittedW) {
    return 0.5f * spaceW + (0.5f - x) * fittedW;
  }
}
