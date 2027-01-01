package com.mlc.mlcgames.zombieday.listener;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import org.bukkit.Location;
import org.bukkit.Material;

import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.zombieday.Zombiedaygame.obstacles;
import static com.mlc.mlcgames.zombieday.Zombiedaygame.players;

public class Obstacle {

    public static void ObstaclebreakeventListener(Location location){
        if (location == null || location.getWorld() == null) {
            return;
        }
        BukkitTask breaktask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!Zombiedaygame.isstart || location.getWorld() == null) {
                    this.cancel();
                    return;
                }
                for (Entity entity : location.getWorld().getEntitiesByClasses(Zombie.class)) {

                    Location loc = entity.getLocation();
                    Location toploc = loc.clone().add(0,1,0);

                    Vector facing = loc.getDirection().normalize();
                    Block frontBlock = loc.clone().add(facing).getBlock();
                    Block topBlock = toploc.add(facing).getBlock();

                    damageObstacle(frontBlock, loc, entity);
                    damageObstacle(topBlock, loc, entity);
                }
            }
        }.runTaskTimer(instance,0,20);
    }

    private static void damageObstacle(Block block, Location loc, Entity entity) {
        Material type = block.getType();
        float step;
        if (type == Material.OAK_FENCE) {
            step = 0.07f;
        } else if (type == Material.COBBLESTONE_WALL && obstacles.contains(block)) {
            // 加固石墙仅对玩家部署的路障生效，耐久约为橡木栅栏 3 倍
            step = 0.024f;
        } else {
            return;
        }
        Sound sound = type == Material.OAK_FENCE ? Sound.BLOCK_CHERRY_WOOD_BREAK : Sound.BLOCK_STONE_BREAK;
        loc.getWorld().playSound(entity, sound, 3, 1.5f);
        loc.getWorld().spawnParticle(Particle.BLOCK_CRUMBLE, block.getLocation(),
                20, 0.5, 0.5, 0.5,
                type.createBlockData());
        float breaktime = Zombiedaygame.obstaclebreaktime.getOrDefault(block.getLocation(), 0f) + step;
        if (breaktime >= 1f) {
            obstacles.remove(block);
            block.setType(Material.AIR);
            Zombiedaygame.obstaclebreaktime.remove(block.getLocation());
        } else {
            for (Player player : players) {
                player.sendBlockDamage(block.getLocation(), breaktime);
            }
            Zombiedaygame.obstaclebreaktime.put(block.getLocation(), breaktime);
        }
    }

    public static void ObstaclefixeventListener() {
        for(Player player: Teammanager.getteamplayer(Teammanager.zombieday_team)){

            BukkitTask fixtask = new BukkitRunnable(){
                int countdown = 0;
                @Override
                public void run() {
                    if(!Zombiedaygame.isstart || !player.isOnline()){
                        this.cancel();
                        return;
                    }
                    if(!player.isSneaking()){
                        countdown=0;
                        return;
                    }
                    ItemStack itemStack = player.getInventory().getItemInMainHand();
                    Material handType = itemStack.getType();
                    if (handType != Material.OAK_FENCE && handType != Material.COBBLESTONE_WALL) {
                        countdown=0;
                        return;
                    }
                    Vector dir = player.getEyeLocation().getDirection().setY(0);
                    if (dir.lengthSquared() < 1e-6) {
                        countdown=0;
                        return;
                    }
                    Location location = player.getLocation().add(dir.normalize());
                    Block footblock = location.getBlock();
                    if(footblock.getType()!=Material.AIR){
                        countdown=0;
                        return;
                    }

                    Block block = location.clone().add(0,-1,0).getBlock();
                    if(block.isSolid()&&!obstacles.contains(block)
                            &&block.getType()!=Material.OAK_FENCE
                            &&block.getType()!=Material.COBBLESTONE_WALL
                            &&block.getType()!=Material.AIR){
                        countdown++;
                        if(countdown>=16){
                            Block block1 = location.getBlock();
                            block1.setType(handType);
                            obstacles.add(block1);
                            Zombiedaygame.obstaclebreaktime.put(block1.getLocation(),0f);
                            itemStack.setAmount(itemStack.getAmount()-1);
                            Sound placeSound = handType == Material.OAK_FENCE ? Sound.BLOCK_WOOD_PLACE : Sound.BLOCK_STONE_PLACE;
                            player.playSound(location, placeSound, 1, 1);
                            countdown=0;
                        }
                    }
                }
            }.runTaskTimer(instance,0,1);
        }
    }

}
