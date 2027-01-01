package com.mlc.mlcgames.sandgame.core;

import java.util.UUID;

/**
 * 纯 Java 偷沙进度状态机，解决原 StealTimer 中：
 * - 离开后残留进度导致瞬偷
 * - 多玩家切换时进度异常
 * - 每 tick 无节制播报/音效
 */
public class StealProgressTracker {

    private UUID activeThief;
    private int elapsedTicks;
    private boolean hasAlerted;
    private long lastAlertTimeMs;

    public void reset() {
        activeThief = null;
        elapsedTicks = 0;
    }

    /**
     * 若指定玩家正在偷沙，则打断并清空其进度；返回 true 表示确实打断了该玩家。
     */
    public boolean interrupt(UUID victimUuid) {
        if (victimUuid != null && victimUuid.equals(activeThief) && elapsedTicks > 0) {
            reset();
            return true;
        }
        return false;
    }

    public UUID getActiveThief() {
        return activeThief;
    }

    public int getElapsedTicks() {
        return elapsedTicks;
    }

    public boolean isStealing() {
        return activeThief != null && elapsedTicks > 0;
    }

    public float getProgress(int requiredTicks) {
        return SandgameRules.clampProgress(elapsedTicks, Math.max(1, requiredTicks));
    }

    /**
     * 推进一次偷沙判定。
     *
     * @param thiefCandidate 当前在沙库范围内最合适的偷沙者（无则传 null）
     * @param tickStep       本次推进的 tick 数
     * @param requiredTicks  偷取 1 个沙子需要的总 tick 数
     * @param nowMs          当前时间戳（毫秒）
     * @param alertCooldownMs 被偷队伍警报冷却（毫秒）
     */
    public StealTickResult tick(UUID thiefCandidate, int tickStep, int requiredTicks, long nowMs, long alertCooldownMs) {
        if (thiefCandidate == null) {
            boolean wasActive = activeThief != null;
            reset();
            return new StealTickResult(false, false, false, wasActive, 0.0f);
        }

        int safeRequired = Math.max(1, requiredTicks);
        int safeStep = Math.max(1, tickStep);

        boolean thiefChanged = !thiefCandidate.equals(activeThief);
        if (thiefChanged) {
            activeThief = thiefCandidate;
            elapsedTicks = 0;
        }

        elapsedTicks += safeStep;

        boolean shouldAlert = !hasAlerted || (nowMs - lastAlertTimeMs) >= Math.max(0L, alertCooldownMs);
        if (shouldAlert) {
            hasAlerted = true;
            lastAlertTimeMs = nowMs;
        }

        if (elapsedTicks >= safeRequired) {
            elapsedTicks = 0;
            return new StealTickResult(true, true, shouldAlert, false, 1.0f);
        }

        return new StealTickResult(true, false, shouldAlert, false, getProgress(safeRequired));
    }

    public record StealTickResult(
            boolean active,
            boolean completed,
            boolean shouldAlertDefenders,
            boolean cancelled,
            float progress
    ) {}
}
