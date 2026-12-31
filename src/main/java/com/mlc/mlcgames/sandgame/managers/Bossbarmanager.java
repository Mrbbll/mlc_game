package com.mlc.mlcgames.sandgame.managers;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class Bossbarmanager {

    public static BossBar bossBar;
    public static Component bossbarname;

    public static void init() {
        hideAll();
        bossBar = BossBar.bossBar(
                miniMessage.deserialize("<b><#e6c35c>沙子游戏</b> <dark_gray>| <green>准备中"),
                1.0f,
                BossBar.Color.YELLOW,
                BossBar.Overlay.NOTCHED_20
        );
    }

    public static void setBossBar() {
        if (bossBar == null) {
            init();
        }
        int rSand = Sandgame.team_1_sand_count;
        int bSand = Sandgame.team_2_sand_count;
        int lowThreshold = Sandgame.config.lowSandThreshold;

        if (Sandgame.phase == Sandgame.Phase.STARTING) {
            bossbarname = miniMessage.deserialize("<b><#e6c35c>沙子游戏</b> <dark_gray>| <yellow>即将开始… <white>" + Sandgame.countdown + "s");
            bossBar.color(BossBar.Color.YELLOW);
        } else if (Sandgame.isstart) {
            String alert = "";
            if (Sandgame.stealTracker1.isStealing() || Sandgame.stealTracker2.isStealing()) {
                alert = " <dark_gray>| <gold>⚠ 偷沙警报!";
            }
            bossbarname = miniMessage.deserialize(
                    "<red><b>红队沙: " + rSand + "</b>"
                            + " <dark_gray>| <gray>下波补给 <yellow><b>" + Sandgame.countdown + "s</b>"
                            + " <dark_gray>| <blue><b>蓝队沙: " + bSand + "</b>"
                            + alert
            );
            if (rSand <= lowThreshold || bSand <= lowThreshold) {
                bossBar.color(BossBar.Color.RED);
            } else if (rSand > bSand) {
                bossBar.color(BossBar.Color.PINK);
            } else if (bSand > rSand) {
                bossBar.color(BossBar.Color.BLUE);
            } else {
                bossBar.color(BossBar.Color.GREEN);
            }
        } else {
            int p1 = Teammanager.getteamplayer(Teammanager.sandgame_team_1).size();
            int p2 = Teammanager.getteamplayer(Teammanager.sandgame_team_2).size();
            int prep = Teammanager.getteamplayer(Teammanager.sandgame_prepareteam).size();
            bossbarname = miniMessage.deserialize(
                    "<b><#e6c35c>沙子游戏 · 准备阶段</b> <dark_gray>| <red>红:" + p1
                            + " <blue>蓝:" + p2
                            + (prep > 0 ? " <yellow>待选:" + prep : "")
            );
            bossBar.color(BossBar.Color.YELLOW);
        }

        bossBar.name(bossbarname);
        for (Player player : Sandgame.getAllParticipants()) {
            player.showBossBar(bossBar);
        }
    }

    public static void updateBossBar() {
        setBossBar();
        if (Sandgame.phase == Sandgame.Phase.STARTING) {
            bossBar.progress(SandgameRules.clampProgress(Sandgame.countdown, Math.max(1, Sandgame.config.startCountdownSeconds)));
        } else if (Sandgame.isstart) {
            bossBar.progress(SandgameRules.clampProgress(Sandgame.countdown, Math.max(1, Sandgame.config.countdown)));
        } else {
            bossBar.progress(1.0f);
        }
    }

    public static void hideFor(Player player) {
        if (bossBar != null && player != null) {
            player.hideBossBar(bossBar);
        }
    }

    public static void hideAll() {
        if (bossBar == null) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.hideBossBar(bossBar);
        }
    }
}
