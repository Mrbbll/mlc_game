package com.mlc.mlcgames.zombieday.managers;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.zombie.Spawner;
import com.mlc.mlcgames.zombieday.zombie.Zombietype;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.server;
import static com.mlc.mlcgames.zombieday.Zombiedaygame.*;

public class SpawnManager {

    public static void updatezombiecount(){
        BukkitTask task = new BukkitRunnable(){

            @Override
            public void run() {
                if(!Zombiedaygame.isstart){
                    this.cancel();
                    return;
                }
                zombies.removeIf(zombie -> !zombie.isValid());
                Zombiedaygame.zombiecount = Zombiedaygame.zombies.size();
                // 残局防卡怪：仅剩 1~3 只僵尸时自动附加发光效果便于追踪
                if (Zombiedaygame.zombiecount > 0 && Zombiedaygame.zombiecount <= 3) {
                    for (Zombie zombie : Zombiedaygame.zombies) {
                        if (zombie != null && zombie.isValid()) {
                            zombie.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, true, false));
                        }
                    }
                }
            }
        }.runTaskTimer(instance,20,10);
    }

    public static void Spawnzombie(int turn){
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int playernum = players.size();
        int num;

        int num1;
        int num2;
        int numair;
        double damage;
        double health;
        double speed;

        switch (difficulty){
            case NORMAL:
                num = random.nextInt(turn*5/2,turn * (3 + playernum));

                damage = (2 + turn * 0.1) * Zombiedaygame.zombieDamageMultiplier;
                health = (7 + turn * 0.2) * Zombiedaygame.zombieHealthMultiplier;
                speed = 0;

                num1 = (int) (num* random.nextDouble(0.2,0.8));
                num2 = num-num1;
//                server.broadcast(Component.text("Spawned "+num1+" zombies in 1 and "+num2+" zombies in 2"));
                Spawner.spawnrandomzombie(num1,zombieloc1,damage,health,speed);
                Spawner.spawnrandomzombie(num2,zombieloc2,damage,health,speed);
                if(turn>=4&&turn%2==0){
                    Spawner.spawnboss(1,zombieloc1,damage*2,health*5,speed*1.3);
                    announceBoss();
                }
                break;
            case HARD:
                num = random.nextInt(turn*10/2,turn*(6 + playernum));

                damage = (2 + turn * 0.2) * Zombiedaygame.zombieDamageMultiplier;
                health = (7 + turn * 0.4) * Zombiedaygame.zombieHealthMultiplier;
                //默认是0.23
                speed = 0 + turn*0.002;

                numair = (int) (num*random.nextDouble(0,0.05));
                num -= numair;
                num1 = (int) (num* random.nextDouble(0.2,0.8));
                num2 = num-num1;
                Spawner.spawnrandomzombieinair(numair,damage,health,speed);
                Spawner.spawnrandomzombie(num1,zombieloc1,damage,health,speed);
                Spawner.spawnrandomzombie(num2,zombieloc2,damage,health,speed);
                if(turn>=4&&turn%2==0){
                    Spawner.spawnboss(1,zombieloc1,damage*2,health*5,speed*1.3);
                    announceBoss();
                }
                break;
            case INSANE:
                num = random.nextInt(turn*15/2,turn*(8 + playernum));

                damage = (2 + turn * 0.3) * Zombiedaygame.zombieDamageMultiplier;
                health = (7 + turn * 0.6) * Zombiedaygame.zombieHealthMultiplier;
                speed = 0 + turn*0.003;

                numair = (int) (num*random.nextDouble(0,0.05));
                num -= numair;
                num1 = (int) (num* random.nextDouble(0.2,0.8));
                num2 = num-num1;
                Spawner.spawnrandomzombieinair(numair,damage,health,speed);
                Spawner.spawnrandomzombie(num1,zombieloc1,damage,health,speed);
                Spawner.spawnrandomzombie(num2,zombieloc2,damage,health,speed);
                if(turn>=4&&turn%2==0){
                    Spawner.spawnboss(1,zombieloc1,damage*2,health*5,speed*1.3);
                    announceBoss();
                }
                break;

            case TORMENT:
                num = random.nextInt(turn*20/2,turn*(11 + playernum));

                damage = (2 + turn * 0.4) * Zombiedaygame.zombieDamageMultiplier;
                health = (7 + turn * 0.6) * Zombiedaygame.zombieHealthMultiplier;
                speed = 0 + turn*0.005;

                numair = (int) (num*random.nextDouble(0,0.05));
                num -= numair;
                num1 = (int) (num* random.nextDouble(0.2,0.8));
                num2 = num-num1;
                Spawner.spawnrandomzombieinair(numair,damage,health,speed);
                Spawner.spawnrandomzombie(num1,zombieloc1,damage,health,speed);
                Spawner.spawnrandomzombie(num2,zombieloc2,damage,health,speed);
                if(turn>=4&&turn%2==0){
                    Spawner.spawnboss(1,zombieloc1,damage*2,health*5,speed*1.3);
                    announceBoss();
                }
                break;
        }

    }

    private static void announceBoss() {
        for (Player player : Teammanager.getteamplayer(Teammanager.zombieday_team)) {
            player.showTitle(Title.title(
                    com.mlc.mlcgames.Mlcgames.miniMessage.deserialize("<b><#8b0000>⚠ 重度感染者出现 ⚠</b>"),
                    Component.empty(),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2200), Duration.ofMillis(500))
            ));
            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.7f, 0.75f);
        }
    }
}
