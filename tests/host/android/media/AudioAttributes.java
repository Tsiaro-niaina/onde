package android.media;

public class AudioAttributes {
  public static final int USAGE_GAME = 14;

  public static class Builder {
    public Builder setUsage(int v) {
      return this;
    }

    public AudioAttributes build() {
      return new AudioAttributes();
    }
  }
}
