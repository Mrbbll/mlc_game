package com.mlc.mlcgames.clash.ui;

import com.mlc.mlcgames.clash.map.MapTemplate;
import com.mlc.mlcgames.clash.player.ClashPlayer;
import com.mlc.mlcgames.clash.state.MatchPhase;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.ClashTower;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Clash HUD 服务：顶部 BossBar、右侧 Scoreboard、ActionBar 提示与胜负 Title。 */
public final class ClashHudService {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private BossBar bossBar;

    public void createBossBar(Collection<ClashPlayer> players) {
        removeBossBar(players);
        bossBar = BossBar.bossBar(
                MM.deserialize("<gold>ClashMC 对战准备中</gold>"),
                1.0f,
                BossBar.Color.YELLOW,
                BossBar.Overlay.PROGRESS
        );
        for (ClashPlayer cp : players) {
            Player p = cp.bukkit();
            if (p != null && p.isOnline()) p.showBossBar(bossBar);
        }
    }

    public void updateBossBar(int redCrowns, int blueCrowns, int remainingSec, int totalSec,
                              MatchPhase phase, double effectiveMultiplier) {
        if (bossBar == null) return;
        int min = Math.max(0, remainingSec) / 60;
        int sec = Math.max(0, remainingSec) % 60;
        String text = String.format(Locale.ROOT,
                "<red>红 %d♛</red> <dark_gray>|</dark_gray> <white>%02d:%02d</white> <dark_gray>|</dark_gray> <blue>蓝 %d♛</blue> <dark_gray>|</dark_gray> <aqua>%s %.1fx</aqua>",
                redCrowns, min, sec, blueCrowns, phase.displayName(), effectiveMultiplier);
        bossBar.name(MM.deserialize(text));
        bossBar.progress(totalSec > 0 ? Math.clamp((float) remainingSec / totalSec, 0.0f, 1.0f) : 0.0f);
        bossBar.color(switch (phase) {
            case NORMAL -> BossBar.Color.GREEN;
            case DOUBLE_ELIXIR, OVERTIME -> BossBar.Color.YELLOW;
            case TRIPLE_ELIXIR, TIEBREAKER -> BossBar.Color.RED;
        });
    }

    public void updateScoreboards(Collection<ClashPlayer> players, MapTemplate map, int redCount, int blueCount,
                                  Collection<ClashTower> towers, java.util.function.Function<TeamSide, Double> intervalFn) {
        for (ClashPlayer cp : players) {
            Player p = cp.bukkit();
            if (p == null || !p.isOnline()) continue;
            Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
            // 同步注册红/蓝/旁观队到独立计分板，确保切换侧边栏后 Tab 列表仍显示身份色
            var redTeam = sb.registerNewTeam("clash_red");
            redTeam.color(TeamSide.RED.textColor());
            redTeam.prefix(MM.deserialize("<red>[红] </red>"));
            var blueTeam = sb.registerNewTeam("clash_blue");
            blueTeam.color(TeamSide.BLUE.textColor());
            blueTeam.prefix(MM.deserialize("<blue>[蓝] </blue>"));
            var specTeam = sb.registerNewTeam("clash_spectator");
            specTeam.color(net.kyori.adventure.text.format.NamedTextColor.GRAY);
            specTeam.prefix(MM.deserialize("<gray>[旁观] </gray>"));
            for (ClashPlayer member : players) {
                if (member.team() == TeamSide.RED) redTeam.addEntry(member.name());
                else if (member.team() == TeamSide.BLUE) blueTeam.addEntry(member.name());
                else specTeam.addEntry(member.name());
            }
            Objective obj = sb.registerNewObjective("clash", Criteria.DUMMY,
                    MM.deserialize("<gold><bold>ClashMC</bold></gold>"));
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            List<String> lines = new ArrayList<>();
            lines.add("<gray>地图: <white>" + (map != null ? map.id() : "-") + "</white></gray>");
            lines.add("<gray>赛制: <red>" + redCount + "</red>v<blue>" + blueCount + "</blue></gray>");
            if (cp.team() != null) {
                double iv = intervalFn.apply(cp.team());
                lines.add(String.format(Locale.ROOT, "<gray>回费: <aqua>%.2fs/费</aqua></gray>", iv));
            } else {
                lines.add("<gray>身份: <white>旁观模式</white></gray>");
            }
            lines.add("<dark_gray>──────────</dark_gray>");
            for (ClashTower t : towers) {
                int pct = (int) Math.round(t.hpRatio() * 100);
                String color = t.isDestroyed() ? "<dark_gray>" : t.team().miniMessageTag();
                String status = t.isDestroyed() ? "✖" : (pct + "%");
                lines.add(color + t.team().displayName() + t.role().displayName() + ": <white>" + status + "</white>");
            }
            int score = lines.size();
            for (int i = 0; i < lines.size(); i++) {
                var scoreObj = obj.getScore("cl_" + i);
                scoreObj.customName(MM.deserialize(lines.get(i)));
                scoreObj.setScore(score - i);
            }
            p.setScoreboard(sb);
        }
    }

    public void showTitle(Collection<ClashPlayer> players, String miniTitle, String miniSubtitle) {
        Title title = Title.title(
                MM.deserialize(miniTitle),
                MM.deserialize(miniSubtitle),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(400))
        );
        for (ClashPlayer cp : players) {
            Player p = cp.bukkit();
            if (p != null && p.isOnline()) p.showTitle(title);
        }
    }

    public void sendActionBar(Player player, String mini) {
        if (player != null && player.isOnline()) player.sendActionBar(MM.deserialize(mini));
    }

    public void broadcast(Collection<ClashPlayer> players, String mini) {
        Component msg = MM.deserialize(mini);
        for (ClashPlayer cp : players) {
            Player p = cp.bukkit();
            if (p != null && p.isOnline()) p.sendMessage(msg);
        }
    }

    public void removeBossBar(Collection<ClashPlayer> players) {
        if (bossBar == null) return;
        for (ClashPlayer cp : players) {
            Player p = cp.bukkit();
            if (p != null && p.isOnline()) p.hideBossBar(bossBar);
        }
        bossBar = null;
    }

    public void hideFromPlayer(Player player) {
        if (bossBar != null && player != null && player.isOnline()) {
            player.hideBossBar(bossBar);
        }
    }
}
