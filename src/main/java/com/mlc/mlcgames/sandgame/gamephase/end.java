package com.mlc.mlcgames.sandgame.gamephase;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import com.mlc.mlcgames.sandgame.managers.Bossbarmanager;
import com.mlc.mlcgames.sandgame.managers.DeviceManager;
import com.mlc.mlcgames.sandgame.managers.Sidebarmanager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.meta.FireworkMeta;

import java.time.Duration;
import java.util.UUID;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class end {

    private static Component end_msg = Component.empty();

    public static void endgame_with_winner(int winner) {
        Sandgame.lastWinner = winner;
        end_msg = switch (winner) {
            case 1 -> Sandgame.config.prefixed("end_team_1");
            case 2 -> Sandgame.config.prefixed("end_team_2");
            case 3 -> Sandgame.config.prefixed("end_draw");
            default -> Sandgame.config.prefixed("end_force");
        };
        endgame(true, false);
    }

    public static void endgame() {
        Sandgame.lastWinner = 0;
        end_msg = Sandgame.config.prefixed("end_force");
        endgame(true, false);
    }

    public static void endgame(boolean broadcastSummary, boolean immediate) {
        Sandgame.phase = Sandgame.Phase.ENDING;
        Sandgame.isstart = false;

        // 取消全部调度器任务（修复原先未取消 StealTimer / 复活任务 / 重连宽限任务的泄漏）
        Sandgame.cancelStartCountdown();
        Sandgame.cancelAllRespawnTasks();
        Sandgame.clearAllReconnectSessions();
        if (Sandgame.timer != null) {
            Sandgame.timer.cancel();
            Sandgame.timer = null;
        }
        if (Sandgame.stealtimer != null) {
            Sandgame.stealtimer.cancel();
            Sandgame.stealtimer = null;
        }

        // 重置追踪器与临时状态
        Sandgame.stealTracker1.reset();
        Sandgame.stealTracker2.reset();
        Sandgame.resetPurchaseCounts();
        Sandgame.spawnProtectionUntilMs.clear();
        Sandgame.lastTowerHitByTeam.clear();
        Sandgame.lastTowerTeamId.clear();

        String duration = SandgameRules.formatDuration(Sandgame.elapsedSeconds());
        UUID mvpUuid = Sandgame.stats.getMvp();

        if (broadcastSummary) {
            Sandgame.broadcast(end_msg);
            Sandgame.broadcast(Sandgame.config.prefixed("end_summary",
                    SandgameConfig.unparsed("duration", duration),
                    SandgameConfig.unparsed("team1_sand", Sandgame.team_1_sand_count),
                    SandgameConfig.unparsed("team2_sand", Sandgame.team_2_sand_count)));
            if (mvpUuid != null) {
                Sandgame.broadcast(Sandgame.config.prefixed("end_mvp",
                        SandgameConfig.unparsed("player", Sandgame.stats.getName(mvpUuid)),
                        SandgameConfig.unparsed("kills", Sandgame.stats.getKills(mvpUuid)),
                        SandgameConfig.unparsed("delivered", Sandgame.stats.getSandDelivered(mvpUuid)),
                        SandgameConfig.unparsed("stolen", Sandgame.stats.getSandStolen(mvpUuid))));
            }
            var top3 = Sandgame.stats.getTopByScore(3);
            if (!top3.isEmpty()) {
                Sandgame.broadcast(Sandgame.config.prefixed("end_rank_header"));
                for (int i = 0; i < top3.size(); i++) {
                    UUID u = top3.get(i);
                    Sandgame.broadcast(Sandgame.config.prefixed("end_rank_line",
                            SandgameConfig.unparsed("rank", i + 1),
                            SandgameConfig.unparsed("player", Sandgame.stats.getName(u)),
                            SandgameConfig.unparsed("kills", Sandgame.stats.getKills(u)),
                            SandgameConfig.unparsed("delivered", Sandgame.stats.getSandDelivered(u)),
                            SandgameConfig.unparsed("stolen", Sandgame.stats.getSandStolen(u)),
                            SandgameConfig.unparsed("deaths", Sandgame.stats.getDeaths(u))));
                }
            }
        }

        int winner = Sandgame.lastWinner;
        for (Player player : Sandgame.getSandgamePlayer()) {
            endPlayerGame(player, winner, immediate);
        }

        // 清理场地设备、全息文字、玩家放置的蜘蛛网，以及仅由沙子游戏追踪的掉落物和箭矢
        DeviceManager.cleanup();
        Sandgame.clearArenaHolograms();
        Sandgame.removeTrackedEntities();

        for (Block block : Sandgame.player_placed_blocks) {
            com.mlc.mlcgames.sandgame.items.itemmanager.ensureChunkLoaded(block.getLocation());
            block.setType(Material.AIR);
        }
        Sandgame.player_placed_blocks.clear();

        Bossbarmanager.hideAll();
        Sidebarmanager.restoreLobbySidebar();
        HandlerList.unregisterAll(Sandgame.sandGameListener);

        // 重置为待准备状态，保留当前队伍以便快速再开一局，若无人则为 IDLE
        Sandgame.countdown = Sandgame.config.countdown;
        Sandgame.matchStartTimeMs = 0L;
        Sandgame.phase = Sandgame.hasParticipants() ? Sandgame.Phase.PREPARING : Sandgame.Phase.IDLE;
    }

    private static void endPlayerGame(Player player, int winner, boolean immediate) {
        int playerTeam = Sandgame.getTeamId(player);
        Location ready = (Sandgame.ready_loc != null && Sandgame.ready_loc.getWorld() != null)
                ? Sandgame.ready_loc
                : Sandgame.defaultWorld().getSpawnLocation();

        player.closeInventory();
        player.setRespawnLocation(ready, true);
        player.getInventory().clear();
        player.clearActivePotionEffects();
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(maxHealth != null ? maxHealth.getValue() : 20.0);
        player.setFoodLevel(20);
        player.setSaturation(10.0f);
        player.setFireTicks(0);
        player.setFallDistance(0);
        // 修复原注释“恢复生存模式”但实际设成 ADVENTURE 的 Bug
        player.setGameMode(GameMode.SURVIVAL);
        Bossbarmanager.hideFor(player);

        if (immediate) {
            player.teleport(ready);
        } else {
            player.teleport(ready);
            boolean isWin = (winner == 1 && playerTeam == 1) || (winner == 2 && playerTeam == 2);
            String titleStr = switch (winner) {
                case 1 -> playerTeam == 1 ? "<gold><b>胜利！</b>" : "<red><b>战败</b>";
                case 2 -> playerTeam == 2 ? "<gold><b>胜利！</b>" : "<red><b>战败</b>";
                case 3 -> "<yellow><b>平局</b>";
                default -> "<gray><b>对局结束</b>";
            };
            String subStr = switch (winner) {
                case 1 -> "<red>红队</red> <gray>赢得了本场对局";
                case 2 -> "<blue>蓝队</blue> <gray>赢得了本场对局";
                case 3 -> "<gray>双方势均力敌";
                default -> "<gray>管理员已终止本局";
            };
            player.showTitle(Title.title(
                    miniMessage.deserialize(titleStr),
                    miniMessage.deserialize(subStr),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(600))
            ));
            player.playSound(player.getLocation(),
                    isWin ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_VILLAGER_NO,
                    0.9f, isWin ? 1.1f : 0.9f);
            if (isWin && ready.getWorld() != null) {
                spawnCelebrationFirework(ready, playerTeam == 1 ? Color.RED : Color.BLUE);
            }
        }
    }

    private static void spawnCelebrationFirework(Location loc, Color color) {
        loc.getWorld().spawn(loc.clone().add(0, 1.0, 0), Firework.class, fw -> {
            FireworkMeta meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder()
                    .with(FireworkEffect.Type.BALL_LARGE)
                    .withColor(color, Color.YELLOW)
                    .withFlicker()
                    .build());
            meta.setPower(1);
            fw.setFireworkMeta(meta);
        });
    }
}
