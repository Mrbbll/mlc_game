package com.mlc.mlcgames.zombieday.gamephase;

import com.mlc.mlcgames.Gamesidebar;
import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.listener.EntityListener;
import com.mlc.mlcgames.zombieday.managers.ZombiedayHud;
import com.mlc.mlcgames.zombieday.managers.ZombiedayStats;
import com.mlc.mlcgames.zombieday.managers.ZombiedayStats.EndReason;
import com.mlc.mlcgames.zombieday.managers.AreaManager;
import com.mlc.mlcgames.zombieday.tactical.TacticalManager;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.meta.FireworkMeta;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;
import static com.mlc.mlcgames.Mlcgames.server;
import static com.mlc.mlcgames.Mlcgames.zombiedayConfiguration;
import static com.mlc.mlcgames.zombieday.Zombiedaygame.*;

public class End {
    public static void end() {
        end(EndReason.FORCE);
    }


    public static void end(EndReason reason) {
        int reachedTurn = Math.max(Zombiedaygame.turn, ZombiedayStats.getPeakTurn());
        int unlockedAreaCount = Zombiedaygame.unlockedAreas;
        int totalKills = ZombiedayStats.getTotalKills();
        String duration = ZombiedayStats.formatDuration();
        UUID mvpId = ZombiedayStats.getMvp();

        Zombiedaygame.isstart = false;
        Zombiedaygame.turn = 0;
        Zombiedaygame.zombiecount = 0;
        Zombiedaygame.countdown = 120;
        Zombiedaygame.unlockedAreas = 0;
        TacticalManager.clearAll();
        ZombiedayHud.hideWaveBar();
        ZombiedayHud.clearHolograms();

        Set<Player> affectedPlayers = new HashSet<>();
        if (Zombiedaygame.players != null) {
            affectedPlayers.addAll(Zombiedaygame.players);
        }
        if (Teammanager.zombieday_team != null) {
            affectedPlayers.addAll(Teammanager.getteamplayer(Teammanager.zombieday_team));
        }

        // 先移除僵尸和游戏实体，避免 saveListener / 旁观绑定干扰传送
        if (Zombiedaygame.zombies != null) {
            for (Zombie zombie : Zombiedaygame.zombies) {
                if (zombie != null && zombie.isValid()) {
                    zombie.remove();
                }
            }
            Zombiedaygame.zombies.clear();
        }

        org.bukkit.World activeWorld = Zombiedaygame.getGameWorld();
        if (activeWorld != null) {
            for (Entity entity : activeWorld.getEntities()) {
                if (entity instanceof Zombie || entity instanceof Wolf
                        || entity instanceof org.bukkit.entity.Item
                        || entity instanceof IronGolem || entity instanceof Arrow
                        || entity instanceof Silverfish || entity instanceof Slime
                        || TacticalManager.isTurretEntity(entity)) {
                    entity.remove();
                }
            }
        }
        EntityListener.clearDownedDrops();

        if (!affectedPlayers.isEmpty()) {
            String header = switch (reason) {
                case VICTORY -> "<b><#55ff88>🎉 僵尸末日 · 通关胜利！</b>";
                case DEFEAT -> "<b><#ff3344>☠ 僵尸末日 · 全员阵亡</b>";
                case FORCE -> "<b><#ffaa33>僵尸末日 · 对局结束</b>";
            };
            server.broadcast(miniMessage.deserialize(header));
            server.broadcast(miniMessage.deserialize(
                    "<gray>坚持波数: <yellow>" + reachedTurn + "/" + Zombiedaygame.maxTurns
                            + "</yellow> | 时长: <white>" + duration
                            + "</white> | 总击杀: <#ff6666>" + totalKills
                            + "</#ff6666> | 解锁区域: <#55ff88>" + unlockedAreaCount + "</#55ff88></gray>"
            ));
            if (mvpId != null) {
                server.broadcast(miniMessage.deserialize(
                        "<gold><b>★ 本局 MVP:</b></gold> <white>" + ZombiedayStats.getName(mvpId)
                                + "</white> <gray>(击杀 <yellow>" + ZombiedayStats.getKills(mvpId) + "</yellow>)</gray>"
                ));
            }
        }

        Location returnLoc = resolveReturnLocation();
        if (reason == EndReason.VICTORY && returnLoc != null && returnLoc.getWorld() != null && instance.isEnabled()) {
            spawnVictoryFirework(returnLoc);
        }

        String titleStr = switch (reason) {
            case VICTORY -> "<b><#55ff88>胜利通关！</b>";
            case DEFEAT -> "<b><#ff3344>防线失守</b>";
            case FORCE -> "<b><#ffaa33>游戏结束</b>";
        };
        String subStr = switch (reason) {
            case VICTORY -> "<yellow>成功守住全部 " + Zombiedaygame.maxTurns + " 波尸潮（总击杀 " + totalKills + "）</yellow>";
            case DEFEAT -> "<gray>坚持到第 " + reachedTurn + " 波 | 总击杀 " + totalKills + "</gray>";
            case FORCE -> "<gray>管理员已结束本局</gray>";
        };
        Sound endSound = switch (reason) {
            case VICTORY -> Sound.UI_TOAST_CHALLENGE_COMPLETE;
            case DEFEAT -> Sound.ENTITY_WITHER_DEATH;
            case FORCE -> Sound.ENTITY_VILLAGER_NO;
        };

        for (Player player : affectedPlayers) {
            if (player == null || !player.isOnline()) {
                continue;
            }
            if (returnLoc != null) {
                player.setRespawnLocation(returnLoc, true);
            }
            if (player.isDead() && instance.isEnabled()) {
                // 在 PlayerDeathEvent 中触发全灭时，延迟 1 tick 自动重生并执行完整回传
                Bukkit.getScheduler().runTaskLater(instance, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    if (player.isDead()) {
                        player.spigot().respawn();
                    }
                    restoreAndTeleport(player, returnLoc);
                    showEndFeedback(player, titleStr, subStr, endSound);
                }, 1L);
            } else {
                restoreAndTeleport(player, returnLoc);
                showEndFeedback(player, titleStr, subStr, endSound);
            }
        }

        // 保留 zombieday_team 以便大厅按开始按钮/命令方块直接再开一局（与旧版和沙子游戏一致）
        if (Zombiedaygame.players != null) {
            Zombiedaygame.players.clear();
        }
        if (Zombiedaygame.obstacles != null) {
            for (Block block : Zombiedaygame.obstacles) {
                block.setType(Material.AIR);
            }
            Zombiedaygame.obstacles.clear();
        }
        if (arealoc1 != null && arealoc1.getWorld() != null) {
            AreaManager.initarea(arealoc1);
        }
        if (arealoc2 != null && arealoc2.getWorld() != null) {
            AreaManager.initarea(arealoc2);
        }
        if (arealoc3 != null && arealoc3.getWorld() != null) {
            AreaManager.initarea(arealoc3);
        }
        if (arealoc4 != null && arealoc4.getWorld() != null) {
            AreaManager.initarea(arealoc4);
        }
        if (Zombiedaygame.obstaclebreaktime != null) {
            Zombiedaygame.obstaclebreaktime.clear();
        }
    }

    private static void restoreAndTeleport(Player player, Location returnLoc) {
        if (player.getGameMode() == GameMode.SPECTATOR && player.getSpectatorTarget() != null) {
            player.setSpectatorTarget(null);
        }
        player.closeInventory();
        player.clearActivePotionEffects();
        player.getInventory().clear();
        player.setExp(0);
        player.setLevel(0);
        player.setFireTicks(0);
        player.setFallDistance(0);
        resetAttribute(player, Attribute.MAX_HEALTH, 20);
        resetAttribute(player, Attribute.MOVEMENT_SPEED, 0.1);
        resetAttribute(player, Attribute.BLOCK_BREAK_SPEED, 1);
        resetAttribute(player, Attribute.ARMOR, 0);
        resetAttribute(player, Attribute.ATTACK_KNOCKBACK, 0);
        player.setHealth(20);
        player.setFoodLevel(20);
        player.setGameMode(GameMode.ADVENTURE);
        if (returnLoc != null && returnLoc.getWorld() != null) {
            player.setRespawnLocation(returnLoc, true);
            boolean ok = player.teleport(returnLoc, PlayerTeleportEvent.TeleportCause.PLUGIN);
            if (!ok) {
                instance.getLogger().warning("僵尸末日结束回传失败: " + player.getName() + " -> " + returnLoc);
            }
        } else {
            instance.getLogger().warning("僵尸末日结束未找到有效回传坐标，玩家: " + player.getName());
        }
        Gamesidebar.showsidebar(player);
    }

    private static void resetAttribute(Player player, Attribute attribute, double value) {
        AttributeInstance attr = player.getAttribute(attribute);
        if (attr != null) {
            attr.setBaseValue(value);
        }
    }

    private static void showEndFeedback(Player player, String titleStr, String subStr, Sound sound) {
        player.showTitle(Title.title(
                miniMessage.deserialize(titleStr),
                miniMessage.deserialize(subStr),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2600), Duration.ofMillis(600))
        ));
        player.playSound(player.getLocation(), sound, 0.9f, 1.0f);
    }

    private static void spawnVictoryFirework(Location loc) {
        loc.getWorld().spawn(loc.clone().add(0, 1.5, 0), Firework.class, fw -> {
            FireworkMeta meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder()
                    .with(FireworkEffect.Type.BALL_LARGE)
                    .withColor(Color.LIME, Color.YELLOW, Color.AQUA)
                    .withFlicker()
                    .build());
            meta.setPower(1);
            fw.setFireworkMeta(meta);
        });
    }

    private static Location resolveReturnLocation() {
        if (Zombiedaygame.prepareloc != null && Zombiedaygame.prepareloc.getWorld() != null) {
            return Zombiedaygame.prepareloc;
        }
        if (Zombiedaygame.lobbyloc != null && Zombiedaygame.lobbyloc.getWorld() != null) {
            return Zombiedaygame.lobbyloc;
        }
        if (zombiedayConfiguration != null) {
            Location lobby = zombiedayConfiguration.getLocation("location.lobby");
            if (lobby != null && lobby.getWorld() != null) {
                return lobby;
            }
        }
        if (bankgame != null && bankgame.lobbyLocation != null && bankgame.lobbyLocation.getWorld() != null) {
            return bankgame.lobbyLocation;
        }
        if (gameworld != null) {
            return gameworld.getSpawnLocation();
        }
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0).getSpawnLocation();
    }
}
