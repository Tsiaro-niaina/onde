package fr.onde;

import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.LinearLayout;

// A single UI-only snapshot per opening. Draw a legible tinted pane even
// when a surface is unavailable, the activity pauses or PixelCopy fails.
final class GlassPane extends LinearLayout {
  private final Main host;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final RectF bounds = new RectF();
  private final Path shape = new Path();
  private final int radius;
  private Bitmap backdrop;
  private Shader tint, mint, apricot, rim;
  private int generation;

  GlassPane(Main host) {
    super(host);
    this.host = host;
    radius = host.dp(25);
    setOrientation(VERTICAL);
    setWillNotDraw(false);
    setPadding(host.dp(12), host.dp(3), host.dp(12), host.dp(11));
  }

  @Override
  protected void onMeasure(int w, int h) {
    int limit = host.stage.getHeight() + host.dp(36);
    if (limit > 0) {
      if (MeasureSpec.getMode(h) != MeasureSpec.UNSPECIFIED)
        limit = Math.min(limit, MeasureSpec.getSize(h));
      h = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST);
    }
    super.onMeasure(w, h);
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldW, int oldH) {
    if (w <= 0 || h <= 0) return;
    float pad = Math.max(1f, host.dp(1) * .5f);
    bounds.set(pad, pad, w - pad, h - pad);
    shape.reset();
    shape.addRoundRect(bounds, radius, radius, Path.Direction.CW);
    tint =
        new LinearGradient(
            0,
            0,
            w * .65f,
            h,
            new int[] {0xae37565e, 0xb418303d, 0xc117252e},
            null,
            Shader.TileMode.CLAMP);
    mint =
        new RadialGradient(
            w * .18f, -h * .2f, w * .64f, 0x3691eed0, 0x0091eed0, Shader.TileMode.CLAMP);
    apricot = new RadialGradient(w, h, w * .54f, 0x29ffc591, 0x00ffc591, Shader.TileMode.CLAMP);
    rim =
        new LinearGradient(
            0,
            0,
            w * .72f,
            h,
            new int[] {0xcaf1fffa, 0x3aafffe8, 0x13ffffff, 0x71ffdfc0},
            null,
            Shader.TileMode.CLAMP);
    backdrop = null;
    int token = ++generation;
    post(() -> capture(token));
  }

  private void capture(int token) {
    if (!isAttachedToWindow() || generation != token || host.isFinishing()) return;
    Window window = host.getWindow();
    View decor = window.getDecorView();
    int[] panel = new int[2], origin = new int[2];
    getLocationOnScreen(panel);
    decor.getLocationOnScreen(origin);
    int x = panel[0] - origin[0], y = panel[1] - origin[1];
    Rect src = new Rect(x, y, x + getWidth(), y + getHeight());
    if (!src.intersect(0, 0, decor.getWidth(), decor.getHeight())) return;
    int w = Math.max(1, Math.min(220, src.width() / 4));
    int h = Math.max(1, Math.min(150, src.height() * w / src.width()));
    Bitmap sample = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    try {
      PixelCopy.request(
          window,
          src,
          sample,
          result -> {
            if (result != PixelCopy.SUCCESS || !isAttachedToWindow() || generation != token) return;
            int[] rgb = new int[w * h];
            sample.getPixels(rgb, 0, w, 0, 0, w, h);
            GlassOptics.frost(rgb, w, h);
            sample.setPixels(rgb, 0, w, 0, 0, w, h);
            backdrop = sample;
            invalidate();
          },
          new Handler(Looper.getMainLooper()));
    } catch (IllegalArgumentException ignored) {
      // Window surface already released during an orientation change.
    }
  }

  @Override
  protected void onDetachedFromWindow() {
    generation++;
    backdrop = null;
    super.onDetachedFromWindow();
  }

  @Override
  protected void onDraw(Canvas canvas) {
    int save = canvas.save();
    canvas.clipPath(shape);
    paint.setStyle(Paint.Style.FILL);
    paint.setShader(null);
    paint.setColor(Main.INK);
    if (backdrop != null) canvas.drawBitmap(backdrop, null, bounds, paint);
    else canvas.drawColor(Main.INK);
    paint.setShader(tint);
    canvas.drawRect(bounds, paint);
    paint.setShader(mint);
    canvas.drawRect(bounds, paint);
    paint.setShader(apricot);
    canvas.drawRect(bounds, paint);
    canvas.restoreToCount(save);
    paint.setShader(rim);
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(Math.max(1, host.dp(1) * .75f));
    canvas.drawPath(shape, paint);
  }
}
