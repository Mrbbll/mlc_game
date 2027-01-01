package com.mlc.mlcgames.sandgame.managers;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import com.mlc.mlcgames.sandgame.gamephase.end;
import com.mlc.mlcgames.sandgame.items.itemmanager;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class Timer extends BukkitRunnable {

    @Override
    public void run() {
        if (!Sandgame.isstart) {
            this.cancel();
            return;
        }

        // 先检查是否有一方全员离队（计入断线重连宽限中的玩家，避免网络波动 1s 内误判负）
        int online1 = Teammanager.getteamplayer(Teammanager.sandgame_team_1).size();
        int online2 = Teammanager.getteamplayer(Teammanager.sandgame_team_2).size();
        int effective1 = Sandgame.effectiveTeamCount(1);
        int effective2 = Sandgame.effectiveTeamCount(2);
        int winnerByQuit = SandgameRules.evaluateWinner(Sandgame.team_1_sand_count, Sandgame.team_2_sand_count, effective1, effective2);
        if (winnerByQuit != 0 && (effective1 <= 0 || effective2 <= 0)) {
            end.endgame_with_winner(winnerByQuit);
            this.cancel();
            return;
        }

        Sandgame.countdown--;

        // 经济收益 & ActionBar（跳过正在偷沙或观战复活中的玩家以免覆盖其进度条）
        for (Player player : Sandgame.getSandgamePlayer()) {
            int balance = Sandgame.stats.addMoney(player.getUniqueId(), Sandgame.config.incomePerSecond);
            if (player.getGameMode() == GameMode.ADVENTURE && !isCurrentlyStealing(player)) {
                int teamId = Sandgame.getTeamId(player);
                String protect = Sandgame.isSpawnProtected(player.getUniqueId()) ? " <dark_gray>| <aqua>🛡无敌保护" : "";
                player.sendActionBar(miniMessage.deserialize(
                        "<green>金币: <yellow><b>" + balance
                                + " <dark_gray>| " + Sandgame.teamDisplayName(teamId) + " <gray>沙:<white><b>" + Sandgame.getTeamSandCount(teamId)
                                + protect
                ));
            }
        }

        // 推进设备产出与防御塔攻击
        DeviceManager.tick();

        // 实时检查两个道具生成点是否仍有未拾取道具，更新全息状态
        Sandgame.itemSpawn1Waiting = itemmanager.hasUnpickedItemAt(Sandgame.item_spawn_loc_1, Sandgame.config.itemSpawnCheckRadius);
        Sandgame.itemSpawn2Waiting = itemmanager.hasUnpickedItemAt(Sandgame.item_spawn_loc_2, Sandgame.config.itemSpawnCheckRadius);

        // 刷新场地粒子环与全息数字
        renderArenaVisuals();
        updateHolograms();

        // 刷新低沙危机提示
        checkLowSandAlerts();

        // 波次刷新倒计时提醒
        if (Sandgame.countdown > 0 && Sandgame.countdown <= 5) {
            for (Player p : Sandgame.getSandgamePlayer()) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.0f + (5 - Sandgame.countdown) * 0.1f);
            }
        }

        // 刷新中央补给并扣除自然消耗
        if (Sandgame.countdown <= 0) {
            Sandgame.countdown = Sandgame.config.countdown;
            safeRun(() -> itemmanager.spawnsand(Sandgame.sand_spawn_loc), "sand_spawn_loc");
            safeRun(() -> Sandgame.itemSpawn1Waiting = !itemmanager.spawnitem(Sandgame.item_spawn_loc_1, "道具点 1")
                    || itemmanager.hasUnpickedItemAt(Sandgame.item_spawn_loc_1, Sandgame.config.itemSpawnCheckRadius), "item_spawn_loc_1");
            safeRun(() -> Sandgame.itemSpawn2Waiting = !itemmanager.spawnitem(Sandgame.item_spawn_loc_2, "道具点 2")
                    || itemmanager.hasUnpickedItemAt(Sandgame.item_spawn_loc_2, Sandgame.config.itemSpawnCheckRadius), "item_spawn_loc_2");
            safeRun(() -> itemmanager.spawnmoney(Sandgame.money_spawn_loc_1), "money_spawn_loc_1");
            safeRun(() -> itemmanager.spawnmoney(Sandgame.money_spawn_loc_2), "money_spawn_loc_2");
            safeRun(() -> itemmanager.spawnmoney(Sandgame.money_spawn_loc_3), "money_spawn_loc_3");
            safeRun(() -> itemmanager.spawnmoney(Sandgame.money_spawn_loc_4), "money_spawn_loc_4");

            Sandgame.addTeamSand(1, -1);
            Sandgame.addTeamSand(2, -1);
            updateHolograms();

            int winner = SandgameRules.evaluateWinner(
                    Sandgame.team_1_sand_count,
                    Sandgame.team_2_sand_count,
                    effective1,
                    effective2
            );
            if (winner != 0) {
                end.endgame_with_winner(winner);
                this.cancel();
                return;
            }
        }

        Bossbarmanager.updateBossBar();
        Sidebarmanager.updatesidebar();
    }

    private boolean isCurrentlyStealing(Player player) {
        return player.getUniqueId().equals(Sandgame.stealTracker1.getActiveThief())
                || player.getUniqueId().equals(Sandgame.stealTracker2.getActiveThief());
    }

    private void checkLowSandAlerts() {
        int threshold = Sandgame.config.lowSandThreshold;
        if (Sandgame.team_1_sand_count <= threshold && !Sandgame.lowSandAlertedTeam1) {
            Sandgame.lowSandAlertedTeam1 = true;
            Sandgame.broadcast(Sandgame.config.prefixed("low_sand_alert",
                    SandgameConfig.unparsed("count", Sandgame.team_1_sand_count),
                    net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.parsed("team", "<red><b>红队</b>")));
            playAlertSound();
        } else if (Sandgame.team_1_sand_count > threshold) {
            Sandgame.lowSandAlertedTeam1 = false;
        }

        if (Sandgame.team_2_sand_count <= threshold && !Sandgame.lowSandAlertedTeam2) {
            Sandgame.lowSandAlertedTeam2 = true;
            Sandgame.broadcast(Sandgame.config.prefixed("low_sand_alert",
                    SandgameConfig.unparsed("count", Sandgame.team_2_sand_count),
                    net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.parsed("team", "<blue><b>蓝队</b>")));
            playAlertSound();
        } else if (Sandgame.team_2_sand_count > threshold) {
            Sandgame.lowSandAlertedTeam2 = false;
        }
    }

    private void playAlertSound() {
        for (Player p : Sandgame.getSandgamePlayer()) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 0.7f);
        }
    }

    private void safeRun(Runnable action, String label) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            instance.getLogger().warning("[SandGame] 生成点 " + label + " 刷新失败: " + ex.getMessage());
        }
    }

    private void renderArenaVisuals() {
        // 家附近沙库已去掉范围粒子圈，仅保留文字全息说明；保留中央金沙刷新点光环
        drawRing(Sandgame.sand_spawn_loc, 1.3, Color.fromRGB(235, 195, 90), 12);
    }

    private void drawRing(Location center, double radius, Color color, int points) {
        if (center == null || center.getWorld() == null) return;
        World world = center.getWorld();
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.0f);
        for (int i = 0; i < points; i++) {
            double angle = (2.0 * Math.PI * i) / points;
            double x = center.getX() + Math.cos(angle) * radius;
            double z = center.getZ() + Math.sin(angle) * radius;
            world.spawnParticle(Particle.DUST, x, center.getY() + 0.15, z, 1, 0, 0, 0, 0, dust);
        }
    }

    public static void updateHolograms() {
        if (Sandgame.team1SandHologram != null && Sandgame.team1SandHologram.isValid()) {
            Sandgame.team1SandHologram.text(miniMessage.deserialize(
                    "<red><b>红队沙库</b>\n<white>剩余金沙: <yellow><b>" + Sandgame.team_1_sand_count
                            + "</b>\n<gray>己方踩入交沙 | 敌方停留偷沙"
            ));
        }
        if (Sandgame.team2SandHologram != null && Sandgame.team2SandHologram.isValid()) {
            Sandgame.team2SandHologram.text(miniMessage.deserialize(
                    "<blue><b>蓝队沙库</b>\n<white>剩余金沙: <yellow><b>" + Sandgame.team_2_sand_count
                            + "</b>\n<gray>己方踩入交沙 | 敌方停留偷沙"
            ));
        }
        if (Sandgame.centerSpawnHologram != null && Sandgame.centerSpawnHologram.isValid()) {
            Sandgame.centerSpawnHologram.text(miniMessage.deserialize(
                    "<b><#e6c35c>中央金沙刷新点</b>\n<gray>下波刷新: <yellow><b>" + Sandgame.countdown + "s"
            ));
        }
        updateItemHologram(Sandgame.itemSpawnHologram1, "道具生成点 1", Sandgame.itemSpawn1Waiting);
        updateItemHologram(Sandgame.itemSpawnHologram2, "道具生成点 2", Sandgame.itemSpawn2Waiting);
        updateMoneyHologram(Sandgame.moneySpawnHologram1);
        updateMoneyHologram(Sandgame.moneySpawnHologram2);
        updateMoneyHologram(Sandgame.moneySpawnHologram3);
        updateMoneyHologram(Sandgame.moneySpawnHologram4);
    }

    private static void updateItemHologram(org.bukkit.entity.TextDisplay hologram, String title, boolean waitingPickup) {
        if (hologram == null || !hologram.isValid()) return;
        String status = waitingPickup
                ? "<gold>已有道具待拾取 <dark_gray>(跳过本轮)"
                : "<gray>下波刷新: <aqua><b>" + Sandgame.countdown + "s";
        hologram.text(miniMessage.deserialize("<aqua><b>" + title + "</b>\n" + status));
    }

    private static void updateMoneyHologram(org.bukkit.entity.TextDisplay hologram) {
        if (hologram == null || !hologram.isValid()) return;
        hologram.text(miniMessage.deserialize(
                "<green><b>绿宝石币刷新点</b>\n<gray>下波刷新: <yellow><b>" + Sandgame.countdown + "s"
        ));
    }
}
