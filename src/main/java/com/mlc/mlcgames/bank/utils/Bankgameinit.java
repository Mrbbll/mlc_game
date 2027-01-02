package com.mlc.mlcgames.bank.utils;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.ArrayList;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.fileConfiguration;
import static com.mlc.mlcgames.Mlcgames.instance;

public class Bankgameinit {

    public static void init() {
        bankgame.remainTime = 0;
        bankgame.players = new ArrayList<>();
        bankgame.isStart = false;
        bankgame.gameprepared = false;
        bankgame.gamemode = Gamemode.thiefvsthief;
        bankgame.policescore = 0;
        bankgame.thiefscore = 0;
        bankgame.winnerteam = "";
        bankgame.playerJobs.clear();
        bankgame.downedPlayers.clear();
        bankgame.laydownSessions.clear();
        bankgame.carryingPlayers.clear();
        bankgame.carryStartTimeMs.clear();
        bankgame.lootedBarrels.clear();
        bankgame.openedBarrelLocations.clear();

        bankgame.ispowerbreak = false;
        bankgame.islockbreak = false;
        bankgame.islightbreak1 = false;
        bankgame.islightbreak2 = false;

        loadConfigValues();
        saveConfigValues();

        // 获取替换块
        Fillutils.getreplaceblock(bankgame.cornerLocation1, bankgame.cornerLocation2, Material.LIGHT, Material.CAVE_AIR);
    }

    public static void loadConfigValues() {
        bankgame.requirescore = Math.max(100, fileConfiguration.getInt("bankgame.requirescore", 2000));
        bankgame.tvtgametimeConfig = Math.max(30, fileConfiguration.getInt("bankgame.tvtgametime", 400));
        bankgame.tvpgametimeConfig = Math.max(30, fileConfiguration.getInt("bankgame.tvpgametime", 400));
        bankgame.breaklocktimeConfig = Math.max(1, fileConfiguration.getInt("bankgame.breaklocktime", 10));

        int fallbackLightBreak = fileConfiguration.getInt("bankgame.lightbreaktime1", 10);
        bankgame.lightbreaktimeConfig = Math.max(1, fileConfiguration.getInt("bankgame.lightbreaktime", fallbackLightBreak));

        int fallbackLightFix = fileConfiguration.getInt("bankgame.lightfixtime1", 20);
        bankgame.lightfixtimeConfig = Math.max(1, fileConfiguration.getInt("bankgame.lightfixtime", fallbackLightFix));

        bankgame.savetimeConfig = Math.max(1, fileConfiguration.getInt("bankgame.savetime", 10));
        bankgame.diamondScore = Math.max(1, fileConfiguration.getInt("bankgame.diamondScore", 50));
        bankgame.emeraldScore = Math.max(1, fileConfiguration.getInt("bankgame.emeraldScore", 100));
        bankgame.goldScore = Math.max(100, fileConfiguration.getInt("bankgame.goldScore", 9000));
        bankgame.interactRadius = Math.max(0.5, fileConfiguration.getDouble("bankgame.interactRadius", 1.5));
        bankgame.interactHeight = Math.max(0.5, fileConfiguration.getDouble("bankgame.interactHeight", 1.5));
        bankgame.keyGuaranteeBarrels = Math.max(1, fileConfiguration.getInt("bankgame.keyGuaranteeBarrels", 10));
        bankgame.broadcastEnemyJobs = fileConfiguration.getBoolean("bankgame.broadcastEnemyJobs", false);

        bankgame.resetRoundTimers();

        World defaultWorld = instance.getServer().getWorld("world");
        if (defaultWorld == null && !Bukkit.getWorlds().isEmpty()) {
            defaultWorld = Bukkit.getWorlds().get(0);
        }

        bankgame.bankgameLocation = loadLocation("bankgame.bankgameLocation", defaultWorld);
        bankgame.policeteamLocation = loadLocation("bankgame.policeteamLocation", defaultWorld);
        bankgame.thiefteamLocation = loadLocation("bankgame.thiefteamLocation", defaultWorld);
        bankgame.spectatelocation = loadLocation("bankgame.spectatelocation", defaultWorld);
        bankgame.lobbyLocation = loadLocation("lobby", defaultWorld);
        bankgame.powerLocation1 = loadLocation("bankgame.powerLocation1", defaultWorld);
        bankgame.powerLocation2 = loadLocation("bankgame.powerLocation2", defaultWorld);
        bankgame.leaveLocation1 = loadLocation("bankgame.leaveLocation1", defaultWorld);
        bankgame.leaveLocation2 = loadLocation("bankgame.leaveLocation2", defaultWorld);
        bankgame.cornerLocation1 = loadLocation("bankgame.cornerLocation1", defaultWorld);
        bankgame.cornerLocation2 = loadLocation("bankgame.cornerLocation2", defaultWorld);
        bankgame.thiefteamLocation1 = loadLocation("bankgame.thiefteamLocation1", defaultWorld);
        bankgame.thiefteamLocation2 = loadLocation("bankgame.thiefteamLocation2", defaultWorld);
    }

    public static void saveConfigValues() {
        fileConfiguration.set("bankgame.requirescore", bankgame.requirescore);
        fileConfiguration.set("bankgame.tvtgametime", bankgame.tvtgametimeConfig);
        fileConfiguration.set("bankgame.tvpgametime", bankgame.tvpgametimeConfig);
        fileConfiguration.set("bankgame.breaklocktime", bankgame.breaklocktimeConfig);
        fileConfiguration.set("bankgame.lightbreaktime", bankgame.lightbreaktimeConfig);
        fileConfiguration.set("bankgame.lightbreaktime1", bankgame.lightbreaktimeConfig);
        fileConfiguration.set("bankgame.lightbreaktime2", bankgame.lightbreaktimeConfig);
        fileConfiguration.set("bankgame.lightfixtime", bankgame.lightfixtimeConfig);
        fileConfiguration.set("bankgame.lightfixtime1", bankgame.lightfixtimeConfig);
        fileConfiguration.set("bankgame.lightfixtime2", bankgame.lightfixtimeConfig);
        fileConfiguration.set("bankgame.savetime", bankgame.savetimeConfig);
        fileConfiguration.set("bankgame.diamondScore", bankgame.diamondScore);
        fileConfiguration.set("bankgame.emeraldScore", bankgame.emeraldScore);
        fileConfiguration.set("bankgame.goldScore", bankgame.goldScore);
        fileConfiguration.set("bankgame.interactRadius", bankgame.interactRadius);
        fileConfiguration.set("bankgame.interactHeight", bankgame.interactHeight);
        fileConfiguration.set("bankgame.keyGuaranteeBarrels", bankgame.keyGuaranteeBarrels);
        fileConfiguration.set("bankgame.broadcastEnemyJobs", bankgame.broadcastEnemyJobs);

        fileConfiguration.set("bankgame.bankgameLocation", bankgame.bankgameLocation);
        fileConfiguration.set("bankgame.policeteamLocation", bankgame.policeteamLocation);
        fileConfiguration.set("bankgame.thiefteamLocation", bankgame.thiefteamLocation);
        fileConfiguration.set("bankgame.spectatelocation", bankgame.spectatelocation);
        fileConfiguration.set("lobby", bankgame.lobbyLocation);
        fileConfiguration.set("bankgame.powerLocation1", bankgame.powerLocation1);
        fileConfiguration.set("bankgame.powerLocation2", bankgame.powerLocation2);
        fileConfiguration.set("bankgame.leaveLocation1", bankgame.leaveLocation1);
        fileConfiguration.set("bankgame.leaveLocation2", bankgame.leaveLocation2);
        fileConfiguration.set("bankgame.cornerLocation1", bankgame.cornerLocation1);
        fileConfiguration.set("bankgame.cornerLocation2", bankgame.cornerLocation2);
        fileConfiguration.set("bankgame.thiefteamLocation1", bankgame.thiefteamLocation1);
        fileConfiguration.set("bankgame.thiefteamLocation2", bankgame.thiefteamLocation2);

        instance.saveConfig();
    }

    private static Location loadLocation(String path, World defaultWorld) {
        Location loc = fileConfiguration.getLocation(path);
        if (loc == null || loc.getWorld() == null) {
            return new Location(defaultWorld, 0, 1, 0);
        }
        return loc;
    }
}
