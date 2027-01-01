package com.mlc.mlcgames.bank.listener.clickprocess;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.bank.utils.Jobs;
import com.mlc.mlcgames.bank.utils.start.Startgame;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scoreboard.Team;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class Jobselect {

    public static void selectplicejob(ItemStack itemStack, Player player) {
        selectJob(itemStack, player, Teammanager.bankgame_policeteam, Teammanager.bankgame_thiefteam);
    }

    public static void selectthiefjob(ItemStack itemStack, Player player) {
        selectJob(itemStack, player, Teammanager.bankgame_thiefteam, Teammanager.bankgame_policeteam);
    }

    private static void selectJob(ItemStack itemStack, Player player, Team ownTeam, Team enemyTeam) {
        Jobs selected = resolveJob(itemStack.getType());
        if (selected == null) {
            return;
        }
        bankgame.playerJobs.put(player, selected);
        player.sendMessage(">>> 你选择了 " + selected.getEmoji() + " " + selected.name());

        String ownLine = getteamjob(ownTeam);
        String enemyLine = getteamjob(enemyTeam);
        for (Player member : Teammanager.getteamplayer(ownTeam)) {
            if (!ownLine.isEmpty()) {
                member.sendMessage(miniMessage.deserialize("<gray>己方阵容: <reset>" + ownLine));
            }
            if (bankgame.broadcastEnemyJobs && !enemyLine.isEmpty()) {
                member.sendMessage(miniMessage.deserialize("<gray>敌方阵容: <reset>" + enemyLine));
            }
        }
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1.0f, 0.8f);
        player.closeInventory();
        checkgamestart();
    }

    private static Jobs resolveJob(Material material) {
        return switch (material) {
            case STONE_SWORD -> Jobs.sword;
            case CROSSBOW -> Jobs.crossbow;
            case WOODEN_AXE -> Jobs.woodenaxe;
            case WOLF_SPAWN_EGG -> Jobs.wolfspawnegg;
            case BOW -> Jobs.bow;
            default -> null;
        };
    }

    private static void checkgamestart() {
        if (bankgame.isStart || !bankgame.gameprepared) {
            return;
        }
        int activePlayers = 0;
        for (Player player : bankgame.players) {
            if (player == null || !player.isOnline()) {
                continue;
            }
            if (Teammanager.bankgame_spectateteam.hasPlayer(player)) {
                continue;
            }
            Team team = Teammanager.getPlayerTeam(player);
            if (!Teammanager.bankgame_thiefteam.equals(team) && !Teammanager.bankgame_policeteam.equals(team)) {
                continue;
            }
            activePlayers++;
            if (!bankgame.playerJobs.containsKey(player)) {
                return;
            }
        }
        if (activePlayers < 2) {
            return;
        }
        Startgame.startgame();
        instance.getServer().broadcast(miniMessage.deserialize("<b><red><!>检测到所有人均选好职业，游戏开始！"));
        for (Player player : bankgame.players) {
            if (player != null && player.isOnline()) {
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 2f, 0.6f);
            }
        }
    }

    private static String getteamjob(Team team) {
        StringBuilder sb = new StringBuilder();
        for (Player player : Teammanager.getteamplayer(team)) {
            sb.append("[<head:").append(player.getName()).append(">")
                    .append(bankgame.playerJobs.getOrDefault(player, Jobs.None).getEmoji())
                    .append("]");
        }
        return sb.toString();
    }
}
