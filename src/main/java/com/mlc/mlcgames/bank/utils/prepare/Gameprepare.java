package com.mlc.mlcgames.bank.utils.prepare;

import com.mlc.mlcgames.bank.Bankgamesidebar;
import com.mlc.mlcgames.bank.items.Bankgameitemmanager;
import com.mlc.mlcgames.bank.utils.Gamemode;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class Gameprepare {
    public static void prepare(Player player, Gamemode gamemode) {
        Bankgamesidebar.showsidebar(player);

        if (bankgame.bankgameLocation != null && bankgame.bankgameLocation.getWorld() != null) {
            player.teleport(bankgame.bankgameLocation);
        }
        player.setGameMode(GameMode.ADVENTURE);
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(20);
        }
        player.setHealth(20);
        player.clearActivePotionEffects();
        player.setFoodLevel(20);
        player.getInventory().clear();
        player.updateInventory();
        player.give(Bankgameitemmanager.bankgamemenu.clone());
        player.sendMessage(miniMessage.deserialize("\n\n<bold><#fffb00>右键菜单打开选队界面 (" + gamemode.getChineseName() + ")"));
        if (!bankgame.players.contains(player)) {
            bankgame.players.add(player);
        }
    }
}
