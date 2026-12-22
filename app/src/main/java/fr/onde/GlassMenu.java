package fr.onde;

import static fr.onde.Main.*;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

final class GlassMenu {
  private final Main host;
  private final Dialog dialog;
  private final LinearLayout content;
  private final int width;

  static RippleDrawable surface(Main host, int top, int bottom, int edge, int radius) {
    GradientDrawable fill =
        new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {top, bottom});
    fill.setCornerRadius(host.dp(radius));
    fill.setStroke(Math.max(1, host.dp(1) / 2), edge);
    return new RippleDrawable(ColorStateList.valueOf(0x4591eed0), fill, null);
  }

  static ImageView icon(Main host, int id, int color) {
    ImageView image = new ImageView(host);
    image.setImageResource(id);
    image.setColorFilter(color);
    image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return image;
  }

  static TextView label(Main host, String str, int size, int color) {
    TextView t = new TextView(host);
    t.setText(str);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    t.setGravity(Gravity.CENTER_VERTICAL);
    t.setIncludeFontPadding(false);
    return t;
  }

  private GlassMenu(Main host, String title, int preferred) {
    this.host = host;
    width = Math.min(host.dp(preferred), host.stage.getWidth() - host.dp(24));
    dialog = new Dialog(host, android.R.style.Theme_Material_Dialog_NoActionBar);
    dialog.setTitle(title);
    dialog.setCanceledOnTouchOutside(true);
    Window window = dialog.getWindow();
    window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    window.setDimAmount(.34f);
    GlassPane pane = new GlassPane(host);
    LinearLayout header = new LinearLayout(host);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPadding(host.dp(6), 0, 0, 0);
    TextView heading = label(host, title, 19, 0xfff5fffd);
    heading.setAccessibilityHeading(true);
    header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
    ImageView close = icon(host, R.drawable.ic_close, 0xffe1f3f0);
    close.setContentDescription("Fermer");
    close.setFocusable(true);
    int pad = host.dp(13);
    close.setPadding(pad, pad, pad, pad);
    close.setBackground(surface(host, 0x18ffffff, 0x07ffffff, 0x22ffffff, 24));
    close.setOnClickListener(v -> dialog.dismiss());
    header.addView(close, host.dp(48), host.dp(48));
    pane.addView(header, -1, host.dp(54));
    ScrollView scroll = new ScrollView(host);
    scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
    content = new LinearLayout(host);
    content.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(content, -1, -2);
    pane.addView(scroll, -1, -2);
    dialog.setContentView(pane);
  }

  private void show() {
    dialog.show();
    dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
  }

  static void info(Main host, String title, String message) {
    GlassMenu menu = new GlassMenu(host, title, 520);
    TextView text = label(host, message, 15, 0xffe3efef);
    text.setTypeface(Typeface.DEFAULT);
    text.setLineSpacing(host.dp(3), 1f);
    int pad = host.dp(9);
    text.setPadding(pad, pad, pad, pad);
    menu.content.addView(text);
    menu.show();
  }

  static void choose(Main host, String title, String[] options, int selected, IntConsumer action) {
    boolean keys = options == KEYS;
    GlassMenu menu = new GlassMenu(host, title, keys ? 446 : 396);
    menu.rows(options, selected, keys ? 4 : 1, false, action);
    menu.show();
  }

  static void settings(Main host, String[] options, IntConsumer action) {
    GlassMenu menu = new GlassMenu(host, "Réglages", 576);
    menu.rows(options, -1, menu.width >= host.dp(552) ? 2 : 1, true, action);
    menu.show();
  }

  private void rows(
      String[] items, int selected, int columns, boolean settings, IntConsumer action) {
    boolean keys = items == KEYS;
    for (int start = 0; start < items.length; start += columns) {
      LinearLayout row = new LinearLayout(host);
      for (int j = 0; j < columns && start + j < items.length; j++) {
        int i = start + j;
        boolean active = i == selected;
        LinearLayout cell = new LinearLayout(host);
        cell.setGravity(keys ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
        cell.setMinimumHeight(host.dp(keys ? 52 : 48));
        cell.setFocusable(true);
        cell.setSelected(active);
        cell.setContentDescription(items[i]);
        int pad = host.dp(keys ? 5 : 13);
        cell.setPadding(pad, host.dp(4), pad, host.dp(4));
        cell.setBackground(
            active
                ? surface(host, 0xffa7f6db, 0xff78d8c1, 0xffd1fff1, 14)
                : surface(host, 0x17ffffff, 0x08ffffff, 0x24ffffff, 14));
        String[] parts = settings ? items[i].split(" · ", 2) : new String[] {items[i]};
        TextView title = label(host, parts[0], keys ? 17 : 15, active ? INK : 0xffeef7f7);
        if (keys) title.setGravity(Gravity.CENTER);
        cell.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        if (parts.length > 1) {
          TextView value = label(host, parts[1], 13, MINT);
          value.setMaxWidth(host.dp(135));
          value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
          cell.addView(value);
        }
        if (!keys) {
          ImageView right =
              icon(
                  host,
                  active ? R.drawable.ic_check : R.drawable.ic_arrow,
                  active ? INK : 0xffacc8cb);
          LinearLayout.LayoutParams trailing =
              new LinearLayout.LayoutParams(host.dp(17), host.dp(17));
          trailing.leftMargin = host.dp(6);
          cell.addView(right, trailing);
        }
        cell.setOnClickListener(
            v -> {
              dialog.dismiss();
              action.accept(i);
            });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        if (j > 0) lp.leftMargin = host.dp(5);
        row.addView(cell, lp);
      }
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
      if (start > 0) lp.topMargin = host.dp(keys ? 6 : 3);
      content.addView(row, lp);
    }
  }
}
