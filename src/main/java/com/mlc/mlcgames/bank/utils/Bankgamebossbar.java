package com.mlc.mlcgames.bank.utils;

import com.mlc.mlcgames.Teammanager;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Team;

import static com.mlc.mlcgames.Mlcgames.bankgame;

public class Bankgamebossbar {
    public static BossBar bankgamebossbar;
    public static int bossbarfulltime = 10;
    public static Component bossbarcomponent = Component.text("");

    public static void initBankgamebossbar() {
        bankgamebossbar = BossBar.bossBar(bossbarcomponent, 0, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
    }

    public static void setBossbarstring() {
        Component s = Component.text("");
        s = s.append(Component.text().append(getteamicon(Teammanager.bankgame_thiefteam)).color(NamedTextColor.RED));
        s = s.append(Component.text(" " + bankgame.thiefscore + " : " + bankgame.policescore + " ").color(NamedTextColor.WHITE));
        s = s.append(Component.text().append(getteamicon(Teammanager.bankgame_policeteam)).color(NamedTextColor.BLUE));
        s = s.append(Component.text(" | " + bankgame.getStageText()).color(NamedTextColor.GOLD));
        bankgamebossbar.name(s);
    }

    public static void updateBossbar() {
        setBossbarstring();
        float progress = bossbarfulltime <= 0 ? 0f : (bankgame.remainTime / (float) bossbarfulltime);
        progress = Math.max(0f, Math.min(1f, progress));
        bankgamebossbar.progress(progress);
    }

    public static Component getteamicon(Team t) {
        Component c = Component.text("");
        if (t == null) {
            return c;
        }
        for (String p : t.getEntries()) {
            Player player = Bukkit.getPlayer(p);
            if (player != null) {
                Jobs job = bankgame.playerJobs.getOrDefault(player, Jobs.None);
                if (job == null) {
                    job = Jobs.None;
                }
                c = c.append(Component.text(job.getEmoji()));
            }
        }
        return c;
    }
}
