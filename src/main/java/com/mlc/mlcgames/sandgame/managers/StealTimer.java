package com.mlc.mlcgames.sandgame.managers;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import com.mlc.mlcgames.sandgame.core.StealProgressTracker;
import com.mlc.mlcgames.sandgame.gamephase.end;
import com.mlc.mlcgames.sandgame.items.itemmanager;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Map;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

/**
 * 交沙与偷沙高频检测器（默认每 5 tick = 4Hz 运行一次）：
 * - 修复原版每 1 tick 刷新侧边栏和播尖锐音效的严重性能/体验问题
 * - 使用 StealProgressTracker 防止离开残留进度瞬偷
 * - 提供清晰的进度条、升调音效、粒子提示与被偷队警报
 */
public class StealTimer extends BukkitRunnable {

    private final int stepTicks;

    public StealTimer() {
        this.stepTicks = Math.max(1, Sandgame.config.stealCheckIntervalTicks);
    }

    @Override
    public void run() {
        if (!Sandgame.isstart) {
            this.cancel();
            return;
        }

        // 先检测己方交沙（响应比 1s Timer 更快更丝滑）
        checkDeliver(1);
        checkDeliver(2);

        // 检测偷沙（红队沙库被蓝队偷、蓝队沙库被红队偷）
        if (checkSteal(1, 2, Sandgame.stealTracker1)) {
            return;
        }
        checkSteal(2, 1, Sandgame.stealTracker2);
    }

    /**
     * 受击打断偷沙：若该玩家正在偷任一队伍的沙子，立即清空其进度并提示。
     */
    public static void interruptThief(Player victim) {
        if (victim == null || !Sandgame.config.stealInterruptOnDamage) return;
        boolean interrupted = Sandgame.stealTracker1.interrupt(victim.getUniqueId())
                || Sandgame.stealTracker2.interrupt(victim.getUniqueId());
        if (interrupted) {
            victim.sendMessage(Sandgame.config.prefixed("steal_interrupted"));
            victim.sendActionBar(miniMessage.deserialize("<red><b>✖ 偷沙已被打断！</b>"));
            victim.playSound(victim.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.55f, 1.4f);
            Sidebarmanager.updatesidebar();
        }
    }

    private void checkDeliver(int teamId) {
        Location baseLoc = Sandgame.getTeamSandLocation(teamId);
        if (baseLoc == null || baseLoc.getWorld() == null) return;
        double radius = Sandgame.config.sandBaseRadius;

        for (Player player : baseLoc.getNearbyPlayers(radius)) {
            if (Sandgame.getTeamId(player) != teamId || player.getGameMode() != GameMode.ADVENTURE) {
                continue;
            }
            int delivered = consumeAllSand(player);
            if (delivered <= 0) continue;

            Sandgame.addTeamSand(teamId, delivered);
            Sandgame.stats.recordSandDelivered(player.getUniqueId(), player.getName(), delivered);
            int reward = delivered * Sandgame.config.deliverRewardPerSand;
            if (reward > 0) {
                Sandgame.stats.addMoney(player.getUniqueId(), reward);
            }

            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.6f);
            baseLoc.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, baseLoc.clone().add(0, 1.0, 0), 18, 0.4, 0.4, 0.4, 0.05);

            String msgKey = teamId == 1 ? "team_1_sand_bring" : "team_2_sand_bring";
            Sandgame.broadcast(Sandgame.config.prefixed(msgKey,
                    SandgameConfig.unparsed("player", player.getName()),
                    SandgameConfig.unparsed("amount", delivered),
                    SandgameConfig.unparsed("count", Sandgame.getTeamSandCount(teamId))));

            Timer.updateHolograms();
            Bossbarmanager.updateBossBar();
            Sidebarmanager.updatesidebar();
        }
    }

    private boolean checkSteal(int targetTeamId, int thiefTeamId, StealProgressTracker tracker) {
        Location baseLoc = Sandgame.getTeamSandLocation(targetTeamId);
        if (baseLoc == null || baseLoc.getWorld() == null) {
            tracker.reset();
            return false;
        }
        double radius = Sandgame.config.sandBaseRadius;

        // 选择当前站在沙库内最合适的敌方存活玩家，并统计同队协同人数加速偷沙
        Player candidate = null;
        int thiefCount = 0;
        for (Player player : baseLoc.getNearbyPlayers(radius)) {
            if (Sandgame.getTeamId(player) != thiefTeamId || player.getGameMode() != GameMode.ADVENTURE) {
                continue;
            }
            thiefCount++;
            if (player.getUniqueId().equals(tracker.getActiveThief())) {
                candidate = player;
            } else if (candidate == null) {
                candidate = player;
            }
        }

        int effectiveStep = SandgameRules.effectiveStealStep(stepTicks, thiefCount, Sandgame.config.stealCoopMultiplier);
        long now = System.currentTimeMillis();
        StealProgressTracker.StealTickResult res = tracker.tick(
                candidate == null ? null : candidate.getUniqueId(),
                effectiveStep,
                Sandgame.config.stealTicks,
                now,
                Sandgame.config.stealAlertCooldownMs
        );

        if (res.cancelled()) {
            Sidebarmanager.updatesidebar();
            return false;
        }
        if (!res.active() || candidate == null) {
            return false;
        }

        if (res.shouldAlertDefenders()) {
            String alertKey = targetTeamId == 1 ? "steal_alert_team_1" : "steal_alert_team_2";
            var defenders = Teammanager.getteamplayer(targetTeamId == 1 ? Teammanager.sandgame_team_1 : Teammanager.sandgame_team_2);
            for (Player def : defenders) {
                def.sendMessage(Sandgame.config.prefixed(alertKey));
                def.playSound(def.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, 0.8f);
            }
            Sidebarmanager.updatesidebar();
        }

        if (res.completed()) {
            Sandgame.addTeamSand(targetTeamId, -1);
            Sandgame.stats.recordSandStolen(candidate.getUniqueId(), candidate.getName(), 1);
            if (Sandgame.config.stealReward > 0) {
                Sandgame.stats.addMoney(candidate.getUniqueId(), Sandgame.config.stealReward);
            }

            // 背包满则掉落在脚下，避免沙子凭空消失
            final Player thief = candidate;
            Map<Integer, ItemStack> leftover = thief.getInventory().addItem(itemmanager.createSand(1));
            leftover.values().forEach(item -> {
                var drop = thief.getWorld().dropItemNaturally(thief.getLocation(), item);
                drop.setUnlimitedLifetime(true);
                Sandgame.trackEntity(drop);
            });

            candidate.playSound(candidate.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.3f);
            baseLoc.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, baseLoc.clone().add(0, 1.0, 0), 20, 0.4, 0.5, 0.4, 0.05);

            String msgKey = targetTeamId == 1 ? "team_1_sand_steal" : "team_2_sand_steal";
            Sandgame.broadcast(Sandgame.config.prefixed(msgKey,
                    SandgameConfig.unparsed("player", candidate.getName()),
                    SandgameConfig.unparsed("count", Sandgame.getTeamSandCount(targetTeamId))));

            Timer.updateHolograms();
            Bossbarmanager.updateBossBar();
            Sidebarmanager.updatesidebar();

            if (Sandgame.getTeamSandCount(targetTeamId) <= 0) {
                end.endgame_with_winner(thiefTeamId);
                return true;
            }
        } else {
            int percent = Math.round(res.progress() * 100f);
            String bar = SandgameRules.formatProgressBar(res.progress(), 10);
            String coopTag = thiefCount > 1 ? " <aqua>×" + thiefCount + "协同加速" : "";
            candidate.sendActionBar(miniMessage.deserialize(
                    "<gold>偷沙中 <yellow>[" + bar + "] <white><b>" + percent + "%" + coopTag
            ));
            candidate.playSound(candidate.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.55f, 0.7f + res.progress() * 1.1f);
            baseLoc.getWorld().spawnParticle(Particle.CRIT, baseLoc.clone().add(0, 0.9, 0), 4, 0.3, 0.3, 0.3, 0.02);
        }
        return false;
    }

    private int consumeAllSand(Player player) {
        int total = 0;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && item.getType() == Material.SAND) {
                total += item.getAmount();
                inv.setItem(i, null);
            }
        }
        return total;
    }
}
