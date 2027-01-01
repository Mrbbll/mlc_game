package com.mlc.mlcgames.sandgame.gamephase;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import com.mlc.mlcgames.sandgame.items.itemmanager;
import com.mlc.mlcgames.sandgame.managers.Bossbarmanager;
import com.mlc.mlcgames.sandgame.managers.DeviceManager;
import com.mlc.mlcgames.sandgame.managers.Sidebarmanager;
import com.mlc.mlcgames.sandgame.managers.StealTimer;
import com.mlc.mlcgames.sandgame.managers.Timer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.HandlerList;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class start {

    public enum StartResult {
        STARTED,
        COUNTDOWN_STARTED,
        ALREADY_RUNNING,
        NOT_ENOUGH_PLAYERS
    }

    public static void startgame() {
        startgame(false);
    }

    public static StartResult startgame(boolean force) {
        if (Sandgame.isstart || Sandgame.phase == Sandgame.Phase.STARTING) {
            return StartResult.ALREADY_RUNNING;
        }

        // 可选：把准备区玩家自动均衡分配到红/蓝队
        if (Sandgame.config.autoBalanceOnStart) {
            autoBalancePreparePlayers();
        }

        int rCount = Teammanager.getteamplayer(Teammanager.sandgame_team_1).size();
        int bCount = Teammanager.getteamplayer(Teammanager.sandgame_team_2).size();
        int minPerTeam = Sandgame.config.minPlayersPerTeam;

        if (!force && (rCount < minPerTeam || bCount < minPerTeam)) {
            return StartResult.NOT_ENOUGH_PLAYERS;
        }
        if (rCount + bCount == 0) {
            return StartResult.NOT_ENOUGH_PLAYERS;
        }

        int delaySec = force ? 0 : Sandgame.config.startCountdownSeconds;
        if (delaySec > 0) {
            Sandgame.phase = Sandgame.Phase.STARTING;
            Sandgame.countdown = delaySec;
            Sandgame.startCountdownTask = new BukkitRunnable() {
                @Override
                public void run() {
                    if (Sandgame.phase != Sandgame.Phase.STARTING) {
                        cancel();
                        Sandgame.startCountdownTask = null;
                        return;
                    }
                    if (Sandgame.countdown <= 0) {
                        cancel();
                        Sandgame.startCountdownTask = null;
                        launchMatch();
                        return;
                    }
                    Bossbarmanager.updateBossBar();
                    Sidebarmanager.updatesidebar();
                    Title title = Title.title(
                            miniMessage.deserialize("<b><#e6c35c>" + Sandgame.countdown),
                            miniMessage.deserialize("<gray>沙子游戏即将开始"),
                            Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(700), Duration.ofMillis(200))
                    );
                    for (Player p : Sandgame.getSandgamePlayer()) {
                        p.showTitle(title);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.9f, 1.0f + (delaySec - Sandgame.countdown) * 0.15f);
                        p.sendMessage(Sandgame.config.prefixed("game_start_countdown",
                                SandgameConfig.unparsed("seconds", Sandgame.countdown)));
                    }
                    Sandgame.countdown--;
                }
            }.runTaskTimer(instance, 0L, 20L);
            return StartResult.COUNTDOWN_STARTED;
        }

        launchMatch();
        return StartResult.STARTED;
    }

    private static void launchMatch() {
        // 先彻底清理上一场残留（防止异常状态带入新对局）
        cleanupPreviousState();

        Sandgame.isstart = true;
        Sandgame.phase = Sandgame.Phase.PLAYING;
        Sandgame.countdown = Sandgame.config.countdown;
        Sandgame.matchStartTimeMs = System.currentTimeMillis();
        Sandgame.team_1_sand_count = Sandgame.config.initialSand;
        Sandgame.team_2_sand_count = Sandgame.config.initialSand;
        Sandgame.lowSandAlertedTeam1 = false;
        Sandgame.lowSandAlertedTeam2 = false;
        Sandgame.lastWinner = 0;
        Sandgame.stats.clear();
        Sandgame.resetPurchaseCounts();
        Sandgame.stealTracker1.reset();
        Sandgame.stealTracker2.reset();
        Sandgame.spawnProtectionUntilMs.clear();
        Sandgame.lastTowerHitByTeam.clear();
        Sandgame.lastTowerTeamId.clear();

        // 取消重复注册再重新注册监听
        HandlerList.unregisterAll(Sandgame.sandGameListener);
        Bukkit.getPluginManager().registerEvents(Sandgame.sandGameListener, instance);

        // 生成场地全息指引
        spawnArenaHolograms();

        // 主线程安全传送并初始化玩家状态（修复原 teleportAsync 异步回调操作背包的竞态 Bug）
        for (Player player : Sandgame.getSandgamePlayer()) {
            int teamId = Sandgame.getTeamId(player);
            Location spawn = Sandgame.getTeamSpawn(teamId);
            if (spawn == null || spawn.getWorld() == null) {
                spawn = Sandgame.defaultWorld().getSpawnLocation();
            }
            initState(player);
            Sandgame.stats.trackPlayer(player.getUniqueId(), player.getName());
            player.setRespawnLocation(spawn, true);
            player.teleport(spawn);
            itemmanager.giveBaseItems(player);
            Sandgame.grantSpawnProtection(player.getUniqueId());
            player.showTitle(Title.title(
                    miniMessage.deserialize("<b><green>对局开始！"),
                    miniMessage.deserialize("<gray>保卫己方沙库 · 抢夺中央金沙"),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1500), Duration.ofMillis(500))
            ));
            player.sendMessage(Sandgame.config.prefixed("game_rules"));
        }

        // 启动主计时器与高频交沙/偷沙检测器
        Sandgame.timer = new Timer();
        Sandgame.stealtimer = new StealTimer();
        Sandgame.timer.runTaskTimer(instance, 20L, 20L);
        Sandgame.stealtimer.runTaskTimer(instance, 10L, Sandgame.config.stealCheckIntervalTicks);

        Bossbarmanager.updateBossBar();
        Sidebarmanager.updatesidebar();
        Sandgame.broadcast(Sandgame.config.prefixed("game_start"));
    }

    private static void autoBalancePreparePlayers() {
        List<UUID> waiting = new ArrayList<>();
        for (Player p : Teammanager.getteamplayer(Teammanager.sandgame_prepareteam)) {
            waiting.add(p.getUniqueId());
        }
        if (waiting.isEmpty()) return;

        int rCount = Teammanager.getteamplayer(Teammanager.sandgame_team_1).size();
        int bCount = Teammanager.getteamplayer(Teammanager.sandgame_team_2).size();
        for (SandgameRules.TeamAssignment assign : SandgameRules.balanceTeams(waiting, rCount, bCount)) {
            Player p = Bukkit.getPlayer(assign.playerId());
            if (p == null) continue;
            if (assign.teamId() == 1) {
                Teammanager.addPlayerToTeam(Teammanager.sandgame_team_1, p);
                p.sendMessage(Sandgame.config.prefixed("team_join_1",
                        SandgameConfig.unparsed("count", Teammanager.getteamplayer(Teammanager.sandgame_team_1).size())));
            } else {
                Teammanager.addPlayerToTeam(Teammanager.sandgame_team_2, p);
                p.sendMessage(Sandgame.config.prefixed("team_join_2",
                        SandgameConfig.unparsed("count", Teammanager.getteamplayer(Teammanager.sandgame_team_2).size())));
            }
        }
    }

    private static void cleanupPreviousState() {
        if (Sandgame.timer != null) {
            Sandgame.timer.cancel();
            Sandgame.timer = null;
        }
        if (Sandgame.stealtimer != null) {
            Sandgame.stealtimer.cancel();
            Sandgame.stealtimer = null;
        }
        Sandgame.cancelAllRespawnTasks();
        Sandgame.clearAllReconnectSessions();
        DeviceManager.cleanup();
        Sandgame.clearArenaHolograms();
        Sandgame.removeTrackedEntities();
        for (Block block : Sandgame.player_placed_blocks) {
            block.setType(Material.AIR);
        }
        Sandgame.player_placed_blocks.clear();
    }

    private static void spawnArenaHolograms() {
        Sandgame.clearArenaHolograms();
        Sandgame.team1SandHologram = createHologram(Sandgame.team_1_sand_loc, 2.1);
        Sandgame.team2SandHologram = createHologram(Sandgame.team_2_sand_loc, 2.1);
        Sandgame.centerSpawnHologram = createHologram(Sandgame.sand_spawn_loc, 2.0);
        Sandgame.itemSpawnHologram1 = createHologram(Sandgame.item_spawn_loc_1, 1.8);
        Sandgame.itemSpawnHologram2 = createHologram(Sandgame.item_spawn_loc_2, 1.8);
        Sandgame.moneySpawnHologram1 = createHologram(Sandgame.money_spawn_loc_1, 1.6);
        Sandgame.moneySpawnHologram2 = createHologram(Sandgame.money_spawn_loc_2, 1.6);
        Sandgame.moneySpawnHologram3 = createHologram(Sandgame.money_spawn_loc_3, 1.6);
        Sandgame.moneySpawnHologram4 = createHologram(Sandgame.money_spawn_loc_4, 1.6);
        Timer.updateHolograms();
    }

    private static TextDisplay createHologram(Location base, double yOffset) {
        if (base == null || base.getWorld() == null) return null;
        TextDisplay display = base.getWorld().spawn(base.clone().add(0, yOffset, 0), TextDisplay.class, e -> {
            e.setBillboard(Display.Billboard.CENTER);
            e.setAlignment(TextDisplay.TextAlignment.CENTER);
            e.setBackgroundColor(Color.fromARGB(100, 15, 15, 20));
            e.setSeeThrough(false);
            e.getPersistentDataContainer().set(Sandgame.hologramEntityKey(), org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        });
        Sandgame.arenaHolograms.add(display);
        return display;
    }

    private static void initState(Player player) {
        player.closeInventory();
        player.getInventory().clear();
        player.clearActivePotionEffects();
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(maxHealth != null ? maxHealth.getValue() : 20.0);
        player.setFoodLevel(20);
        player.setSaturation(10.0f);
        player.setFireTicks(0);
        player.setFallDistance(0);
        player.setGameMode(GameMode.ADVENTURE);
        player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.7f, 1.0f);
    }
}
