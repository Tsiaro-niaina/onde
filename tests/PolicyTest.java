package fr.onde;

class PolicyTest {
  public static void main(String[] args) {
    assert Policy.rest(10, 0, false);
    assert !Policy.rest(3000000000L, 0, true);
    assert !Policy.rest(2000000001L, 1, false);
    assert Policy.rest(2000000002L, 1, false);
    assert !Policy.preferGpu(20000, 0);
    assert !Policy.preferGpu(20000, 17001);
    assert Policy.preferGpu(20000, 17000);
    assert Policy.side(true, false, .1f, .9f) == 1;
    assert Policy.side(false, true, .9f, .1f) == 0;
    assert Policy.side(true, true, .1f, .9f) == 1;
    assert Policy.side(false, false, .9f, .1f) == 0;
    assert Policy.side(false, true, .8f, Float.NaN) == 0;
    assert Policy.side(true, false, .2f, Float.NaN) == 1;
    assert Policy.side(true, false, .49f, .51f) == 0;
    Policy control = new Policy(2);
    assert control.adapt(2, false, 100) == 2;
    assert control.adapt(2, false, 100) == 1;
    assert control.adapt(2, true, 20) == 0;
    for (int i = 0; i < 3; i++) assert control.adapt(2, false, 20) == 0;
    assert control.adapt(2, false, 20) == 1;
    for (int level = 0; level <= 3; level++) {
      Policy cadence = new Policy(0);
      int frames = 0;
      for (int i = 0; i < 300; i++)
        if (cadence.accept(1000000000L + i * 1000000000L / 30, level, level == 3, false)) frames++;
      assert Math.abs(frames - new int[] {150, 225, 300, 80}[level]) <= 2 : frames;
    }
    System.out.println("Policy OK");
  }
}
