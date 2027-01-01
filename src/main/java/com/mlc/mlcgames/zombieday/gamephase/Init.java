package com.mlc.mlcgames.zombieday.gamephase;

import com.mlc.mlcgames.zombieday.Item;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.inv.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.zombiedayConfiguration;
import static com.mlc.mlcgames.zombieday.Zombiedaygame.*;

public class Init {
    public static void init() throws IOException {
        //初始化物品
        Item.init();
        Zombiedaygame.turn = 0;
        Zombiedaygame.isstart = false;
        Zombiedaygame.maxTurns = Math.max(1, zombiedayConfiguration.getInt("game.max_turns", 30));
        Zombiedaygame.zombieDamageMultiplier = Math.max(0.1, zombiedayConfiguration.getDouble("zombie.damage_multiplier", 1.0));
        Zombiedaygame.zombieHealthMultiplier = Math.max(0.1, zombiedayConfiguration.getDouble("zombie.health_multiplier", 1.0));
        Zombiedaygame.areaBaseCost = Math.max(1, zombiedayConfiguration.getInt("area.base_cost", 32));
        Zombiedaygame.areaStepCost = Math.max(0, zombiedayConfiguration.getInt("area.step_cost", 32));
        Zombiedaygame.campfireDurationSeconds = Math.max(5, zombiedayConfiguration.getInt("tactical.campfire_duration_seconds", 40));
        Zombiedaygame.turretDurationSeconds = Math.max(5, zombiedayConfiguration.getInt("tactical.turret_duration_seconds", 45));
        Zombiedaygame.turretRange = Math.max(4.0, zombiedayConfiguration.getDouble("tactical.turret_range", 14.0));
        Zombiedaygame.turretDamage = Math.max(1.0, zombiedayConfiguration.getDouble("tactical.turret_damage", 8.0));
        Zombiedaygame.priceCampfire = Math.max(1, Math.min(64, zombiedayConfiguration.getInt("tactical.price.campfire", 24)));
        Zombiedaygame.priceCobweb = Math.max(1, Math.min(64, zombiedayConfiguration.getInt("tactical.price.cobweb", 16)));
        Zombiedaygame.priceLandmine = Math.max(1, Math.min(64, zombiedayConfiguration.getInt("tactical.price.landmine", 28)));
        Zombiedaygame.priceMolotov = Math.max(1, Math.min(64, zombiedayConfiguration.getInt("tactical.price.molotov", 20)));
        Zombiedaygame.priceStoneWall = Math.max(1, Math.min(64, zombiedayConfiguration.getInt("tactical.price.stone_wall", 16)));
        Zombiedaygame.priceTurret = Math.max(1, Math.min(128, zombiedayConfiguration.getInt("tactical.price.turret", 96)));

        String diffName = zombiedayConfiguration.getString("game.difficulty", Zombiedaygame.difficulty.name());
        try {
            Zombiedaygame.difficulty = com.mlc.mlcgames.zombieday.Difficulty.valueOf(diffName.toUpperCase());
        } catch (Exception ignored) {
        }

        World defaultWorld = resolveDefaultWorld();
        Zombiedaygame.lobbyloc = zombiedayConfiguration.getLocation("location.lobby");
        if (Zombiedaygame.lobbyloc == null) {
            Zombiedaygame.lobbyloc = new Location(defaultWorld, 0, 1, 0);
            zombiedayConfiguration.set("location.lobby", Zombiedaygame.lobbyloc);
        }
        Zombiedaygame.respawnloc = zombiedayConfiguration.getLocation("location.respawnloc");
        if(Zombiedaygame.respawnloc == null){
            Zombiedaygame.respawnloc = new Location(defaultWorld,0,0,0 );
            zombiedayConfiguration.set("location.respawnloc", Zombiedaygame.respawnloc);
        }
        Zombiedaygame.gameworld = Zombiedaygame.getGameWorld();
        //初始化药水商店
        PotionInv.init();
        BulletInv.init();
        FoodInv.init();
        ArmorInv.init();
        EffectInv.init();
        TacticalInv.init();

        prepareloc = zombiedayConfiguration.getLocation("location.prepareloc");
        if(prepareloc == null){
            prepareloc = new Location(defaultWorld,0,1,0 );
            zombiedayConfiguration.set("location.prepareloc", prepareloc);
        }

        //僵尸点位
        zombieskylocs = new ArrayList<>();
        int n = 1;
        Location location = zombiedayConfiguration.getLocation("location.zombieloc_"+n);
        while(location != null){
            zombieskylocs.add(location);
            n++;
            location = zombiedayConfiguration.getLocation("location.zombieloc_"+n);
        }

        zombieloc1 = zombiedayConfiguration.getLocation("location.zombieloc1");
        if(zombieloc1 == null){
            zombieloc1 = new Location(defaultWorld,0,0,0 );
            zombiedayConfiguration.set("location.zombieloc1", zombieloc1);
        }
        zombieloc2 = zombiedayConfiguration.getLocation("location.zombieloc2");
        if(zombieloc2 == null){
            zombieloc2 = new Location(defaultWorld,0,0,0 );
            zombiedayConfiguration.set("location.zombieloc2", zombieloc2);
        }

        arealoc1 = zombiedayConfiguration.getLocation("location.arealoc1");
        if(arealoc1 == null){
            arealoc1 = new Location(defaultWorld,0,0,0 );
            zombiedayConfiguration.set("location.arealoc1", arealoc1);
        }
        arealoc2 = zombiedayConfiguration.getLocation("location.arealoc2");
        if(arealoc2 == null){
            arealoc2 = new Location(defaultWorld,0,0,0 );
            zombiedayConfiguration.set("location.arealoc2", arealoc2);
        }
        arealoc3 = zombiedayConfiguration.getLocation("location.arealoc3");
        if(arealoc3 == null){
            arealoc3 = new Location(defaultWorld,0,0,0 );
            zombiedayConfiguration.set("location.arealoc3", arealoc3);
        }
        arealoc4 = zombiedayConfiguration.getLocation("location.arealoc4");
        if(arealoc4 == null){
            arealoc4 = new Location(defaultWorld,0,0,0 );
            zombiedayConfiguration.set("location.arealoc4", arealoc4);
        }

//        while(location != null){
//            Zombiedaygame.fixlocs.add(location);
//            n++;
//            location = zombiedayConfiguration.getLocation("location.fixloc_"+n);
//        }

        zombiedayConfiguration.save(new File(instance.getDataFolder(), "zombieday.yml"));
    }

    private static World resolveDefaultWorld() {
        World w = instance.getServer().getWorld("world");
        if (w != null) return w;
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
    }
}
