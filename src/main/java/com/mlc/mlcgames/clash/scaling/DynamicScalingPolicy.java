package com.mlc.mlcgames.clash.scaling;

import com.mlc.mlcgames.clash.tower.TowerRole;

/**
 * 1v1 ~ 10v10 随机人数动态适配公式（无单位/建筑数量上限）。
 * - 单人 1x 基础回费周期硬上限 4.0s
 * - 少打多/掉线实时补速，最低 1.8s
 * - 主塔三维强化：血量、攻速、齐射目标数
 */
public final class DynamicScalingPolicy {
    public static final double PRINCESS_BASE_HP = 2500.0;
    public static final double PRINCESS_BASE_DAMAGE = 90.0;
    public static final int PRINCESS_BASE_INTERVAL = 16;
    public static final int PRINCESS_MIN_INTERVAL = 6;
    public static final double PRINCESS_RANGE = 7.5;

    public static final double KING_BASE_HP = 4200.0;
    public static final double KING_BASE_DAMAGE = 110.0;
    public static final int KING_BASE_INTERVAL = 20;
    public static final int KING_MIN_INTERVAL = 8;
    public static final double KING_RANGE = 7.0;

    private DynamicScalingPolicy() {}

    /** 1x 阶段基础回费周期（秒/费），N=1 → 2.8s，N=10 → 4.0s。 */
    public static double baseElixirIntervalSeconds(int teamSize) {
        int n = Math.clamp(teamSize, 1, 10);
        return Math.min(4.0, 2.8 + 1.2 * (n - 1) / 9.0);
    }

    /** 计入少打多实时补速后的单人 1x 回费周期（秒/费）。 */
    public static double finalElixirIntervalSeconds(int myTeamSize, int oppTeamSize) {
        int mine = Math.max(1, myTeamSize);
        int opp = Math.max(1, oppTeamSize);
        if (mine < opp) {
            double compensated = baseElixirIntervalSeconds(opp) * ((double) mine / opp);
            return Math.max(1.8, compensated);
        }
        return baseElixirIntervalSeconds(mine);
    }

    /** 塔血量倍率：1 + 0.65 * (N - 1)。 */
    public static double towerHpMultiplier(int maxTeamSize) {
        int n = Math.max(1, maxTeamSize);
        return 1.0 + 0.65 * (n - 1);
    }

    public static double towerMaxHp(TowerRole role, int maxTeamSize) {
        double base = role == TowerRole.KING ? KING_BASE_HP : PRINCESS_BASE_HP;
        return Math.round(base * towerHpMultiplier(maxTeamSize));
    }

    public static double towerDamage(TowerRole role) {
        return role == TowerRole.KING ? KING_BASE_DAMAGE : PRINCESS_BASE_DAMAGE;
    }

    public static double towerRange(TowerRole role) {
        return role == TowerRole.KING ? KING_RANGE : PRINCESS_RANGE;
    }

    /** 动态攻击间隔（tick）：round(base / (1 + 0.18*(N-1)))，不低于最小值。 */
    public static int towerAttackIntervalTicks(TowerRole role, int maxTeamSize) {
        int n = Math.max(1, maxTeamSize);
        int base = role == TowerRole.KING ? KING_BASE_INTERVAL : PRINCESS_BASE_INTERVAL;
        int min = role == TowerRole.KING ? KING_MIN_INTERVAL : PRINCESS_MIN_INTERVAL;
        return Math.max(min, (int) Math.round(base / (1.0 + 0.18 * (n - 1))));
    }

    /** 齐射目标数：min(6, 1 + ceil((N-1)/2))。 */
    public static int towerVolleyTargets(int maxTeamSize) {
        int n = Math.max(1, maxTeamSize);
        return Math.min(6, 1 + ((n - 1) + 1) / 2);
    }
}
