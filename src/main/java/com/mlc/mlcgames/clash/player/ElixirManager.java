package com.mlc.mlcgames.clash.player;

import org.bukkit.entity.Player;

/**
 * 圣水费用管理器（0~10 上限，严格与经验条同步）。
 * 自然增长与圣水炼药塔个人回复均受 10 费上限钳制。
 */
public final class ElixirManager {
    private final int maxElixir;
    private double value;

    public ElixirManager(int maxElixir, double initialValue) {
        this.maxElixir = Math.max(1, maxElixir);
        this.value = Math.clamp(initialValue, 0.0, this.maxElixir);
    }

    /** 按经过的 tick 推进自然回费。 */
    public void tick(int deltaTicks, double intervalSeconds, double phaseMultiplier, double mapMultiplier) {
        if (phaseMultiplier <= 0.0 || mapMultiplier <= 0.0 || intervalSeconds <= 0.0) return;
        double deltaSec = deltaTicks / 20.0;
        double gain = (deltaSec / intervalSeconds) * phaseMultiplier * mapMultiplier;
        add(gain);
    }

    public void add(double amount) {
        if (amount <= 0.0) return;
        value = Math.min(maxElixir, value + amount);
    }

    public boolean canAfford(int cost) {
        return value + 1e-6 >= cost;
    }

    public boolean spend(int cost) {
        if (!canAfford(cost)) return false;
        value = Math.max(0.0, value - cost);
        return true;
    }

    public int whole() {
        return (int) Math.floor(value + 1e-6);
    }

    public double raw() {
        return value;
    }

    public float progress() {
        if (whole() >= maxElixir) return 0.999f;
        return (float) Math.clamp(value - whole(), 0.0, 0.999);
    }

    public void syncXpBar(Player player) {
        if (player == null || !player.isOnline()) return;
        int lvl = whole();
        float prog = progress();
        if (player.getLevel() != lvl) player.setLevel(lvl);
        if (Math.abs(player.getExp() - prog) > 0.005f) player.setExp(prog);
    }
}
