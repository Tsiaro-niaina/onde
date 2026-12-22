package fr.onde;

import android.util.Log;

final class Telemetry {
  private int count, none, single, both, duplicate, played, drops, peakMs, lastHands;
  private int root, inv, modeChanges, degreeChanges, voiceChanges, majorI, minorI;
  private int chordOnly, expressionOnly, indexOnly, indexThumb, indexMiddle, withThumb, filteredThumb;
  private int minorCount, majorCount, changes, prev;
  private long start, totalNs, conversionNs, waitNs;
  volatile int fps, avgMs;

  void sample(
      Vision v,
      long received,
      long before,
      long converted,
      long done,
      int n,
      boolean repeated,
      int cmd) {
    if (n == 0) none++;
    else if (n == 1) single++;
    else both++;
    // Raw masks before musical stabilization. Count only paired frames for finger comparisons.
    int pose = v.pose;
    if (n == 1) {
      if ((pose & 64) != 0) chordOnly++;
      if ((pose & 0x4000) != 0) expressionOnly++;
    } else if (n == 2) {
      int fingers = pose & 31;
      if ((pose & (1 << 19)) != 0) filteredThumb++;
      if (fingers == 1) indexOnly++;
      if (fingers == 17) indexThumb++;
      if (fingers == 3) indexMiddle++;
      if ((fingers & 16) != 0) withThumb++;
    }
    if (lastHands == 2 && n < 2) drops++;
    lastHands = n;
    if (repeated) duplicate++;
    if (cmd != 0) {
      played++;
      if ((cmd & 8) != 0) minorCount++;
      else majorCount++;
      int voice = cmd >> 4 & 7;
      if (voice == 1) {
        root++;
        if ((cmd & 15) == 1) majorI++;
        if ((cmd & 15) == 9) minorI++;
      }
      if (voice == 2) inv++;
      if (prev != 0 && prev != (cmd & 0x1ffff)) {
        changes++;
        int diff = prev ^ cmd;
        if ((diff & 7) != 0) degreeChanges++;
        if ((diff & 8) != 0) modeChanges++;
        if ((diff & 112) != 0) voiceChanges++;
      }
    }
    prev = cmd & 0x1ffff;
    totalNs += done - converted;
    conversionNs += converted - before;
    waitNs += before - received;
    peakMs = Math.max(peakMs, (int) ((done - converted) / 1000000));
    if (start == 0) start = received;
    count++;
    if (done - start < 1000000000L) return;
    fps = Math.round(count * 1e9f / (done - start));
    avgMs = (int) (totalNs / count / 1000000);
    Sound sound = v.sound;
    Log.i(
        "OndeStats",
        "profile="
            + v.level
            + " size="
            + v.w
            + "x"
            + v.h
            + " gpu="
            + (v.tracker.gpu ? 1 : 0)
            + " fps="
            + fps
            + " avgMs="
            + avgMs
            + " maxMs="
            + peakMs
            + " zero="
            + none
            + " one="
            + single
            + " two="
            + both
            + " duplicate="
            + duplicate
            + " drops="
            + drops
            + " playing="
            + played
            + " major="
            + majorCount
            + " minor="
            + minorCount
            + " changes="
            + changes
            + " root="
            + root
            + " inv="
            + inv
            + " majorI="
            + majorI
            + " minorI="
            + minorI
            + " modeChanges="
            + modeChanges
            + " degreeChanges="
            + degreeChanges
            + " voiceChanges="
            + voiceChanges
            + " display="
            + (v.geometry.display * 90)
            + " sensitive="
            + (v.tracker.sensitive ? 1 : 0)
            + " chordOnly="
            + chordOnly
            + " expressionOnly="
            + expressionOnly
            + " indexOnly="
            + indexOnly
            + " indexThumb="
            + indexThumb
            + " indexMiddle="
            + indexMiddle
            + " withThumb="
            + withThumb
            + " filteredThumb="
            + filteredThumb
            + " lastDegree="
            + (cmd & 7)
            + " voice="
            + (cmd >> 4 & 7)
            + " dspMs="
            + sound.delay
            + " queueMs="
            + sound.queued
            + " underruns="
            + sound.skips
            + " convertUs="
            + conversionNs / count / 1000
            + " waitUs="
            + waitNs / count / 1000
            + " idle="
            + (v.idle ? 1 : 0)
            + " asleep="
            + (sound.sleeping ? 1 : 0)
            + " audioFrames="
            + sound.bufferFrames);
    chordOnly = expressionOnly = indexOnly = indexThumb = indexMiddle = withThumb = filteredThumb = 0;
    root = inv = modeChanges = degreeChanges = voiceChanges = majorI = minorI = 0;
    minorCount = majorCount = changes = 0;
    none = single = both = duplicate = played = drops = peakMs = count = 0;
    conversionNs = waitNs = totalNs = 0;
    start = done;
  }
}
