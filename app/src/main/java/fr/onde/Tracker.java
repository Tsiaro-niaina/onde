package fr.onde;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.core.Delegate;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.handlandmarker.*;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

// All model operations, including GPU creation and teardown, run on the inference looper.
final class Tracker implements AutoCloseable {
  private final Context context;
  private final SharedPreferences prefs;
  private HandLandmarker model;
  private long timestamp = -1;
  final boolean sensitive;
  volatile boolean gpu;

  Tracker(Context context) {
    this.context = context.getApplicationContext();
    prefs = this.context.getSharedPreferences("tracker", 0);
    sensitive = prefs.getBoolean("sensitive", true);
  }

  private void select(boolean accelerated) {
    close();
    gpu = accelerated;
    BaseOptions options =
        BaseOptions.builder()
            .setModelAssetPath("hands.task")
            .setDelegate(accelerated ? Delegate.GPU : Delegate.CPU)
            .build();
    model =
        HandLandmarker.createFromOptions(
            context,
            HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(options)
                .setRunningMode(RunningMode.VIDEO)
                .setNumHands(2)
                .setMinHandDetectionConfidence(sensitive ? 0.38f : 0.5f)
                .setMinHandPresenceConfidence(sensitive ? 0.42f : 0.5f)
                .build());
  }

  void open(boolean tune, boolean lowMemory) {
    if (lowMemory) {
      select(false);
      return;
    }
    if (!tune && prefs.getBoolean("gpu", false)) {
      try {
        select(true);
        return;
      } catch (RuntimeException | LinkageError ex) {
        Log.w("Onde", "Initialisation GPU", ex);
      }
    }
    cpu();
  }

  private void cpu() {
    prefs.edit().putBoolean("gpu", false).apply();
    select(false);
  }

  private HandLandmarkerResult run(MPImage image, long time) {
    timestamp = Math.max(time, timestamp + 1);
    return model.detectForVideo(image, timestamp);
  }

  HandLandmarkerResult detect(MPImage image, long time) {
    try {
      return run(image, time);
    } catch (RuntimeException | LinkageError ex) {
      if (!gpu) throw ex;
      Log.w("Onde", "Repli CPU", ex);
      cpu();
      return run(image, time);
    }
  }

  // Same RGBA input, no image persisted. Require both hands throughout timed runs.
  private long median(MPImage image, BooleanSupplier cancelled) {
    long[] times = new long[11];
    for (int i = -4; i < times.length; i++) {
      if (cancelled.getAsBoolean()) return 0;
      long start = System.nanoTime();
      int n = run(image, start / 1000000).landmarks().size();
      if (i >= 0) {
        if (n != 2) return 0;
        times[i] = System.nanoTime() - start;
      }
    }
    Arrays.sort(times);
    return times[times.length / 2] / 1000;
  }

  String compare(MPImage image, BooleanSupplier cancelled) {
    long cpuUs = median(image, cancelled);
    if (cpuUs == 0 || cancelled.getAsBoolean()) return "Test interrompu · CPU";
    long gpuUs = 0;
    try {
      select(true);
      gpuUs = median(image, cancelled);
    } catch (RuntimeException | LinkageError ex) {
      Log.w("Onde", "Test GPU indisponible", ex);
    }
    if (cancelled.getAsBoolean()) return "";
    boolean faster = Policy.preferGpu(cpuUs, gpuUs);
    Log.i(
        "OndeBench",
        "cpuUs=" + cpuUs + " gpuUs=" + gpuUs + " selected=" + (faster ? "GPU" : "CPU"));
    if (faster) prefs.edit().putBoolean("gpu", true).apply();
    else cpu();
    return "CPU "
        + cpuUs / 1000
        + " ms · GPU "
        + (gpuUs == 0 ? "indisponible" : gpuUs / 1000 + " ms")
        + " → "
        + (faster ? "GPU" : "CPU");
  }

  public void close() {
    HandLandmarker old = model;
    model = null;
    if (old != null) old.close();
  }
}
