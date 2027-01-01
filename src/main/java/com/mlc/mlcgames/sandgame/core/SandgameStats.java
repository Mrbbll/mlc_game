package com.mlc.mlcgames.sandgame.core;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 纯 Java 对局统计，使用 UUID 作为键避免 Player 引用泄漏。
 */
public class SandgameStats {

    private final Map<UUID, String> names = new HashMap<>();
    private final Map<UUID, Integer> money = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Integer> deaths = new HashMap<>();
    private final Map<UUID, Integer> sandDelivered = new HashMap<>();
    private final Map<UUID, Integer> sandStolen = new HashMap<>();

    public void clear() {
        names.clear();
        money.clear();
        kills.clear();
        deaths.clear();
        sandDelivered.clear();
        sandStolen.clear();
    }

    public void trackPlayer(UUID uuid, String name) {
        if (uuid == null) return;
        if (name != null && !name.isBlank()) {
            names.put(uuid, name);
        }
        money.putIfAbsent(uuid, 0);
        kills.putIfAbsent(uuid, 0);
        deaths.putIfAbsent(uuid, 0);
        sandDelivered.putIfAbsent(uuid, 0);
        sandStolen.putIfAbsent(uuid, 0);
    }

    public String getName(UUID uuid) {
        return names.getOrDefault(uuid, "未知玩家");
    }

    public int getMoney(UUID uuid) {
        return money.getOrDefault(uuid, 0);
    }

    public void setMoney(UUID uuid, int amount) {
        money.put(uuid, Math.max(0, amount));
    }

    public int addMoney(UUID uuid, int delta) {
        int next = Math.max(0, getMoney(uuid) + delta);
        money.put(uuid, next);
        return next;
    }

    public boolean spendMoney(UUID uuid, int price) {
        if (!SandgameRules.canAfford(getMoney(uuid), price)) {
            return false;
        }
        money.put(uuid, getMoney(uuid) - price);
        return true;
    }

    public int getKills(UUID uuid) {
        return kills.getOrDefault(uuid, 0);
    }

    public void recordKill(UUID killerUuid, String killerName) {
        if (killerUuid == null) return;
        trackPlayer(killerUuid, killerName);
        kills.put(killerUuid, getKills(killerUuid) + 1);
    }

    public int getDeaths(UUID uuid) {
        return deaths.getOrDefault(uuid, 0);
    }

    public void recordDeath(UUID victimUuid, String victimName) {
        if (victimUuid == null) return;
        trackPlayer(victimUuid, victimName);
        deaths.put(victimUuid, getDeaths(victimUuid) + 1);
    }

    public int getSandDelivered(UUID uuid) {
        return sandDelivered.getOrDefault(uuid, 0);
    }

    public void recordSandDelivered(UUID uuid, String name, int amount) {
        if (uuid == null || amount <= 0) return;
        trackPlayer(uuid, name);
        sandDelivered.put(uuid, getSandDelivered(uuid) + amount);
    }

    public int getSandStolen(UUID uuid) {
        return sandStolen.getOrDefault(uuid, 0);
    }

    public void recordSandStolen(UUID uuid, String name, int amount) {
        if (uuid == null || amount <= 0) return;
        trackPlayer(uuid, name);
        sandStolen.put(uuid, getSandStolen(uuid) + amount);
    }

    public int scoreOf(UUID uuid) {
        return getKills(uuid) * 3 + getSandDelivered(uuid) * 2 + getSandStolen(uuid) * 4;
    }

    /**
     * 按综合贡献分计算 MVP（偷沙 4 分、击杀 3 分、交沙 2 分），若均无有效贡献则返回 null。
     */
    public UUID getMvp() {
        return getMvp(names.keySet());
    }

    public UUID getMvp(Collection<UUID> candidates) {
        UUID best = null;
        int bestScore = 0;
        for (UUID uuid : candidates) {
            int score = scoreOf(uuid);
            if (score > bestScore) {
                bestScore = score;
                best = uuid;
            }
        }
        return best;
    }

    /**
     * 返回按综合贡献分降序排列的前 N 名玩家 UUID（包含有参与记录的玩家）。
     */
    public java.util.List<UUID> getTopByScore(int limit) {
        if (limit <= 0) return java.util.List.of();
        java.util.List<UUID> sorted = new java.util.ArrayList<>(names.keySet());
        sorted.sort((a, b) -> {
            int cmp = Integer.compare(scoreOf(b), scoreOf(a));
            if (cmp != 0) return cmp;
            cmp = Integer.compare(getKills(b), getKills(a));
            if (cmp != 0) return cmp;
            return Integer.compare(getDeaths(a), getDeaths(b));
        });
        return sorted.subList(0, Math.min(limit, sorted.size()));
    }

    public UUID getTopKiller() {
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

    public Map<UUID, Integer> moneyView() {
        return Collections.unmodifiableMap(money);
    }
}
