package com.mlc.mlcgames.sandgame.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 纯 Java 规则工具，不依赖 Bukkit 运行时，便于通过单元测试直接验证。
 */
public final class SandgameRules {

    private SandgameRules() {}

    /**
     * 判定胜负：
     * 0 = 继续游戏，1 = 红队胜，2 = 蓝队胜，3 = 平局。
     */
    public static int evaluateWinner(int team1Sand, int team2Sand, int team1Online, int team2Online) {
        if (team1Online <= 0 && team2Online <= 0) {
            return 3;
        }
        if (team1Online <= 0) {
            return 2;
        }
        if (team2Online <= 0) {
            return 1;
        }
        if (team1Sand <= 0 && team2Sand <= 0) {
            return 3;
        }
        if (team1Sand <= 0) {
            return 2;
        }
        if (team2Sand <= 0) {
            return 1;
        }
        return 0;
    }

    /**
     * 将进度安全钳制到 [0.0f, 1.0f]，避免 BossBar 抛 IllegalArgumentException。
     */
    public static float clampProgress(double current, double max) {
        if (max <= 0 || Double.isNaN(current) || Double.isNaN(max)) {
            return 0.0f;
        }
        double ratio = current / max;
        if (ratio <= 0.0) {
            return 0.0f;
        }
        if (ratio >= 1.0) {
            return 1.0f;
        }
        return (float) ratio;
    }

    /**
     * 余额检查。
     */
    public static boolean canAfford(int balance, int price) {
        return price >= 0 && balance >= price;
    }

    public static int missingAmount(int balance, int price) {
        return Math.max(0, price - balance);
    }

    /**
     * 格式化秒数为 MM:SS。
     */
    public static String formatDuration(long totalSeconds) {
        long clamped = Math.max(0L, totalSeconds);
        long minutes = clamped / 60L;
        long seconds = clamped % 60L;
        return String.format("%02d:%02d", minutes, seconds);
    }

    /**
     * 生成文本进度条（用于偷沙进度展示）。
     */
    public static String formatProgressBar(double ratio, int length) {
        int safeLen = Math.max(1, length);
        float clamped = clampProgress(ratio, 1.0);
        int filled = Math.round(clamped * safeLen);
        return "■".repeat(filled) + "□".repeat(safeLen - filled);
    }

    /**
     * 根据当前两队人数，把待分配玩家依次均衡分配到人数较少的一队。
     * 返回每个玩家的目标队伍编号（1 或 2）。
     */
    public static List<TeamAssignment> balanceTeams(List<UUID> unassigned, int initialTeam1Count, int initialTeam2Count) {
        int c1 = Math.max(0, initialTeam1Count);
        int c2 = Math.max(0, initialTeam2Count);
        List<TeamAssignment> result = new ArrayList<>();
        for (UUID uuid : unassigned) {
            if (c1 <= c2) {
                result.add(new TeamAssignment(uuid, 1));
                c1++;
            } else {
                result.add(new TeamAssignment(uuid, 2));
                c2++;
            }
        }
        return result;
    }

    /**
     * 判断是否应该在单人偷沙/交沙场景破除隐身。
     */
    public static boolean shouldBreakInvisibility(boolean isPlayerAttacker, boolean isAttackEvent, boolean breakOnAttack, boolean breakOnDamaged) {
        if (!isPlayerAttacker) {
            return false;
        }
        return isAttackEvent ? breakOnAttack : breakOnDamaged;
    }

    /**
     * 道具生成点判定：若该点仍有未拾取的道具，则跳过本轮生成且不发送提示。
     */
    public static boolean shouldSpawnItemAtPoint(boolean hasUnpickedItem) {
        return !hasUnpickedItem;
    }

    /**
     * 侧边栏行清理判定：返回需要重置/清空的尾行编号（从 configuredLines+1 到 maxLines）。
     */
    public static List<Integer> unusedSidebarLines(int configuredLines, int maxLines) {
        List<Integer> lines = new ArrayList<>();
        int start = Math.max(1, configuredLines + 1);
        for (int i = start; i <= maxLines; i++) {
            lines.add(i);
        }
        return lines;
    }

    /**
     * 将 defaults 中 target 缺失的键补全进去，保留 target 中已有的自定义值。
     * @return 新增的键数量
     */
    public static int mergeMissingKeys(java.util.Map<String, Object> target, java.util.Map<String, Object> defaults) {
        if (target == null || defaults == null) return 0;
        int added = 0;
        if (!target.containsKey("settings.countdown") && target.get("countdown") instanceof Number legacy) {
            int legacyVal = legacy.intValue();
            if (legacyVal >= 5) {
                target.put("settings.countdown", legacyVal);
                added++;
            }
        }
        for (java.util.Map.Entry<String, Object> entry : defaults.entrySet()) {
            if (!target.containsKey(entry.getKey())) {
                target.put(entry.getKey(), entry.getValue());
                added++;
            }
        }
        return added;
    }

    /**
     * 计算多人协同偷沙的有效步进 tick 数（1 人为 1.0x，每多 1 人乘以 coopMultiplier，最高 2.5x）。
     */
    public static int effectiveStealStep(int baseStepTicks, int thiefCount, double coopMultiplier) {
        int safeStep = Math.max(1, baseStepTicks);
        int extra = Math.max(0, thiefCount - 1);
        if (extra == 0 || coopMultiplier <= 1.0) {
            return safeStep;
        }
        double mult = Math.min(2.5, 1.0 + extra * (coopMultiplier - 1.0));
        return Math.max(1, (int) Math.round(safeStep * mult));
    }

    /**
     * 判断距离是否落在设备禁放区半径内。
     */
    public static boolean isInForbiddenZone(double distance, double noPlaceRadius) {
        return noPlaceRadius > 0.0 && distance <= noPlaceRadius;
    }

    /**
     * 计算建筑递增价格：basePrice * (1 + stepPercent * alreadyBought / 100)。
     * stepPercent <= 0 或 alreadyBought <= 0 时返回原价。
     */
    public static int calculateScaledPrice(int basePrice, int alreadyBought, double stepPercent) {
        if (basePrice <= 0) return 0;
        if (alreadyBought <= 0 || stepPercent <= 0.0) return basePrice;
        double multiplier = 1.0 + (stepPercent * alreadyBought) / 100.0;
        return (int) Math.max(basePrice, Math.round(basePrice * multiplier));
    }

    /**
     * 计算建筑/金沙批量递增总价：逐个累加 calculateScaledPrice，防止 Shift 批量购买绕过涨价。
     */
    public static int calculateBulkScaledPrice(int basePrice, int alreadyBought, int qty, double stepPercent) {
        if (qty <= 0 || basePrice <= 0) return 0;
        int total = 0;
        for (int i = 0; i < qty; i++) {
            total += calculateScaledPrice(basePrice, alreadyBought + i, stepPercent);
        }
        return total;
    }

    public record TeamAssignment(UUID playerId, int teamId) {}
}
