package com.mlc.mlcgames.bank.utils.end;

import com.mlc.mlcgames.Gamesidebar;
import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.bank.utils.BankInvisibilityArmorInterceptor;
import com.mlc.mlcgames.bank.utils.BankMimicManager;
import com.mlc.mlcgames.bank.utils.Fillutils;
import com.mlc.mlcgames.bank.utils.Gamemode;
import com.mlc.mlcgames.bank.utils.Setplayerlaydown;
import com.mlc.mlcgames.bank.utils.start.Startgame;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;
import static com.mlc.mlcgames.bank.utils.Bankgame.gameendcountdown;
import static com.mlc.mlcgames.bank.utils.Bankgamebossbar.bankgamebossbar;

public class Endgame {
    public static void endgame() {
        boolean wasStarted = bankgame.isStart;

        bankgame.isStart = false;
        bankgame.islockbreak = false;
        bankgame.islightbreak1 = false;
        bankgame.islightbreak2 = false;
        bankgame.ispowerbreak = false;
        bankgame.gameprepared = false;

        // 恢复所有隐身玩家的盔甲显示与模仿画布伪装
        BankInvisibilityArmorInterceptor.getInstance().clearAll();
        BankMimicManager.getInstance().resetAll();

        // 强制结束所有倒地会话与定时任务
        for (Map.Entry<UUID, Setplayerlaydown> entry : new ArrayList<>(bankgame.laydownSessions.entrySet())) {
            Player p = Bukkit.getPlayer(entry.getKey());
            entry.getValue().forceCancel(p);
        }
        bankgame.downedPlayers.clear();
        bankgame.laydownSessions.clear();
        bankgame.carryingPlayers.clear();
        bankgame.carryStartTimeMs.clear();

        // 取消全部 7 个定时任务，避免任务泄漏
        if (bankgame.breaklockevent != null) {
            bankgame.breaklockevent.cancel();
            bankgame.breaklockevent = null;
        }
        if (bankgame.lightbreakevent != null) {
            bankgame.lightbreakevent.cancel();
            bankgame.lightbreakevent = null;
        }
        if (bankgame.lightfixevent != null) {
            bankgame.lightfixevent.cancel();
            bankgame.lightfixevent = null;
        }
        if (bankgame.effectgiveevent != null) {
            bankgame.effectgiveevent.cancel();
            bankgame.effectgiveevent = null;
        }
        if (bankgame.bringgoldoutevent != null) {
            bankgame.bringgoldoutevent.cancel();
            bankgame.bringgoldoutevent = null;
        }
        if (bankgame.downedAggroClearEvent != null) {
            bankgame.downedAggroClearEvent.cancel();
            bankgame.downedAggroClearEvent = null;
        }
        if (gameendcountdown != null) {
            gameendcountdown.cancel();
            gameendcountdown = null;
        }

        // 清理本局实体与木桶，恢复照明
        Startgame.cleanupArenaEntities();
        Startgame.clearTrackedBarrels();
        Fillutils.replaceblock(Material.LIGHT);

        bankgame.pow1locentity = null;
        bankgame.pow2locentity = null;
        bankgame.outlocentity1 = null;
        bankgame.outlocentity2 = null;
        bankgame.goldlocentity = null;
        bankgame.leaveLocation = null;
        bankgame.resetRoundTimers();

        if (wasStarted && bankgame.remainTime <= 0) {
            instance.getServer().broadcast(miniMessage.deserialize("\n\n<b><red>时间结束 ⌚"));
        }

        bankgame.playerJobs.clear();
        for (Player player : new ArrayList<>(bankgame.players)) {
            if (player == null || !player.isOnline()) {
                continue;
            }
            if (bankgame.bankgameLocation != null && bankgame.bankgameLocation.getWorld() != null) {
                player.teleport(bankgame.bankgameLocation, PlayerTeleportEvent.TeleportCause.PLUGIN);
                player.setRespawnLocation(bankgame.bankgameLocation, true);
            }
            Gamesidebar.showsidebar(player);
            player.setGameMode(GameMode.ADVENTURE);
            player.setPose(org.bukkit.entity.Pose.STANDING, false);
            player.getInventory().clear();
            player.updateInventory();
            player.clearActivePotionEffects();
            bankgamebossbar.removeViewer(player);
        }

        Teammanager.cleanTeam(Teammanager.bankgame_spectateteam);
        Teammanager.cleanTeam(Teammanager.bankgame_policeteam);
        Teammanager.cleanTeam(Teammanager.bankgame_thiefteam);

        // 保证时间正常结束时小偷没赢警察一定赢
        if (wasStarted && bankgame.gamemode == Gamemode.thiefvspolice && bankgame.remainTime <= 0 && bankgame.thiefscore < bankgame.requirescore) {
            bankgame.policescore += bankgame.goldScore;
        }

        if (wasStarted) {
            String color = "white";
            if (bankgame.policescore > bankgame.thiefscore) {
                bankgame.winnerteam = bankgame.gamemode == Gamemode.thiefvspolice ? "警察队(蓝队)" : "蓝队";
                color = "#33beff";
            } else if (bankgame.policescore < bankgame.thiefscore) {
                bankgame.winnerteam = bankgame.gamemode == Gamemode.thiefvspolice ? "小偷队(红队)" : "红队";
                color = "#ff000d";
            } else {
                bankgame.winnerteam = " -平- ";
            }
            instance.getServer().broadcast(miniMessage.deserialize("<bold><" + color + ">获胜队伍是：" + bankgame.winnerteam));
        }

        bankgame.policescore = 0;
        bankgame.thiefscore = 0;
        bankgame.players.clear();
    }
}
