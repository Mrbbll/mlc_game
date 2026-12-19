package com.mlc.mlcgames.party.core;

/** Race deadlines use session ticks, excluding setup and restoration time. */
public final class RaceClock {
    private int deadline;

    public RaceClock(int durationSeconds) {
        if (durationSeconds <= 0) throw new IllegalArgumentException("比赛时间必须大于零");
        deadline = Math.multiplyExact(durationSeconds, 20);
    }

    public int remainingSeconds(int elapsed) {
        return Math.max(0, Math.ceilDiv(deadline - elapsed, 20));
    }

    public boolean expired(int elapsed) {
        return elapsed >= deadline;
    }

    public boolean shorten(int elapsed, int seconds) {
        if (seconds <= 0) throw new IllegalArgumentException("剩余时间必须大于零");
        int candidate = Math.addExact(elapsed, Math.multiplyExact(seconds, 20));
        if (candidate >= deadline) return false;
        deadline = candidate;
        return true;
    }
}
