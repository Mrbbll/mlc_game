package com.mlc.mlcgames.Listener;

import com.mlc.mlcgames.Gamesidebar;
import com.mlc.mlcgames.bank.Bankgamesidebar;
import com.mlc.mlcgames.bank.utils.Setplayerlaydown;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import static com.mlc.mlcgames.Mlcgames.bankgame;

public class gamelistener implements Listener {
    @EventHandler
    public void onplayerjoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        player.clearActivePotionEffects();
        // 自动清除可能因旧版本崩服/停服残留的禁止跳跃属性与异常物理状态
        Setplayerlaydown.removeNoJump(player);
        if (bankgame.isStart) {
            // 局中进服交给 Bankgamelistener 传送至观战点，避免传送冲突
            Bankgamesidebar.showsidebar(player);
        } else {
            player.setGravity(true);
            player.setCollidable(true);
            player.setPose(Pose.STANDING, false);
            if (bankgame.lobbyLocation != null && bankgame.lobbyLocation.getWorld() != null) {
                player.teleport(bankgame.lobbyLocation);
            }
            Gamesidebar.showsidebar(player);
        }
    }
}
