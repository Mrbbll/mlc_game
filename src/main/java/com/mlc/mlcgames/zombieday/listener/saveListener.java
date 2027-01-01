package com.mlc.mlcgames.zombieday.listener;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.scheduler.BukkitRunnable;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class saveListener {

    public saveListener(Player player, Zombie zombie){
        BossBar bar = BossBar.bossBar(
                miniMessage.deserialize("<b><#ff3344>你已倒地！等待队友手持金苹果救援</b>"),
                1.0f,
                BossBar.Color.RED,
                BossBar.Overlay.PROGRESS
        );
        if (player != null && player.isOnline()) {
            player.showBossBar(bar);
        }

        // 让倒地玩家锁定旁观尸变僵尸并显示倒地计时与救援提示，同时提醒存活队友距离
        new BukkitRunnable(){
            int ticks = 0;

            @Override
            public void run() {
                if(player==null || !player.isOnline() || !zombie.isValid() || !Zombiedaygame.isstart){
                    if (player != null && player.isOnline()) {
                        player.hideBossBar(bar);
                    }
                    this.cancel();
                    return;
                }
                player.setGameMode(GameMode.SPECTATOR);
                player.setSpectatorTarget(zombie);

                if (ticks % 10 == 0) {
                    int seconds = ticks / 20;
                    bar.name(miniMessage.deserialize(
                            "<b><#ff3344>已倒地 " + seconds + "s</b> <gray>| 请队友手持</gray><gold>金苹果</gold><gray>右键你的尸变僵尸救援</gray>"
                    ));
                    player.sendActionBar(miniMessage.deserialize(
                            "<#ff5555>倒地中 (" + seconds + "s) - 等待队友救援</#ff5555>"
                    ));
                }
                if (ticks % 40 == 0 && Teammanager.zombieday_team != null) {
                    for (Player mate : Teammanager.getteamplayer(Teammanager.zombieday_team)) {
                        if (mate == null || !mate.isOnline() || mate.equals(player) || mate.getGameMode() == GameMode.SPECTATOR) {
                            continue;
                        }
                        if (mate.getWorld() == zombie.getWorld()) {
                            int dist = (int) Math.round(mate.getLocation().distance(zombie.getLocation()));
                            mate.sendActionBar(miniMessage.deserialize(
                                    "<#ffaa33><b>队友 " + player.getName() + " 倒地！</b></#ffaa33> <gray>距离 " + dist + "m（持金苹果救援）</gray>"
                            ));
                        }
                    }
                }
                ticks += 2;
            }
        }.runTaskTimer(instance,0,2);
    }
}
