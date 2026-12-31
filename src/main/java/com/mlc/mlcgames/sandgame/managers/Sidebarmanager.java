package com.mlc.mlcgames.sandgame.managers;

import com.mlc.mlcgames.Gamesidebar;
import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.Set;

import static com.mlc.mlcgames.Gamesidebar.setLine;
import static com.mlc.mlcgames.Gamesidebar.sidebarscoreboard;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

/**
 * 沙子游戏侧边栏：
 * - 保持玩家留在 mainScoreboard，确保 Teammanager 的队色、禁友伤和隐身队友可见性完全正常
 * - 仅在每秒或关键状态变化时刷新（禁止在高频 tick 里 20Hz 刷屏解析）
 */
public class Sidebarmanager {

    private static Scoreboard scoreboard() {
        return sidebarscoreboard;
    }

    private static Objective objective() {
        return Gamesidebar.objective;
    }

    public static void showsidebar() {
        Objective obj = objective();
        Scoreboard sb = scoreboard();
        if (obj == null || sb == null) return;

        Set<Player> team1 = Teammanager.getteamplayer(Teammanager.sandgame_team_1);
        Set<Player> team2 = Teammanager.getteamplayer(Teammanager.sandgame_team_2);
        long alive1 = countAlive(team1);
        long alive2 = countAlive(team2);
        int dev1 = DeviceManager.countDevicesForTeam(1);
        int dev2 = DeviceManager.countDevicesForTeam(2);

        String alertLine;
        if (Sandgame.stealTracker1.isStealing()) {
            alertLine = "<red>⚠ 红队沙库被偷中!";
        } else if (Sandgame.stealTracker2.isStealing()) {
            alertLine = "<blue>⚠ 蓝队沙库被偷中!";
        } else if (Sandgame.team_1_sand_count <= Sandgame.config.lowSandThreshold
                || Sandgame.team_2_sand_count <= Sandgame.config.lowSandThreshold) {
            alertLine = "<gold>⚠ 沙子进入危机!";
        } else {
            alertLine = "<gray>时长: <white>" + SandgameRules.formatDuration(Sandgame.elapsedSeconds());
        }

        // 修复原版传入 null 与显示不全队友人数的问题，改为清晰易读的团队面板
        setLine(sb, 1, miniMessage.deserialize("<b><#e6c35c>沙子游戏</b> <dark_gray>v2"));
        setLine(sb, 2, miniMessage.deserialize("<dark_gray>━━━━━━━━━━━━━━"));
        setLine(sb, 3, miniMessage.deserialize("<red><b>红队</b> <gray>沙:<red><b>" + Sandgame.team_1_sand_count + "</b> <dark_gray>| <gray>活:<white>" + alive1 + "/" + team1.size()));
        setLine(sb, 4, miniMessage.deserialize("<dark_gray>  设备: <yellow>" + dev1 + "/" + Sandgame.config.maxDevicesPerTeam));
        setLine(sb, 5, miniMessage.deserialize("<blue><b>蓝队</b> <gray>沙:<blue><b>" + Sandgame.team_2_sand_count + "</b> <dark_gray>| <gray>活:<white>" + alive2 + "/" + team2.size()));
        setLine(sb, 6, miniMessage.deserialize("<dark_gray>  设备: <yellow>" + dev2 + "/" + Sandgame.config.maxDevicesPerTeam));
        setLine(sb, 7, miniMessage.deserialize("<gray>下波补给: <yellow><b>" + Sandgame.countdown + "s"));
        setLine(sb, 8, miniMessage.deserialize(alertLine));
        setLine(sb, 9, miniMessage.deserialize("<dark_gray>右键木桶打开商店"));
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
    }

    public static void showPreparingSidebar() {
        Objective obj = objective();
        Scoreboard sb = scoreboard();
        if (obj == null || sb == null) return;

        int rCount = Teammanager.getteamplayer(Teammanager.sandgame_team_1).size();
        int bCount = Teammanager.getteamplayer(Teammanager.sandgame_team_2).size();
        int pCount = Teammanager.getteamplayer(Teammanager.sandgame_prepareteam).size();

        setLine(sb, 1, miniMessage.deserialize("<b><#e6c35c>沙子游戏</b> <green>准备中"));
        setLine(sb, 2, miniMessage.deserialize("<dark_gray>━━━━━━━━━━━━━━"));
        setLine(sb, 3, miniMessage.deserialize("<red>红队人数: <white><b>" + rCount));
        setLine(sb, 4, miniMessage.deserialize("<blue>蓝队人数: <white><b>" + bCount));
        setLine(sb, 5, miniMessage.deserialize("<yellow>待选队伍: <white><b>" + pCount));
        setLine(sb, 6, Component.empty());
        setLine(sb, 7, miniMessage.deserialize("<gray>/sandgame team 选队"));
        setLine(sb, 8, miniMessage.deserialize("<gray>或右键投掷器选队"));
        setLine(sb, 9, miniMessage.deserialize("<dark_gray>━━━━━━━━━━━━━━"));
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
    }

    public static void updatesidebar() {
        if (Sandgame.isstart) {
            showsidebar();
        } else if (Sandgame.phase == Sandgame.Phase.PREPARING || Sandgame.phase == Sandgame.Phase.STARTING) {
            showPreparingSidebar();
        }
    }

    public static void restoreLobbySidebar() {
        Gamesidebar.readconfigline();
    }

    private static long countAlive(Set<Player> players) {
        return players.stream().filter(p -> p.getGameMode() == GameMode.ADVENTURE).count();
    }
}
