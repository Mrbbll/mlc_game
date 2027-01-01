package com.mlc.mlcgames.zombieday;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;

import java.util.*;

import static com.mlc.mlcgames.Mlcgames.instance;

public class Zombiedaygame {
    public static boolean isstart;
    public static int countdown=120;
    public static Set<Player> players;
    public static World gameworld = instance.getServer().getWorld("world");

    /** 动态获取僵尸末日所属世界，兼容未来迁往独立副本世界。 */
    public static World getGameWorld() {
        if (respawnloc != null && respawnloc.getWorld() != null) return respawnloc.getWorld();
        if (prepareloc != null && prepareloc.getWorld() != null) return prepareloc.getWorld();
        if (lobbyloc != null && lobbyloc.getWorld() != null) return lobbyloc.getWorld();
        if (gameworld != null) return gameworld;
        List<World> worlds = instance.getServer().getWorlds();
        return worlds.isEmpty() ? null : worlds.get(0);
    }
    public static Location gameworldLocation() {
        return gameworld != null ? gameworld.getSpawnLocation() : null;
    }

    public static Location lobbyloc;
    public static Location respawnloc;
    public static Location prepareloc;
    public static Location zombieloc1;
    public static Location zombieloc2;
    public static List<Location> zombieskylocs;
    public static Set<Zombie> zombies = new HashSet<>();
    public static int turn;
    public static List<Block> obstacles = new ArrayList<>();
    public static Map<Location,Float> obstaclebreaktime = new HashMap<>();
    public static int zombiecount;
    public static Difficulty difficulty = Difficulty.NORMAL;
    public static Location arealoc1;
    public static Location arealoc2;
    public static Location arealoc3;
    public static Location arealoc4;
    public static int unlockedAreas = 0;
    public static int areaBaseCost = 32;
    public static int areaStepCost = 32;
    public static int maxTurns = 30;
    public static double zombieDamageMultiplier = 1.0;
    public static double zombieHealthMultiplier = 1.0;
    public static int campfireDurationSeconds = 40;
    public static int turretDurationSeconds = 45;
    public static double turretRange = 14.0;
    public static double turretDamage = 8.0;
    public static int priceCampfire = 24;
    public static int priceCobweb = 16;
    public static int priceLandmine = 28;
    public static int priceMolotov = 20;
    public static int priceStoneWall = 16;
    public static int priceTurret = 96;

    public static int getNextAreaCost() {
        return Math.max(1, areaBaseCost + unlockedAreas * areaStepCost);
    }
}
