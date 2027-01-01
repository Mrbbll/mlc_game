package com.mlc.mlcgames.zombieday.managers;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 僵尸末日局内统计（开局时间、玩家击杀、总击杀、MVP 计算与结束原因）。 */
public final class ZombiedayStats {
    public enum EndReason {
        VICTORY,
        DEFEAT,
        FORCE
    }

    private static long startTimeMs = 0L;
    private static int totalKills = 0;
    private static int peakTurn = 0;
    private static final Map<UUID, Integer> kills = new HashMap<>();
    private static final Map<UUID, String> names = new HashMap<>();

    private ZombiedayStats() {}

    public static void reset() {
        startTimeMs = System.currentTimeMillis();
        totalKills = 0;
        peakTurn = 0;
        kills.clear();
        names.clear();
    }

    public static void recordTurn(int turn) {
        if (turn > peakTurn) {
            peakTurn = turn;
        }
    }

    public static void recordKill(Player killer) {
        totalKills++;
        if (killer != null) {
            UUID id = killer.getUniqueId();
            kills.merge(id, 1, Integer::sum);
            names.put(id, killer.getName());
        }
    }

    public static int getTotalKills() {
        return totalKills;
    }

    public static int getPeakTurn() {
        return peakTurn;
    }

    public static int getKills(UUID playerId) {
        return kills.getOrDefault(playerId, 0);
    }

    public static String getName(UUID playerId) {
        return names.getOrDefault(playerId, "未知");
    }

    public static UUID getMvp() {
        UUID best = null;
        int bestKills = 0;
        for (Map.Entry<UUID, Integer> entry : kills.entrySet()) {
            if (entry.getValue() > bestKills) {
                bestKills = entry.getValue();
                best = entry.getKey();
            }
        }
        return best;
    }

    public static String formatDuration() {
        if (startTimeMs <= 0L) return "00:00";
        long sec = Math.max(0L, (System.currentTimeMillis() - startTimeMs) / 1000L);
        long min = sec / 60L;
        long rem = sec % 60L;
        return String.format("%02d:%02d", min, rem);
    }
}
