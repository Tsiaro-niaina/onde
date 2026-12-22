package fr.onde;

import android.util.Log;

// Stand-ins for the fields read by Telemetry. No camera or audio thread.
class Vision {
  int pose, level, w = 640, h = 480;
  boolean idle;
  Sound sound = new Sound();
  Tracker tracker = new Tracker();
  CameraGeometry geometry = new CameraGeometry(270, 1, 640, 480);
}

class Sound {
  boolean sleeping;
  int delay, queued, skips, bufferFrames;
}

class Tracker {
  boolean sensitive = true, gpu;
}

class TelemetryTest {
  public static void main(String[] args) {
    Vision v = new Vision();
    Telemetry stats = new Telemetry();
    int[] poses = {0x41, 0x4100, 0x4141, 0x4151, 0x4143, 0x84141};
    for (int i = 0; i < poses.length; i++) {
      long t = 100000000L + i * 200000000L;
      v.pose = poses[i];
      stats.sample(v, t, t, t, t + 1000000, i < 2 ? 1 : 2, false, i < 2 ? 0 : i < 4 ? 17 : 25);
    }
    for (String field : new String[] {
      "sensitive=1", "chordOnly=1", "expressionOnly=1", "indexOnly=2", "indexThumb=1",
      "indexMiddle=1", "withThumb=1", "filteredThumb=1", "majorI=2", "minorI=2", "modeChanges=1",
      "degreeChanges=0", "display=90"
    }) assert Log.last.contains(" " + field + " ") : Log.last;
    System.out.println(Log.last);
    v.pose = 0;
    v.tracker.sensitive = false;
    v.geometry = new CameraGeometry(270, 3, 640, 480);
    long t = 2200000000L;
    stats.sample(v, t, t, t, t + 1000000, 0, false, 0);
    for (String field : new String[] {
      "sensitive=0", "chordOnly=0", "expressionOnly=0", "indexOnly=0", "indexThumb=0",
      "indexMiddle=0", "withThumb=0", "filteredThumb=0", "modeChanges=0", "display=270"
    }) assert Log.last.contains(" " + field + " ") : Log.last;
    System.out.println(Log.last);
  }
}
