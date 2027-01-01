package com.mlc.mlcgames.zombieday.managers;

import com.mlc.mlcgames.Gamesidebar;
import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.bank.utils.Gamemode;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import static com.mlc.mlcgames.Gamesidebar.setLine;
import static com.mlc.mlcgames.Gamesidebar.sidebarscoreboard;
import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class scoreboard {
    static Scoreboard scoreboard = sidebarscoreboard;
    static Objective objective = Gamesidebar.objective;


    public static void showsidebar(Player player){
        renderSidebar();
    }

    public static void updatesidebar(Player player){
        renderSidebar();
    }

    public static void renderSidebar(){
        boolean isNight = Zombiedaygame.countdown <= 90;
        String timeTag = isNight ? "<#ff6666>夜晚</#ff6666> " : "<#ffdd55>白天</#ffdd55> ";
        setLine(scoreboard, 1, miniMessage.deserialize("<b><#2ee05a>僵尸末日</b>"));
        setLine(scoreboard, 2, miniMessage.deserialize("<gray>难度: </gray><b>" + Zombiedaygame.difficulty.withcolor() + "</b>"));
        setLine(scoreboard, 3, miniMessage.deserialize("<gray>波数: </gray><#ffaa33><b>" + Zombiedaygame.turn + "</b></#ffaa33><dark_gray>/" + Zombiedaygame.maxTurns + "</dark_gray>"));
        setLine(scoreboard, 4, miniMessage.deserialize("<gray>存活: </gray>" + getplayerheadicon()));
        setLine(scoreboard, 5, miniMessage.deserialize("<gray>僵尸: </gray><#ff5555><b>" + Zombiedaygame.zombiecount + "</b></#ff5555>"));
        setLine(scoreboard, 6, miniMessage.deserialize(timeTag + "<white>" + Math.max(0, Zombiedaygame.countdown) + "s</white>"));
        setLine(scoreboard, 7, miniMessage.deserialize("<gray>开区: </gray><#55ff88>" + Zombiedaygame.getNextAreaCost() + " 币</#55ff88>"));
        setLine(scoreboard, 8, miniMessage.deserialize("<gray>击杀: </gray><yellow>" + ZombiedayStats.getTotalKills() + "</yellow>"));
        setLine(scoreboard, 9, miniMessage.deserialize("<dark_gray>潜行+F 打开垃圾桶</dark_gray>"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
    }

    public static String getplayerheadicon(){
        StringBuilder sb = new StringBuilder();
        for(Player player: Teammanager.getteamplayer(Teammanager.zombieday_team)){
            String name = player.getName();
            switch (player.getGameMode()){
                case ADVENTURE:
                    sb.append("<reset><head:");
                    sb.append(name);
                    sb.append(">");
                    break;
                case SPECTATOR:
                    sb.append("<reset><red><head:");
                    sb.append(name);
                    sb.append(">");
                    break;
            }
        }
        return sb.toString();
    }
}
