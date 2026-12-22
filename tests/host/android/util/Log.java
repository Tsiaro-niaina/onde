package android.util;

public class Log {
  public static String last;

  public static int i(String tag, String text) {
    last = tag + " " + text;
    return 0;
  }
}
