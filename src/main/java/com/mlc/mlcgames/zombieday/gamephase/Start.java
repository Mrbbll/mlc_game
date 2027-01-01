package com.mlc.mlcgames.zombieday.gamephase;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Item;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.inv.*;
import com.mlc.mlcgames.zombieday.listener.EntityListener;
import com.mlc.mlcgames.zombieday.listener.Obstacle;
import com.mlc.mlcgames.zombieday.managers.SpawnManager;
import com.mlc.mlcgames.zombieday.managers.TurnManager;
import com.mlc.mlcgames.zombieday.managers.ZombiedayHud;
import com.mlc.mlcgames.zombieday.managers.ZombiedayStats;
import com.mlc.mlcgames.zombieday.managers.AreaManager;
import com.mlc.mlcgames.zombieday.managers.scoreboard;
import com.mlc.mlcgames.zombieday.tactical.TacticalManager;
import com.mlc.mlcgames.zombieday.zombie.ZombieLoot;
import net.kyori.adventure.title.Title;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.time.Duration;
import java.util.*;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;
import static com.mlc.mlcgames.zombieday.Zombiedaygame.*;

public class Start {
    public static void start(){
        if(Zombiedaygame.isstart){
            return;
        }

        Zombiedaygame.players = Teammanager.getteamplayer(Teammanager.zombieday_team);
        if (Zombiedaygame.players == null || Zombiedaygame.players.isEmpty()) {
            instance.getLogger().warning("僵尸末日开局失败：zombieday_team 中没有在线玩家。");
            return;
        }
        if (respawnloc == null || respawnloc.getWorld() == null) {
            if (gameworld != null) {
                respawnloc = gameworld.getSpawnLocation();
                instance.getLogger().warning("僵尸末日 respawnloc 无效，已临时回退到世界出生点: " + respawnloc);
            } else {
                instance.getLogger().warning("僵尸末日开局失败：respawnloc 与 gameworld 均为 null。");
                return;
            }
        }

        for(Player player : Zombiedaygame.players){
            if (player.getGameMode() == GameMode.SPECTATOR && player.getSpectatorTarget() != null) {
                player.setSpectatorTarget(null);
            }
            player.closeInventory();
            player.setInvulnerable(false);
            player.setNoDamageTicks(0);
            player.setGameMode(GameMode.ADVENTURE);
            player.clearActivePotionEffects();
            boolean tpOk = player.teleport(respawnloc, PlayerTeleportEvent.TeleportCause.PLUGIN);
            if (!tpOk) {
                instance.getLogger().warning("僵尸末日开局传送失败: " + player.getName() + " -> " + respawnloc);
            }
            player.setRespawnLocation(respawnloc,true);
            player.showTitle(Title.title(
                    miniMessage.deserialize("<b><#2ee05a>僵尸末日开始</b>"),
                    miniMessage.deserialize("<gray>难度: " + Zombiedaygame.difficulty.withcolor() + " <gray>| 目标: 存活 " + Zombiedaygame.maxTurns + " 波</gray>"),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2000), Duration.ofMillis(500))
            ));
            player.playSound(respawnloc, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.7f, 0.9f);
            player.sendMessage(miniMessage.deserialize("<b><#ff0033>僵尸末日开始..."));
            player.getInventory().clear();
            player.setFireTicks(0);
            player.setFallDistance(0);
            player.setFoodLevel(20);
//            player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE,20*99999,0));
            Item.giveitem(player);
            player.setExp(0);
            player.setLevel(0);
            Objects.requireNonNull(player.getAttribute(Attribute.MAX_HEALTH)).setBaseValue(20);
            Objects.requireNonNull(player.getAttribute(Attribute.MOVEMENT_SPEED)).setBaseValue(0.1);
            Objects.requireNonNull(player.getAttribute(Attribute.BLOCK_BREAK_SPEED)).setBaseValue(1);
            Objects.requireNonNull(player.getAttribute(Attribute.ARMOR)).setBaseValue(0);
            Objects.requireNonNull(player.getAttribute(Attribute.ATTACK_KNOCKBACK)).setBaseValue(0);
            player.setHealth(20);
            scoreboard.showsidebar(player);
        }
        org.bukkit.World activeWorld = Zombiedaygame.getGameWorld();
        if (activeWorld != null) {
            for(Entity entity : activeWorld.getEntities()){
                if(entity instanceof Zombie||entity instanceof Wolf ||
                        entity instanceof org.bukkit.entity.Item ||
                        entity instanceof IronGolem ||entity instanceof Arrow||
                        entity instanceof Silverfish||entity instanceof Slime){
                    entity.remove();
                }
            }
        }
        EntityListener.clearDownedDrops();
        EffectInv.init();
        ZombieLoot.init();
        Zombiedaygame.zombies = new HashSet<>();
        Zombiedaygame.zombiecount=0;
        Zombiedaygame.isstart = true;
        Zombiedaygame.turn = 0;
        Zombiedaygame.obstacles = new ArrayList<>();
        Zombiedaygame.obstaclebreaktime.clear();
        Obstacle.ObstaclefixeventListener();
        Obstacle.ObstaclebreakeventListener(respawnloc);
        TurnManager.turncycle();
        SpawnManager.updatezombiecount();
        if (arealoc1 != null && arealoc1.getWorld() != null) AreaManager.initarea(arealoc1);
        if (arealoc2 != null && arealoc2.getWorld() != null) AreaManager.initarea(arealoc2);
        if (arealoc3 != null && arealoc3.getWorld() != null) AreaManager.initarea(arealoc3);
        if (arealoc4 != null && arealoc4.getWorld() != null) AreaManager.initarea(arealoc4);
        Zombiedaygame.unlockedAreas = 0;
        ZombiedayStats.reset();
        TacticalManager.clearAll();
        TacticalManager.startLoop();
        ZombiedayHud.showWaveBar(Zombiedaygame.players);
        ZombiedayHud.spawnHolograms();

        //初始化药水商店
        PotionInv.init();
        BulletInv.init();
        FoodInv.init();
        ArmorInv.init();
        EffectInv.init();
        TacticalInv.init();

//        for(Location location : Zombiedaygame.fixlocs){
//            new Obstacle(location);
//        }
    }
}
