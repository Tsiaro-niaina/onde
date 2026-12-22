package fr.onde;

import android.app.*;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.nio.ByteBuffer;

public class Main extends Activity {
  static {
    System.loadLibrary("onde");
  }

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

  static final String[] KEYS = "Do Do♯ Ré Mi♭ Mi Fa Fa♯ Sol La♭ La Si♭ Si".split(" ");
  static final String[] PATCH = {"Warm Synth", "Bright Synth", "Retro Synth", "Strings", "Horns"};
  static final String[] PROFILE = {"Économique", "Équilibré", "Haute performance"};
  static final String[] VOICES = {
    "fermée", "1 · base", "2 · renversement", "3 · septième", "4 · septième"
  };
  static final String[] DEG = {"", "I", "II", "III", "IV", "V", "VI", "VII"};
  static final int[] OFFSET = {0, 0, 2, 4, 5, 7, 9, 11};
  static final int MINT = 0xff91eed0, GOLD = 0xffffc591, INK = 0xff101a21, SOFT = 0xffaec1cc;
  volatile int key = 9, patch, shift;
  static final String[] SHIFT = {"Désactivée", "Haut +½ ton", "Bas −½ ton", "Haut et bas"};
  volatile boolean swap;
  boolean debug;
  int profile = 1, mode, step;
  int effective;
  long nextCheck;

  boolean tune;

  private int heat() {
    return Build.VERSION.SDK_INT >= 29
        ? getSystemService(PowerManager.class).getCurrentThermalStatus()
        : 0;
  }

  boolean severeLimit() {
    return heat() >= PowerManager.THERMAL_STATUS_SEVERE
        || getSystemService(PowerManager.class).isPowerSaveMode();
  }

  private boolean limited(int heat) {
    return heat >= PowerManager.THERMAL_STATUS_MODERATE
        || getSystemService(PowerManager.class).isPowerSaveMode();
  }

  void adapt(long now) {
    if (vision == null || now < nextCheck) return;
    nextCheck = now + 4000;
    int thermal = heat();
    vision.severe = thermal >= PowerManager.THERMAL_STATUS_SEVERE;
    effective = vision.policy.adapt(profile, limited(thermal), vision.stats.avgMs);
    vision.level = effective;
  }

  Sound sound;
  Vision vision;
  Stage stage;
  TextView record;
  ImageView recordIcon;
  boolean recordingShown;
  long since;

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  private TextView control(LinearLayout row, int iconId, String label, int color, float weight) {
    LinearLayout button = new LinearLayout(this);
    button.setGravity(Gravity.CENTER);
    button.setFocusable(true);
    button.setMinimumHeight(dp(48));
    button.setBackground(GlassMenu.surface(this, 0xff263d48, 0xff192a35, 0x4c9bc1c6, 15));
    ImageView icon = GlassMenu.icon(this, iconId, color);
    if (iconId == R.drawable.ic_record) recordIcon = icon;
    button.addView(icon, dp(19), dp(19));
    TextView text = GlassMenu.label(this, label, 14, 0xffebf8f6);
    text.setMaxLines(1);
    text.setAutoSizeTextTypeUniformWithConfiguration(
        10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    int gap = dp(7);
    text.setPadding(gap, 0, 0, 0);
    button.addView(text, -2, dp(42));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), weight);
    if (row.getChildCount() != 0) lp.leftMargin = dp(7);
    row.addView(button, lp);
    return text;
  }

  private void action(TextView text, Runnable click) {
    ((View) text.getParent()).setOnClickListener(v -> click.run());
  }

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    shift = getPreferences(0).getInt("shift", 0);
    profile = getPreferences(0).getInt("profile", 1);
    swap = getPreferences(0).getBoolean("swap", false);
    tune = b == null && getIntent().getBooleanExtra("tune", false);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    LinearLayout page = new LinearLayout(this);
    page.setOrientation(LinearLayout.VERTICAL);
    page.setBackgroundColor(INK);
    page.setPadding(dp(12), 0, dp(12), dp(8));
    page.setOnApplyWindowInsetsListener(
        (v, i) -> {
          v.setPadding(
              i.getSystemWindowInsetLeft() + dp(12),
              i.getSystemWindowInsetTop(),
              i.getSystemWindowInsetRight() + dp(12),
              i.getSystemWindowInsetBottom() + dp(8));
          return i;
        });
    stage = new Stage();
    page.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout row = new LinearLayout(this);
    page.addView(row);
    TextView tonic = control(row, R.drawable.ic_note, KEYS[key], MINT, .79f);
    action(
        tonic,
        () ->
            GlassMenu.choose(
                this,
                "Tonalité",
                KEYS,
                key,
                i -> {
                  key = i;
                  tonic.setText(KEYS[i]);
                }));
    TextView tone = control(row, R.drawable.ic_sound, PATCH[patch], MINT, 1.25f);
    action(
        tone,
        () ->
            GlassMenu.choose(
                this,
                "Instrument",
                PATCH,
                patch,
                i -> {
                  patch = i;
                  tone.setText(PATCH[i]);
                }));
    TextView lesson = control(row, R.drawable.ic_book, "Apprendre", MINT, 1.09f);
    action(
        lesson,
        () ->
            GlassMenu.choose(
                this,
                "Atelier",
                new String[] {
                  "Jeu libre",
                  "Tutoriel interactif",
                  "Étude originale · Marée",
                  "Étude originale · Reflets",
                  "Guide des gestes"
                },
                mode,
                i -> {
                  if (i == 4) {
                    guide();
                    return;
                  }
                  mode = i;
                  step = 0;
                  since = 0;
                }));
    record = control(row, R.drawable.ic_record, "WAV", GOLD, .85f);
    action(
        record,
        () -> {
          if (sound == null) return;
          File f =
              new File(
                  getExternalFilesDir(Environment.DIRECTORY_MUSIC),
                  "Onde-" + System.currentTimeMillis() + ".wav");
          if (!sound.recording) Toast.makeText(this, f.toString(), Toast.LENGTH_LONG).show();
          sound.record(f);
        });
    action(control(row, R.drawable.ic_sliders, "Réglages", MINT, 1.02f), this::options);
    setContentView(page);
    if (checkSelfPermission("android.permission.CAMERA") != 0)
      requestPermissions(new String[] {"android.permission.CAMERA"}, 1);
  }

  void options() {
    boolean sensitive = getSharedPreferences("tracker", 0).getBoolean("sensitive", true);
    GlassMenu.settings(
        this,
        new String[] {
          "Profil · " + PROFILE[profile],
          "Gaucher · " + (swap ? "Oui" : "Non"),
          "Mesures · " + (debug ? "Oui" : "Non"),
          "Caméra · Relancer",
          "Crédits",
          "Test CPU / GPU · Deux paumes",
          "Revenir au CPU",
          "Transposition · " + SHIFT[shift],
          "Détection · " + (sensitive ? "Sensible" : "Standard")
        },
        i -> {
          switch (i) {
            case 0:
              GlassMenu.choose(
                  this,
                  "Performance",
                  PROFILE,
                  profile,
                  n -> {
                    profile = n;
                    getPreferences(0).edit().putInt("profile", n).apply();
                    if (checkSelfPermission("android.permission.CAMERA") == 0) restart();
                  });
              break;
            case 1:
              swap = !swap;
              getPreferences(0).edit().putBoolean("swap", swap).apply();
              break;
            case 2:
              debug = !debug;
              break;
            case 3:
            case 5:
            case 6:
              if (checkSelfPermission("android.permission.CAMERA") != 0) {
                requestPermissions(new String[] {"android.permission.CAMERA"}, 1);
                return;
              }
              tune = i == 5;
              if (i == 6)
                getSharedPreferences("tracker", 0).edit().putBoolean("gpu", false).apply();
              restart();
              break;
            case 4:
              GlassMenu.info(
                  this,
                  "Crédits",
                  "Onde · Adaptation Android par Tsiaro-niaina\n\n"
                      + "Création originale · Gesture Synth par Eric Wei\n"
                      + "github.com/ericwei97-cloud/gesture-synth\n\n"
                      + "Usage éducatif et non commercial.\n"
                      + "Suivi des mains · Google MediaPipe");
              break;
            case 7:
              GlassMenu.choose(
                  this,
                  "Transposition",
                  SHIFT,
                  shift,
                  n -> {
                    shift = n;
                    getPreferences(0).edit().putInt("shift", n).apply();
                  });
              break;
            case 8:
              getSharedPreferences("tracker", 0).edit().putBoolean("sensitive", !sensitive).apply();
              if (checkSelfPermission("android.permission.CAMERA") == 0) restart();
              break;
          }
        });
  }

  void guide() {
    GlassMenu.info(
        this,
        "Jouer avec les deux mains",
        "Placez le téléphone en paysage. Gardez les paumes face à l’écran et les poignets dans le"
            + " cadre. Les pointes blanches indiquent les doigts comptés.\n\n"
            + "Accord · Levez 1 à 5 doigts pour I à V. Pour VI, levez l’index et l’auriculaire."
            + " Ajoutez le pouce pour VII.\n\n"
            + "Mineur · Gardez le poignet fixe et inclinez la paume vers le bord extérieur. Revenez"
            + " vers le centre pour le majeur.\n\n"
            + "Expression · 1 doigt pour la base, 2 pour le renversement, 3 pour maj7 ou m7, 4 pour"
            + " 7 ou dim7. Écartez le pouce pour descendre d’une octave.\n\n"
            + "Levez la main pour le volume, inclinez-la pour le filtre. Fermez une main pour"
            + " couper le son.");
  }

  void restart() {
    nextCheck = 0;
    if (vision != null) vision.close();
    if (sound != null && checkSelfPermission("android.permission.CAMERA") == 0) {
      effective = limited(heat()) ? 0 : profile;
      sound.command = 0;
      sound.lastFrame = 0;
      ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
      getSystemService(ActivityManager.class).getMemoryInfo(info);
      if (info.lowMemory && tune) {
        tune = false;
        Toast.makeText(this, "Mémoire limitée · CPU", Toast.LENGTH_SHORT).show();
      }
      vision = new Vision(this, sound, effective, tune, info.lowMemory);
      tune = false;
    }
  }

  // A landscape-to-landscape turn need not recreate the Activity.
  private final DisplayManager.DisplayListener displayChanges =
      new DisplayManager.DisplayListener() {
        public void onDisplayAdded(int id) {}

        public void onDisplayRemoved(int id) {}

        public void onDisplayChanged(int id) {
          Display display = getWindowManager().getDefaultDisplay();
          if (vision != null
              && display.getDisplayId() == id
              && vision.turn(display.getRotation())) {
            since = 0;
            java.util.Arrays.fill(stage.pos, 0);
            stage.invalidate();
          }
        }
      };

  protected void onResume() {
    super.onResume();
    getSystemService(DisplayManager.class).registerDisplayListener(displayChanges, null);
    since = 0;
    stage.invalidate();
    sound = new Sound();
    sound.start();
    if (checkSelfPermission("android.permission.CAMERA") == 0) restart();
  }

  public void onRequestPermissionsResult(int code, String[] p, int[] r) {
    super.onRequestPermissionsResult(code, p, r);
    if (r.length > 0 && r[0] == 0 && vision == null) restart();
  }

  protected void onPause() {
    getSystemService(DisplayManager.class).unregisterDisplayListener(displayChanges);
    if (vision != null) vision.close();
    vision = null;
    if (sound != null) {
      sound.shutdown();
    }
    sound = null;
    super.onPause();
  }

  // Targets encode degree, minor flag and voicing. Sustained matches advance the lesson.
  final int[][] scores = {
    {},
    {17, 25, 17, 18, 33, 49, 57, 65},
    {17, 20, 21, 17, 30, 20, 69, 17},
    {57, 28, 51, 30, 34, 69, 49}
  };
  final String[] tips = {
    "Deux index levés · pouces repliés",
    "Poignet fixe · penchez la main d’accord vers le bord",
    "Revenez vers le centre, index toujours levés",
    "Accord · 2 doigts",
    "Expression · 2 doigts",
    "Expression · 3 doigts",
    "Accord · inclinez vers l’extérieur",
    "Revenez en majeur · expression à 4 doigts"
  };

  String label(int c) {
    if (c == 0) return "—";
    boolean m = (c & 8) != 0;
    int v = c >> 4 & 7;
    return KEYS[((c >> 9 & 15) + OFFSET[c & 7] + (c >> 8 & 1) + 12 - (c >> 16 & 1)) % 12]
        + (v == 4 ? (m ? "dim7" : "7") : v == 3 ? (m ? "m7" : "maj7") : m ? "m" : "")
        + (v == 2 ? " inv." : "");
  }

  String prompt(int c) {
    int[] score = scores[mode];
    if (step >= score.length) return "Séquence réussie  ✓";
    int goal = score[step];
    long now = SystemClock.uptimeMillis();
    if ((c & 0x101ff) != goal) since = 0;
    else if (since == 0) since = now;
    else if (now - since > 650) {
      step++;
      since = 0;
      return "Bien joué";
    }
    return (step + 1)
        + " / "
        + score.length
        + "     "
        + label(goal | key << 9)
        + "   ·   "
        + (mode == 1 ? tips[step] : "degré " + DEG[goal & 7] + "   /   expression " + (goal >> 4));
  }

  class Stage extends View {
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final android.graphics.drawable.Drawable mark = getDrawable(R.drawable.onde);
    final Paint wordmark = new Paint(Paint.ANTI_ALIAS_FLAG);
    Shader stageTint;
    float[] pos = new float[84];
    int[] links = {
      0, 1, 2, 3, 4, -1, 0, 5, 6, 7, 8, -1, 5, 9, 10, 11, 12, -1, 9, 13, 14, 15, 16, -1, 13, 17, 18,
      19, 20, -1, 17, 0
    };
    int frames, fps;
    long last, refresh;
    int displayed = -1;
    int lastPose = -1;
    String chordGuide = "", exprGuide = "";
    String chord = "", free = "", metrics = "";
    float[] grid;
    int gridW, gridH;

    void background(Canvas canvas, int width, int height) {
      if (grid == null || gridW != width || gridH != height) {
        stageTint =
            new LinearGradient(
                0,
                dp(60),
                width,
                dp(60) + height,
                new int[] {0xff1a393c, 0xff172932, 0xff16242f, 0xff302d30},
                new float[] {0f, .38f, .66f, 1f},
                Shader.TileMode.CLAMP);
        gridW = width;
        gridH = height;
        int spacing = dp(24), offset = dp(16);
        int nx = Math.max(0, (width - offset + spacing - 1) / spacing);
        int ny = Math.max(0, (height - offset + spacing - 1) / spacing);
        grid = new float[nx * ny * 2];
        int idx = 0;
        for (int x = 0; x < nx; x++)
          for (int y = 0; y < ny; y++) {
            grid[idx++] = offset + x * spacing;
            grid[idx++] = dp(60) + offset + y * spacing;
          }
      }
      paint.setShader(stageTint);
      canvas.drawRoundRect(0, dp(60), width, dp(60) + height, dp(18), dp(18), paint);
      paint.setShader(null);
      paint.setColor(0x357fa6b0);
      paint.setStrokeCap(Paint.Cap.ROUND);
      paint.setStrokeWidth(dp(1));
      canvas.drawPoints(grid, paint);
    }

    Stage() {
      super(Main.this);
      mark.setBounds(0, dp(5), dp(46), dp(51));
      wordmark.setColor(0xffe6fff6);
      wordmark.setTextSize(dp(20));
      wordmark.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      wordmark.setLetterSpacing(.045f);
    }

    void text(Canvas canvas, String str, float x, float y, int size, int color, Paint.Align align) {
      paint.setTextAlign(align);
      paint.setColor(color);
      paint.setTextSize(dp(size));
      canvas.drawText(str, x, y, paint);
    }

    protected void onDraw(Canvas canvas) {
      if (sound == null) return;
      if (vision == null || vision.idle) postInvalidateDelayed(100);
      else postInvalidateOnAnimation();
      float w = getWidth(), h = getHeight();
      int c = System.nanoTime() - sound.lastFrame < 450000000L ? sound.command : 0;
      long now = SystemClock.uptimeMillis();
      adapt(now);
      frames++;
      if (now - last >= 1000) {
        fps = Math.round(frames * 1000f / (now - last));
        frames = 0;
        last = now;
      }
      if (recordingShown != sound.recording) {
        recordingShown = sound.recording;
        record.setText(recordingShown ? "Arrêter" : "WAV");
        record.setTextColor(recordingShown ? GOLD : 0xffebf8f6);
        recordIcon.setImageResource(recordingShown ? R.drawable.ic_stop : R.drawable.ic_record);
      }
      mark.draw(canvas);
      canvas.drawText("Onde", dp(49), dp(35), wordmark);
      String profileName = PROFILE[effective];
      text(canvas, profileName, w - dp(9), dp(32), 13, SOFT, Paint.Align.RIGHT);
      paint.setColor(effective == 0 ? GOLD : MINT);
      canvas.drawCircle(w - dp(19) - paint.measureText(profileName), dp(27), dp(3), paint);
      if (displayed != (c & 0x1ffff)) {
        displayed = c & 0x1ffff;
        chord = label(c);
        free =
            c == 0
                ? "Présentez vos deux mains, paumes vers l’écran"
                : "Degré "
                    + DEG[c & 7]
                    + ((c & 256) != 0 ? "  +½ ton" : "")
                    + ((c & 65536) != 0 ? "  −½ ton" : "")
                    + ((c & 128) != 0 ? "  −8ve" : "");
      }
      text(canvas, chord, w / 2, dp(39), 31, Color.WHITE, Paint.Align.CENTER);
      float top = dp(60), bottom = h - dp(debug ? 61 : 40), height = bottom - top;
      background(canvas, (int) w, (int) height);
      String message = vision == null ? "Autorisez la caméra dans Réglages" : vision.status;
      if (vision != null) {
        synchronized (vision.points) {
          for (int i = 0; i < 84; i++)
            pos[i] =
                vision.points[i] == 0 || pos[i] == 0
                    ? vision.points[i]
                    : pos[i] + 0.46f * (vision.points[i] - pos[i]);
        }
        int pose = System.nanoTime() - sound.lastFrame > 450000000L ? 0 : vision.pose;
        if (lastPose != pose) {
          lastPose = pose;
          int degree = (pose >> 16) & 7;
          chordGuide =
              (pose & 64) == 0
                  ? "ACCORD · —"
                  : "ACCORD · "
                      + (degree == 0 ? "fermé" : DEG[degree])
                      + ((pose & 32) != 0 ? " · MINEUR" : " · MAJEUR");
          exprGuide =
              (pose & 0x4000) == 0
                  ? "EXPRESSION · —"
                  : "EXPRESSION · "
                      + VOICES[Integer.bitCount((pose >> 8) & 15)]
                      + ((pose & 4096) != 0 ? " · −8ve" : "");
        }
        CameraGeometry view = vision.geometry;
        float available = Math.max(1, height - dp(30));
        float fittedW = view == null ? w : view.fitWidth(w, available);
        float fittedH = view == null ? available : fittedW / view.aspect;
        float imageTop = top + dp(23) + (available - fittedH) * 0.5f;
        if (view != null && fittedH > 1 && (debug || (pose & 0x4040) != 0x4040)) {
          // Mark the actual camera frame while the player is positioning both hands.
          paint.setStyle(Paint.Style.STROKE);
          paint.setStrokeWidth(dp(1));
          paint.setColor(0xff55727b);
          canvas.drawRoundRect(
              (w - fittedW) / 2,
              imageTop,
              (w + fittedW) / 2,
              imageTop + fittedH,
              dp(6),
              dp(6),
              paint);
          paint.setStyle(Paint.Style.FILL);
        }
        if (mode == 0 && message.isEmpty() && c == 0) {
          if ((pose & 0x4040) == 0x40) message = "Main d’expression manquante · reculez légèrement";
          if ((pose & 0x4040) == 0x4000) message = "Main d’accord manquante · reculez légèrement";
        }
        for (int side = 0; side < 2; side++) {
          boolean chord = (side == 0) != swap;
          int color = chord ? MINT : GOLD;
          text(
              canvas,
              chord ? chordGuide : exprGuide,
              side == 0 ? dp(14) : w - dp(14),
              top + dp(20),
              11,
              color,
              side == 0 ? Paint.Align.LEFT : Paint.Align.RIGHT);
          if (pos[side * 42 + 18] < 0.01f || System.nanoTime() - sound.lastFrame > 450000000L)
            continue;
          paint.setStrokeWidth(dp(2));
          paint.setColor(color);
          float prevX = 0, prevY = 0;
          for (int joint : links) {
            if (joint < 0) {
              prevX = 0;
              continue;
            }
            int idx = side * 42 + joint * 2;
            float x = CameraGeometry.mirrorX(pos[idx], w, fittedW);
            float y = imageTop + fittedH * pos[idx + 1];
            if (prevX != 0) canvas.drawLine(prevX, prevY, x, y, paint);
            boolean tip = joint != 0 && joint % 4 == 0;
            int mask = chord ? pose : pose >> 8;
            boolean raised = tip && (mask & (joint == 4 ? 16 : 1 << (joint / 4 - 2))) != 0;
            if (raised) paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, dp(raised ? 5 : tip ? 3 : 2), paint);
            paint.setColor(color);
            prevX = x;
            prevY = y;
          }
        }
        paint.setColor(GOLD);
        canvas.drawRoundRect(
            dp(8),
            bottom - dp(5),
            dp(8) + (w - dp(16)) * (c >> 16 & 254) / 255f,
            bottom - dp(2),
            3,
            3,
            paint);
      }
      if (sound.error != null) message = sound.error;
      text(
          canvas,
          message.isEmpty() ? (mode == 0 ? free : prompt(c)) : message,
          w / 2,
          bottom + dp(26),
          15,
          Color.WHITE,
          Paint.Align.CENTER);
      if (debug && vision != null) {
        if (now >= refresh) {
          refresh = now + 250;
          metrics =
              "UI "
                  + fps
                  + " fps   •   "
                  + (vision.tracker.gpu ? "GPU" : "CPU")
                  + " "
                  + vision.stats.fps
                  + " fps / "
                  + vision.stats.avgMs
                  + " ms   •   Image→DSP "
                  + sound.delay
                  + " ms   •   File "
                  + sound.queued
                  + " ms   •   Coupures "
                  + sound.skips
                  + "   •   WAV perdu "
                  + sound.lost;
        }
        text(canvas, metrics, w / 2, h - dp(10), 11, SOFT, Paint.Align.CENTER);
      }
    }
  }
}
