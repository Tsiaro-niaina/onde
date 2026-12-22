package fr.onde;

import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.media.*;
import android.os.*;
import android.util.Size;
import com.google.mediapipe.framework.image.*;
import com.google.mediapipe.tasks.vision.handlandmarker.*;
import java.nio.*;
import java.util.*;

final class Vision {
  final Main ui;
  final Sound sound;
  final HandlerThread capture = new HandlerThread("Camera2"),
      worker = new HandlerThread("MediaPipe");
  final Handler camera, infer;
  final Policy policy;
  final Tracker tracker;
  final Telemetry stats = new Telemetry();
  private final ByteBuffer hands = ByteBuffer.allocateDirect(336).order(ByteOrder.nativeOrder());
  private final ByteBuffer gate = ByteBuffer.allocateDirect(64);
  private final FloatBuffer coordinates = hands.asFloatBuffer();
  final float[] points = new float[84];
  private static final float[] EMPTY = new float[84];
  private ByteBuffer pixels;
  private CameraDevice device;
  private CameraCaptureSession session;
  private ImageReader reader;
  volatile boolean stopped, idle, severe;
  volatile String status = "Initialisation…";
  volatile int level, pose;
  private final int captureProfile;
  private boolean tuning;
  private long lastSeen, tuneStart;
  int w, h;
  private int sensor, displayTurns;
  volatile CameraGeometry geometry;
  private CameraGeometry lastProcessed;

  synchronized boolean turn(int turns) {
    if (stopped || displayTurns == turns) return false;
    displayTurns = turns;
    if (geometry == null) return true;
    if (pending != null) {
      pending.close();
      pending = null;
    }
    geometry = new CameraGeometry(sensor, turns, w, h);
    pose = 0;
    sound.command = 0;
    sound.lastFrame = 0;
    idle = false;
    synchronized (points) {
      Arrays.fill(points, 0);
    }
    logGeometry();
    return true;
  }

  private void logGeometry() {
    android.util.Log.i(
        "OndeRotation",
        "sensor="
            + sensor
            + " display="
            + geometry.display * 90
            + " clockwise="
            + geometry.rotation
            + " input="
            + geometry.width
            + "x"
            + geometry.height);
  }

  Vision(Main main, Sound audio, int mode, boolean tune, boolean lowMemory) {
    ui = main;
    sound = audio;
    displayTurns = ui.getWindowManager().getDefaultDisplay().getRotation();
    level = mode;
    captureProfile = mode == 0 && main.profile != 0 && !lowMemory && !main.severeLimit() ? 1 : mode;
    policy = new Policy(mode);
    tracker = new Tracker(ui);
    tuning = tune;
    capture.start();
    worker.start();
    camera = new Handler(capture.getLooper());
    infer = new Handler(worker.getLooper());
    infer.post(
        () -> {
          if (stopped) return;
          try {
            tracker.open(tuning, lowMemory);
            camera.post(this::open);
          } catch (RuntimeException | LinkageError t) {
            fail(t);
          }
        });
  }

  void fail(Throwable t) {
    status = t.toString();
    android.util.Log.e("Onde", "Vision", t);
    synchronized (this) {
      if (!stopped) sound.command = 0;
    }
  }

  void open() {
    if (stopped) return;
    try {
      CameraManager manager = ui.getSystemService(CameraManager.class);
      for (String id : manager.getCameraIdList()) {
        CameraCharacteristics c = manager.getCameraCharacteristics(id);
        if (c.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_FRONT)
          continue;
        int target = new int[] {352, 640, 960}[captureProfile];
        Size s =
            Collections.min(
                Arrays.asList(
                    c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                        .getOutputSizes(ImageFormat.YUV_420_888)),
                Comparator.comparingInt(
                    x ->
                        Math.abs(x.getWidth() - target)
                            + Math.abs(x.getHeight() - (target == 640 ? 480 : target * 9 / 16))));
        w = s.getWidth();
        h = s.getHeight();
        synchronized (this) {
          sensor = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
          geometry = new CameraGeometry(sensor, displayTurns, w, h);
          logGeometry();
        }
        pixels = ByteBuffer.allocateDirect(w * h * 4);
        // One in flight + one pending + the two slots acquireLatestImage needs.
        reader = ImageReader.newInstance(w, h, ImageFormat.YUV_420_888, 4);
        reader.setOnImageAvailableListener(this::captureLatest, camera);
        opening = true;
        manager.openCamera(
            id,
            new CameraDevice.StateCallback() {
              public void onOpened(CameraDevice d) {
                opening = false;
                if (stopped) {
                  d.close();
                  return;
                }
                device = d;
                try {
                  CaptureRequest.Builder req =
                      d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                  req.addTarget(reader.getSurface());
                  d.createCaptureSession(
                      Collections.singletonList(reader.getSurface()),
                      new CameraCaptureSession.StateCallback() {
                        public void onConfigured(CameraCaptureSession session) {
                          if (stopped) {
                            session.close();
                            return;
                          }
                          Vision.this.session = session;
                          if (!stopped)
                            try {
                              session.setRepeatingRequest(req.build(), null, camera);
                            } catch (Exception e) {
                              fail(e);
                            }
                        }

                        public void onConfigureFailed(CameraCaptureSession session) {
                          status = "Configuration caméra impossible";
                        }
                      },
                      camera);
                } catch (Exception e) {
                  fail(e);
                }
              }

              public void onClosed(CameraDevice d) {
                opening = false;
                if (device == d) device = null;
                if (stopped) capture.quitSafely();
              }

              public void onError(CameraDevice d, int code) {
                d.close();
                status = "Erreur caméra " + code;
              }

              public void onDisconnected(CameraDevice d) {
                d.close();
                status = "Caméra déconnectée";
              }
            },
            camera);
        return;
      }
      status = "Caméra frontale introuvable";
    } catch (Exception e) {
      opening = false;
      fail(e);
    }
  }

  private boolean opening, scheduled;
  private Image pending;
  private long pendingTime;
  private final Runnable drain = this::processLatest;

  private void captureLatest(ImageReader source) {
    if (stopped) return;
    CameraGeometry requested = geometry;
    Image image = source.acquireLatestImage();
    if (image == null) return;
    long now = System.nanoTime();
    synchronized (this) {
      if (stopped || requested != geometry) {
        image.close();
        return;
      }
      if (pending != null) pending.close();
      else if (!policy.accept(now, level, idle, severe)) {
        image.close();
        return;
      }
      pending = image;
      pendingTime = now;
      if (!scheduled) {
        scheduled = true;
        infer.post(drain);
      }
    }
  }

  private void processLatest() {
    Image frame;
    CameraGeometry view;
    long now;
    synchronized (this) {
      view = geometry;
      frame = pending;
      now = pendingTime;
      pending = null;
      scheduled = false;
    }
    if (frame == null) return;
    long before = System.nanoTime();
    try (Image image = frame) {
      if (stopped || before - now > 35000000L) return;
      Image.Plane[] p = image.getPlanes();
      pixels.clear();
      Main.convert(
          p[0].getBuffer(),
          p[1].getBuffer(),
          p[2].getBuffer(),
          pixels,
          w,
          h,
          p[0].getRowStride(),
          p[1].getRowStride(),
          p[1].getPixelStride(),
          view.rotation);
    } catch (RuntimeException e) {
      fail(e);
      return;
    }
    if (stopped || geometry != view) return;
    if (lastProcessed != view) {
      // Only the inference thread writes the native state.
      for (int i = 0; i < gate.capacity(); i += 8) gate.putLong(i, 0L);
      lastSeen = 0;
      lastProcessed = view;
    }
    try (MPImage image =
        new ByteBufferImageBuilder(pixels, view.width, view.height, MPImage.IMAGE_FORMAT_RGBA)
            .build()) {
      long converted = System.nanoTime();
      HandLandmarkerResult result = tracker.detect(image, now / 1000000);
      long done = System.nanoTime();
      if (stopped || geometry != view) return;
      int n = result.landmarks().size();
      if (n > 0 || lastSeen == 0) lastSeen = now;
      idle = now - lastSeen > 1500000000L;
      if (tuning) {
        if (tuneStart == 0) tuneStart = now;
        if (n == 2) {
          status = "Test CPU / GPU…";
          String msg = tracker.compare(image, () -> stopped);
          tuning = false;
          if (!stopped) notifyUser(msg);
          return;
        }
        if (now - tuneStart > 30000000000L) {
          tuning = false;
          notifyUser("Aucune paire de mains · CPU conservé");
        }
      }
      boolean duplicate = mapHands(result, n);
      long resultBits =
          Main.gesture(
              gate, hands, ui.swap, ui.key, ui.patch, now / 1000000, view.aspect, ui.shift);

      int cmd = (int) resultBits;
      synchronized (this) {
        if (stopped || view != geometry) return;
        pose = (int) (resultBits >>> 32);
        sound.publish(cmd, now, n > 0);
        synchronized (points) {
          coordinates.rewind();
          coordinates.get(points);
        }
      }
      status = tuning ? "Présentez les deux paumes pour le test CPU / GPU" : "";
      if (!tuning) stats.sample(this, now, before, converted, done, n, duplicate, cmd);
    } catch (RuntimeException | LinkageError ex) {
      tuning = false;
      fail(ex);
    }
  }

  private void notifyUser(String text) {
    ui.runOnUiThread(
        () -> {
          if (!stopped)
            android.widget.Toast.makeText(ui, text, android.widget.Toast.LENGTH_LONG).show();
        });
  }

  private boolean mapHands(HandLandmarkerResult result, int n) {
    coordinates.clear();
    if (n < 2) coordinates.put(EMPTY);
    if (n == 0) return false;
    var labels = result.handedness();
    var landmarks = result.landmarks();
    boolean first = labels.get(0).get(0).categoryName().equals("Right");
    boolean second = n == 2 ? labels.get(1).get(0).categoryName().equals("Right") : !first;
    int slot =
        Policy.side(
            first,
            second,
            landmarks.get(0).get(0).x(),
            n == 2 ? landmarks.get(1).get(0).x() : Float.NaN);
    for (int i = 0; i < n; i++) {
      coordinates.position((slot ^ i) * 42);
      for (var p : landmarks.get(i)) coordinates.put(p.x()).put(p.y());
    }
    return first == second;
  }

  synchronized void close() {
    stopped = true;
    if (pending != null) {
      pending.close();
      pending = null;
    }
    camera.post(
        () -> {
          if (reader != null) reader.setOnImageAvailableListener(null, null);
          if (session != null) session.close();
          if (device != null) device.close();
          else if (!opening) capture.quitSafely();
          infer.post(
              () -> {
                if (reader != null) reader.close();
                tracker.close();
                worker.quitSafely();
              });
        });
  }
}
