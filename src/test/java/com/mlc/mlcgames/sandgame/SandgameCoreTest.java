package com.mlc.mlcgames.sandgame;

import com.mlc.mlcgames.sandgame.core.SandgameRules;
import com.mlc.mlcgames.sandgame.core.SandgameStats;
import com.mlc.mlcgames.sandgame.core.StealProgressTracker;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SandgameCoreTest {

    @Test
    void evaluateWinnerHandlesSandQuitAndDraw() {
        assertEquals(0, SandgameRules.evaluateWinner(5, 5, 2, 2));
        assertEquals(1, SandgameRules.evaluateWinner(4, 0, 2, 2));
        assertEquals(2, SandgameRules.evaluateWinner(0, 4, 2, 2));
        assertEquals(3, SandgameRules.evaluateWinner(0, 0, 2, 2));
        assertEquals(2, SandgameRules.evaluateWinner(10, 1, 0, 1));
        assertEquals(1, SandgameRules.evaluateWinner(1, 10, 1, 0));
        assertEquals(3, SandgameRules.evaluateWinner(5, 5, 0, 0));
    }

    @Test
    void clampProgressNeverExceedsUnitRange() {
        assertEquals(0.0f, SandgameRules.clampProgress(-5, 30));
        assertEquals(0.0f, SandgameRules.clampProgress(10, 0));
        assertEquals(0.0f, SandgameRules.clampProgress(Double.NaN, 30));
        assertEquals(0.5f, SandgameRules.clampProgress(15, 30), 1e-6f);
        assertEquals(1.0f, SandgameRules.clampProgress(45, 30));
    }

    @Test
    void economyFormattingAndBalancingWork() {
        assertTrue(SandgameRules.canAfford(300, 300));
        assertFalse(SandgameRules.canAfford(299, 300));
        assertEquals(50, SandgameRules.missingAmount(250, 300));
        assertEquals(0, SandgameRules.missingAmount(500, 300));
        assertEquals("02:05", SandgameRules.formatDuration(125));
        assertEquals("00:00", SandgameRules.formatDuration(-10));
        assertEquals("■■■■■□□□□□", SandgameRules.formatProgressBar(0.5, 10));

        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        List<SandgameRules.TeamAssignment> assignments = SandgameRules.balanceTeams(List.of(a, b, c), 2, 0);
        assertEquals(2, assignments.get(0).teamId());
        assertEquals(2, assignments.get(1).teamId());
        assertEquals(1, assignments.get(2).teamId());
    }

    @Test
    void invisibilityBreakRespectsFlags() {
        assertTrue(SandgameRules.shouldBreakInvisibility(true, true, true, false));
        assertFalse(SandgameRules.shouldBreakInvisibility(true, true, false, true));
        assertTrue(SandgameRules.shouldBreakInvisibility(true, false, false, true));
        assertFalse(SandgameRules.shouldBreakInvisibility(false, true, true, true));
    }

    @Test
    void itemSpawnSkipsWhenUnpickedItemExists() {
        assertTrue(SandgameRules.shouldSpawnItemAtPoint(false));
        assertFalse(SandgameRules.shouldSpawnItemAtPoint(true));
    }

    @Test
    void stealTrackerResetsOnLeaveOrThiefSwitchAndThrottlesAlerts() {
        StealProgressTracker tracker = new StealProgressTracker();
        UUID thiefA = UUID.randomUUID();
        UUID thiefB = UUID.randomUUID();

        var r1 = tracker.tick(thiefA, 20, 60, 1000L, 4000L);
        assertTrue(r1.active());
        assertFalse(r1.completed());
        assertTrue(r1.shouldAlertDefenders());
        assertEquals(20, tracker.getElapsedTicks());

        // 冷却期内不再重复报警
        var r2 = tracker.tick(thiefA, 20, 60, 2000L, 4000L);
        assertFalse(r2.shouldAlertDefenders());
        assertEquals(40, tracker.getElapsedTicks());

        // 离开范围必须重置进度，杜绝卡进度瞬偷
        var leave = tracker.tick(null, 5, 60, 2500L, 4000L);
        assertTrue(leave.cancelled());
        assertFalse(leave.active());
        assertEquals(0, tracker.getElapsedTicks());

        // 换人后从 0 重新计算，且超过冷却时间重新触发警报
        var r3 = tracker.tick(thiefB, 30, 60, 6000L, 4000L);
        assertTrue(r3.shouldAlertDefenders());
        assertEquals(30, tracker.getElapsedTicks());

        var r4 = tracker.tick(thiefB, 30, 60, 6500L, 4000L);
        assertTrue(r4.completed());
        assertEquals(0, tracker.getElapsedTicks());
    }

    @Test
    void unusedSidebarLinesAndConfigMergeWork() {
        assertEquals(List.of(8, 9), SandgameRules.unusedSidebarLines(7, 9));
        assertEquals(List.of(), SandgameRules.unusedSidebarLines(9, 9));

        Map<String, Object> existing = new HashMap<>();
        existing.put("countdown", 45);
        existing.put("prices.sand", 1500);
        existing.put("messages.custom_keep", "hello");

        Map<String, Object> defaults = new HashMap<>();
        defaults.put("settings.countdown", 30);
        defaults.put("settings.item_spawn_check_radius", 2.0);
        defaults.put("prices.sand", 1000);
        defaults.put("prices.ironsword", 600);
        defaults.put("messages.item_spawn", "spawned");

        int added = SandgameRules.mergeMissingKeys(existing, defaults);
        assertEquals(4, added);
        assertEquals(45, existing.get("settings.countdown"));
        assertEquals(2.0, existing.get("settings.item_spawn_check_radius"));
        assertEquals(1500, existing.get("prices.sand"));
        assertEquals(600, existing.get("prices.ironsword"));
        assertEquals("spawned", existing.get("messages.item_spawn"));
        assertEquals("hello", existing.get("messages.custom_keep"));
    }

    @Test
    void statsTrackEconomyAndComputeMvp() {
        SandgameStats stats = new SandgameStats();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        stats.trackPlayer(alice, "Alice");
        stats.trackPlayer(bob, "Bob");
        assertNull(stats.getMvp());

        stats.addMoney(alice, 200);
        assertFalse(stats.spendMoney(alice, 250));
        assertTrue(stats.spendMoney(alice, 150));
        assertEquals(50, stats.getMoney(alice));

        stats.recordKill(alice, "Alice"); // 3
        stats.recordSandDelivered(alice, "Alice", 1); // +2 = 5
        stats.recordSandStolen(bob, "Bob", 2); // 8
        assertEquals(bob, stats.getMvp());
        assertEquals(alice, stats.getTopKiller());
        assertEquals("Bob", stats.getName(bob));
        assertEquals(List.of(bob, alice), stats.getTopByScore(3));
    }

    @Test
    void coopStealInterruptAndForbiddenZoneWork() {
        assertEquals(5, SandgameRules.effectiveStealStep(5, 1, 1.5));
        assertEquals(8, SandgameRules.effectiveStealStep(5, 2, 1.5));
        assertEquals(13, SandgameRules.effectiveStealStep(5, 10, 1.5)); // capped at 2.5x

        assertTrue(SandgameRules.isInForbiddenZone(3.5, 3.5));
        assertFalse(SandgameRules.isInForbiddenZone(3.6, 3.5));
        assertFalse(SandgameRules.isInForbiddenZone(0.0, 0.0));

        StealProgressTracker tracker = new StealProgressTracker();
        UUID thief = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        tracker.tick(thief, 20, 60, 1000L, 4000L);
        assertFalse(tracker.interrupt(other));
        assertEquals(20, tracker.getElapsedTicks());
        assertTrue(tracker.interrupt(thief));
        assertEquals(0, tracker.getElapsedTicks());
        assertFalse(tracker.isStealing());
    }

    @Test
    void buildingPriceScalesByPurchaseCount() {
        assertEquals(400, SandgameRules.calculateScaledPrice(400, 0, 50.0));
        assertEquals(600, SandgameRules.calculateScaledPrice(400, 1, 50.0));
        assertEquals(800, SandgameRules.calculateScaledPrice(400, 2, 50.0));
        assertEquals(300, SandgameRules.calculateScaledPrice(300, 0, 50.0));
        assertEquals(450, SandgameRules.calculateScaledPrice(300, 1, 50.0));
        // stepPercent = 0 关闭涨价
        assertEquals(400, SandgameRules.calculateScaledPrice(400, 5, 0.0));
        // 批量递增总价防 Shift 绕过涨价：1200 + 1800 + 2400 + 3000 = 8400
        assertEquals(8400, SandgameRules.calculateBulkScaledPrice(1200, 0, 4, 50.0));
    }
}
