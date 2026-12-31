package com.mlc.mlcgames.zombieday.gamephase;

import com.mlc.mlcgames.Gamesidebar;
import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.managers.areamanager;
import net.kyori.adventure.title.TitlePart;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.HashSet;
import java.util.Set;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;
import static com.mlc.mlcgames.Mlcgames.zombiedayConfiguration;
import static com.mlc.mlcgames.zombieday.Zombiedaygame.*;

public class End {
    public static void end() {
        Zombiedaygame.isstart = false;
        Zombiedaygame.turn = 0;
        Zombiedaygame.zombiecount = 0;
        Zombiedaygame.countdown = 120;
        Zombiedaygame.requirekeynum = 1;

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

        if (gameworld != null) {
            for (Entity entity : gameworld.getEntities()) {
                if (entity instanceof Zombie || entity instanceof Wolf
                        || entity instanceof org.bukkit.entity.Item
                        || entity instanceof IronGolem || entity instanceof Arrow
                        || entity instanceof Silverfish || entity instanceof Slime) {
                    entity.remove();
                }
            }
        }

        Location returnLoc = resolveReturnLocation();
        for (Player player : affectedPlayers) {
            if (player == null || !player.isOnline()) {
                continue;
            }
            player.sendTitlePart(TitlePart.TITLE, miniMessage.deserialize("<b><#ff0033>游戏结束"));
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
                }, 1L);
            } else {
                restoreAndTeleport(player, returnLoc);
            }
        }

        if (Teammanager.zombieday_team != null) {
            Teammanager.cleanTeam(Teammanager.zombieday_team);
        }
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
            areamanager.initarea(arealoc1);
        }
        if (arealoc2 != null && arealoc2.getWorld() != null) {
            areamanager.initarea(arealoc2);
        }
        if (arealoc3 != null && arealoc3.getWorld() != null) {
            areamanager.initarea(arealoc3);
        }
        if (arealoc4 != null && arealoc4.getWorld() != null) {
            areamanager.initarea(arealoc4);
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

    private static Location resolveReturnLocation() {
        if (Zombiedaygame.prepareloc != null && Zombiedaygame.prepareloc.getWorld() != null) {
            return Zombiedaygame.prepareloc;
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
