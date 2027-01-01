package com.mlc.mlcgames.zombieday.managers;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Difficulty;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.gamephase.End;
import com.mlc.mlcgames.zombieday.managers.ZombiedayStats.EndReason;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;

import static com.mlc.mlcgames.Mlcgames.*;
import static com.mlc.mlcgames.zombieday.Zombiedaygame.countdown;
import static com.mlc.mlcgames.zombieday.Zombiedaygame.turn;

public class TurnManager {

    private static Difficulty difficulty;

    public static void turncycle(){
        difficulty = Zombiedaygame.difficulty;

        BukkitTask cycle = new BukkitRunnable(){

            @Override
            public void run() {
                if(!Zombiedaygame.isstart){
                    this.cancel();
                    return;
                }
                World world = Zombiedaygame.getGameWorld();
                countdown--;
                if(countdown==90){
                    //入夜
                    if (world != null) {
                        world.setTime(15000);
                    }
                    for (Player player : Teammanager.getteamplayer(Teammanager.zombieday_team)) {
                        player.showTitle(Title.title(
                                miniMessage.deserialize("<b><#ff5555>夜幕降临</b>"),
                                miniMessage.deserialize("<gray>小心周围涌来的尸潮</gray>"),
                                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1500), Duration.ofMillis(400))
                        ));
                        player.playSound(player.getLocation(), Sound.AMBIENT_CAVE, 0.9f, 0.8f);
                    }
                }

                if (countdown==0) {
                    //日出
                    if (world != null) {
                        world.setTime(0);
                    }
                    for(Player player: Teammanager.getteamplayer(Teammanager.zombieday_team)){
                        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,20*15,0));
                        player.showTitle(Title.title(
                                miniMessage.deserialize("<b><#ffdd55>黎明破晓</b>"),
                                miniMessage.deserialize("<green>全员获得 15 秒生命恢复</green>"),
                                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1500), Duration.ofMillis(400))
                        ));
                        player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 0.8f, 1.2f);
                    }
                    countdown = 120;
                }
                if(Zombiedaygame.zombiecount==0||(countdown==1&&Zombiedaygame.zombiecount<=5)){
                    if (turn < Zombiedaygame.maxTurns) {
                        turn++;
                        ZombiedayStats.recordTurn(turn);
                        server.broadcast(miniMessage.deserialize("<b><#ff3344>第 " + turn + " / " + Zombiedaygame.maxTurns + " 波 开始！</b>"));
                        for (Player player : Teammanager.getteamplayer(Teammanager.zombieday_team)) {
                            player.showTitle(Title.title(
                                    miniMessage.deserialize("<b><#ff4455>第 " + turn + " 波</b>"),
                                    miniMessage.deserialize("<gray>坚守防线，消灭所有僵尸</gray>"),
                                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1400), Duration.ofMillis(400))
                            ));
                            player.playSound(player.getLocation(), Sound.ENTITY_ZOMBIE_AMBIENT, 0.8f, 0.7f);
                        }
                        SpawnManager.Spawnzombie(turn);
                    }
                }
                scoreboard.renderSidebar();
                ZombiedayHud.updateWaveBar();
                if(Zombiedaygame.zombiecount<=0&&turn>=Zombiedaygame.maxTurns){
                    End.end(EndReason.VICTORY);
                    this.cancel();
                    return;
                }
            }
        }.runTaskTimer(instance,0,20);
    }
}
