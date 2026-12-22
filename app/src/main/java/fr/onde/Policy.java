package fr.onde;

// No Android dependencies: test the controller with synthetic time and load.
final class Policy {
  static boolean rest(long now, long lastHand, boolean recording) {
    return !recording && (lastHand == 0 || now - lastHand > 2000000000L);
  }

  static boolean preferGpu(long cpuUs, long gpuUs) {
    return gpuUs > 0 && gpuUs * 100 <= cpuUs * 85;
  }

  static int side(boolean firstRight, boolean secondRight, float firstX, float secondX) {
    // Prefer the mirrored playing zones when hands are clearly separated.
    // A wrong model label must not swap both musical roles mid-chord.
    if (Float.isNaN(secondX)) {
      if (Math.abs(firstX - 0.5f) > 0.08f) return firstX > 0.5f ? 0 : 1;
      return firstRight ? 0 : 1;
    }
    if (Math.abs(firstX - secondX) > 0.07f) return firstX > secondX ? 0 : 1;
    return (firstRight == secondRight ? firstX >= secondX : firstRight) ? 0 : 1;
  }

  private int slow, fast;
  int level;

  Policy(int requested) {
    level = requested;
  }

  int adapt(int requested, boolean hot, int averageMs) {
    if (hot) {
      level = 0;
      slow = fast = 0;
    } else if (averageMs > 0) {
      slow = averageMs > 60 ? slow + 1 : 0;
      fast = averageMs < 28 ? fast + 1 : 0;
      if (slow >= 2) {
        level = Math.max(0, level - 1);
        slow = 0;
      }
      if (fast >= 4) {
        level = Math.min(requested, level + 1);
        fast = 0;
      }
    }
    return level;
  }

  // Keep the camera clock independent of the *previous* inference's duration.
  private long next;

  boolean accept(long now, int profile, boolean idle, boolean severe) {
    long period =
        (severe ? 160 : idle ? 125 : profile == 0 ? 65 : profile == 1 ? 44 : 32) * 1000000L;
    if (now < next) return false;
    next = Math.max(next, now - 30000000L) + period;
    return true;
  }
}
