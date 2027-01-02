package com.mlc.mlcgames.sandgame;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.core.SandgameStats;
import com.mlc.mlcgames.sandgame.core.StealProgressTracker;
import com.mlc.mlcgames.sandgame.gamephase.end;
import com.mlc.mlcgames.sandgame.listener.Sand_Game_Listener;
import com.mlc.mlcgames.sandgame.managers.StealTimer;
import com.mlc.mlcgames.sandgame.managers.Timer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Team;

import java.util.*;

import static com.mlc.mlcgames.Mlcgames.instance;

public class Sandgame {

    public enum Phase {
        IDLE,
        PREPARING,
        STARTING,
        PLAYING,
        ENDING
    }

    public static Phase phase = Phase.IDLE;
    public static boolean isstart = false;
    public static int countdown = 30;
    public static long matchStartTimeMs = 0L;
    public static int lastWinner = 0;
    public static boolean lowSandAlertedTeam1 = false;
    public static boolean lowSandAlertedTeam2 = false;

    public static Timer timer;
    public static StealTimer stealtimer;
    public static BukkitTask startCountdownTask;
    public static final Map<UUID, BukkitTask> respawnTasks = new HashMap<>();
    public static final Map<UUID, Long> spawnProtectionUntilMs = new HashMap<>();
    public static final Map<UUID, Long> lastTowerHitByTeam = new HashMap<>();
    public static final Map<UUID, Integer> lastTowerTeamId = new HashMap<>();

    public record ReconnectSession(int teamId, long deadlineMs, BukkitTask expireTask) {}
    public static final Map<UUID, ReconnectSession> disconnectedPlayers = new HashMap<>();
    // 本队本局建筑已购买次数（用于建筑越买越贵）
    public static final Map<String, Integer> team1PurchaseCounts = new HashMap<>();
    public static final Map<String, Integer> team2PurchaseCounts = new HashMap<>();

    public static final StealProgressTracker stealTracker1 = new StealProgressTracker();
    public static final StealProgressTracker stealTracker2 = new StealProgressTracker();

    public static final SandgameConfig config = new SandgameConfig();
    public static final SandgameStats stats = new SandgameStats();

    public static int team_1_sand_count = 10;
    public static int team_2_sand_count = 10;

    public static Location team_1_loc;
    public static Location team_2_loc;
    public static Location ready_loc;
    public static Location sand_spawn_loc;
    public static Location item_spawn_loc_1;
    public static Location item_spawn_loc_2;
    public static Location team_1_sand_loc;
    public static Location team_2_sand_loc;
    public static Location money_spawn_loc_1;
    public static Location money_spawn_loc_2;
    public static Location money_spawn_loc_3;
    public static Location money_spawn_loc_4;

    // 兼容旧消息字段，均在 sandgameinit.init() 中从 SandgameConfig 同步
    public static Component start_msg = Component.empty();
    public static Component end_msg_1 = Component.empty();
    public static Component end_msg_2 = Component.empty();
    public static Component end_msg_3 = Component.empty();
    public static Component shop_success_msg = Component.empty();
    public static Component shop_fail_msg = Component.empty();
    public static Component sand_spawn_msg = Component.empty();
    public static Component team_join_msg_1 = Component.empty();
    public static Component team_join_msg_2 = Component.empty();
    public static Component team_1_sand_steal_msg = Component.empty();
    public static Component team_2_sand_steal_msg = Component.empty();
    public static Component team_1_sand_bring_msg = Component.empty();
    public static Component team_2_sand_bring_msg = Component.empty();

    public static final List<Block> player_placed_blocks = new ArrayList<>();
    // 仅追踪沙子游戏产生的掉落物与箭矢，避免结束时误删其他小游戏/主城实体
    public static final Set<UUID> trackedEntities = new HashSet<>();
    // 场地提示全息文字（沙库计数、中央刷沙点）
    public static final List<TextDisplay> arenaHolograms = new ArrayList<>();
    public static TextDisplay team1SandHologram;
    public static TextDisplay team2SandHologram;
    public static TextDisplay centerSpawnHologram;
    public static TextDisplay itemSpawnHologram1;
    public static TextDisplay itemSpawnHologram2;
    public static TextDisplay moneySpawnHologram1;
    public static TextDisplay moneySpawnHologram2;
    public static TextDisplay moneySpawnHologram3;
    public static TextDisplay moneySpawnHologram4;
    public static boolean itemSpawn1Waiting = false;
    public static boolean itemSpawn2Waiting = false;

    public static final Sand_Game_Listener sandGameListener = new Sand_Game_Listener();
    private static NamespacedKey hologramEntityKey;

    public static NamespacedKey hologramEntityKey() {
        if (hologramEntityKey == null) {
            hologramEntityKey = new NamespacedKey(instance, "sandgame_hologram_entity");
        }
        return hologramEntityKey;
    }

    public static Set<World> arenaWorlds() {
        Set<World> worlds = new LinkedHashSet<>();
        Location[] locs = {
                ready_loc, team_1_loc, team_2_loc,
                team_1_sand_loc, team_2_sand_loc, sand_spawn_loc,
                item_spawn_loc_1, item_spawn_loc_2,
                money_spawn_loc_1, money_spawn_loc_2, money_spawn_loc_3, money_spawn_loc_4
        };
        for (Location loc : locs) {
            if (loc != null && loc.getWorld() != null) {
                worlds.add(loc.getWorld());
            }
        }
        if (worlds.isEmpty()) {
            worlds.add(defaultWorld());
        }
        return worlds;
    }

    public static World defaultWorld() {
        if (ready_loc != null && ready_loc.getWorld() != null) {
            return ready_loc.getWorld();
        }
        World world = instance.getServer().getWorld("world");
        if (world != null) {
            return world;
        }
        List<World> worlds = Bukkit.getWorlds();
        if (worlds.isEmpty()) {
            throw new IllegalStateException("未找到任何可用世界，无法初始化沙子游戏。");
        }
        return worlds.get(0);
    }

    public static void trackEntity(Entity entity) {
        if (entity != null) {
            trackedEntities.add(entity.getUniqueId());
        }
    }

    public static void removeTrackedEntities() {
        for (UUID uuid : new ArrayList<>(trackedEntities)) {
            Entity entity = Bukkit.getEntity(uuid);
            if (entity != null && entity.isValid()) {
                entity.remove();
            }
        }
        trackedEntities.clear();
    }

    public static void clearArenaHolograms() {
        for (TextDisplay display : new ArrayList<>(arenaHolograms)) {
            if (display != null && display.getLocation().getWorld() != null) {
                com.mlc.mlcgames.sandgame.items.itemmanager.ensureChunkLoaded(display.getLocation());
            }
            if (display != null && display.isValid()) {
                display.remove();
            }
        }
        arenaHolograms.clear();

        // 兜底扫除带全息标签的残留 TextDisplay（重启/重载后遗留）
        NamespacedKey key = hologramEntityKey();
        for (World world : arenaWorlds()) {
            for (TextDisplay text : world.getEntitiesByClass(TextDisplay.class)) {
                if (text.getPersistentDataContainer().has(key, PersistentDataType.BYTE)) {
                    text.remove();
                }
            }
        }

        team1SandHologram = null;
        team2SandHologram = null;
        centerSpawnHologram = null;
        itemSpawnHologram1 = null;
        itemSpawnHologram2 = null;
        moneySpawnHologram1 = null;
        moneySpawnHologram2 = null;
        moneySpawnHologram3 = null;
        moneySpawnHologram4 = null;
        itemSpawn1Waiting = false;
        itemSpawn2Waiting = false;
    }

    public static void cancelRespawnTask(UUID uuid) {
        BukkitTask task = respawnTasks.remove(uuid);
        if (task != null) {
            task.cancel();
        }
    }

    /**
     * 仅向沙子游戏参与者发送消息，避免向大厅或其他小游戏玩家刷屏。
     */
    public static void broadcast(Component message) {
        if (message == null) return;
        for (Player player : getAllParticipants()) {
            player.sendMessage(message);
        }
    }

    /**
     * 仅向当前正在对战的红/蓝队玩家发送消息。
     */
    public static void broadcastActive(Component message) {
        if (message == null) return;
        for (Player player : getSandgamePlayer()) {
            player.sendMessage(message);
        }
    }

    public static void resetPurchaseCounts() {
        team1PurchaseCounts.clear();
        team2PurchaseCounts.clear();
    }

    public static int getTeamPurchaseCount(int teamId, String itemId) {
        if (itemId == null) return 0;
        Map<String, Integer> map = teamId == 1 ? team1PurchaseCounts : (teamId == 2 ? team2PurchaseCounts : null);
        return map == null ? 0 : map.getOrDefault(itemId, 0);
    }

    public static void recordTeamPurchase(int teamId, String itemId, int qty) {
        if (itemId == null || qty <= 0) return;
        Map<String, Integer> map = teamId == 1 ? team1PurchaseCounts : (teamId == 2 ? team2PurchaseCounts : null);
        if (map != null) {
            map.put(itemId, map.getOrDefault(itemId, 0) + qty);
        }
    }

    public static boolean isEscalatingItem(String itemId) {
        if (itemId == null) return false;
        return switch (itemId) {
            case "sand", "coingen", "sandgen" -> true;
            case "coingenfast", "towerdmg", "towerarmor" -> config.devicePriceIncludeUpgrades;
            default -> false;
        };
    }

    public static int effectivePrice(int teamId, com.mlc.mlcgames.sandgame.items.shopmenuitem.ShopEntry entry) {
        return effectiveBulkPrice(teamId, entry, 1);
    }

    public static int effectiveBulkPrice(int teamId, com.mlc.mlcgames.sandgame.items.shopmenuitem.ShopEntry entry, int qty) {
        int base = entry.price();
        if (!isEscalatingItem(entry.id()) || config.devicePriceStepPercent <= 0.0) {
            return base * Math.max(1, qty);
        }
        int bought = getTeamPurchaseCount(teamId, entry.id());
        return com.mlc.mlcgames.sandgame.core.SandgameRules.calculateBulkScaledPrice(base, bought, qty, config.devicePriceStepPercent);
    }

    public static void clearReconnectSession(UUID uuid) {
        ReconnectSession session = disconnectedPlayers.remove(uuid);
        if (session != null && session.expireTask() != null) {
            session.expireTask().cancel();
        }
    }

    public static void clearAllReconnectSessions() {
        for (ReconnectSession session : new ArrayList<>(disconnectedPlayers.values())) {
            if (session != null && session.expireTask() != null) {
                session.expireTask().cancel();
            }
        }
        disconnectedPlayers.clear();
    }

    public static int effectiveTeamCount(int teamId) {
        int online = Teammanager.getteamplayer(teamId == 1 ? Teammanager.sandgame_team_1 : Teammanager.sandgame_team_2).size();
        int waitingReconnect = 0;
        for (ReconnectSession session : disconnectedPlayers.values()) {
            if (session.teamId() == teamId) {
                waitingReconnect++;
            }
        }
        return online + waitingReconnect;
    }

    public static void cancelAllRespawnTasks() {
        for (BukkitTask task : new ArrayList<>(respawnTasks.values())) {
            if (task != null) {
                task.cancel();
            }
        }
        respawnTasks.clear();
    }

    public static void cancelStartCountdown() {
        if (startCountdownTask != null) {
            startCountdownTask.cancel();
            startCountdownTask = null;
        }
        if (phase == Phase.STARTING) {
            phase = hasParticipants() ? Phase.PREPARING : Phase.IDLE;
        }
    }

    public static void grantSpawnProtection(UUID uuid) {
        int secs = config.respawnProtectionSeconds;
        if (secs > 0) {
            spawnProtectionUntilMs.put(uuid, System.currentTimeMillis() + secs * 1000L);
        }
    }

    public static boolean isSpawnProtected(UUID uuid) {
        Long until = spawnProtectionUntilMs.get(uuid);
        if (until == null) {
            return false;
        }
        if (System.currentTimeMillis() > until) {
            spawnProtectionUntilMs.remove(uuid);
            return false;
        }
        return true;
    }

    public static boolean isSandgamePlayer(Player player) {
        if (player == null) return false;
        return Teammanager.isPlayerInTeam(player, Teammanager.sandgame_team_1)
                || Teammanager.isPlayerInTeam(player, Teammanager.sandgame_team_2)
                || Teammanager.isPlayerInTeam(player, Teammanager.sandgame_prepareteam);
    }

    public static boolean isActiveTeamPlayer(Player player) {
        if (player == null) return false;
        return Teammanager.isPlayerInTeam(player, Teammanager.sandgame_team_1)
                || Teammanager.isPlayerInTeam(player, Teammanager.sandgame_team_2);
    }

    public static int getTeamId(Player player) {
        if (player == null) return 0;
        Team team = Teammanager.getPlayerTeam(player);
        if (team == null) return 0;
        if (team.equals(Teammanager.sandgame_team_1)) return 1;
        if (team.equals(Teammanager.sandgame_team_2)) return 2;
        return 0;
    }

    public static String teamDisplayName(int teamId) {
        return switch (teamId) {
            case 1 -> "<red><b>红队</b>";
            case 2 -> "<blue><b>蓝队</b>";
            default -> "<gray>准备区";
        };
    }

    public static Set<Player> getSandgamePlayer() {
        Set<Player> players = new HashSet<>();
        players.addAll(Teammanager.getteamplayer(Teammanager.sandgame_team_1));
        players.addAll(Teammanager.getteamplayer(Teammanager.sandgame_team_2));
        return players;
    }

    public static Set<Player> getAllParticipants() {
        Set<Player> players = getSandgamePlayer();
        players.addAll(Teammanager.getteamplayer(Teammanager.sandgame_prepareteam));
        return players;
    }

    public static boolean hasParticipants() {
        return !getAllParticipants().isEmpty();
    }

    public static Location getTeamSpawn(int teamId) {
        return teamId == 1 ? team_1_loc : team_2_loc;
    }

    public static Location getTeamSandLocation(int teamId) {
        return teamId == 1 ? team_1_sand_loc : team_2_sand_loc;
    }

    public static int getTeamSandCount(int teamId) {
        return teamId == 1 ? team_1_sand_count : team_2_sand_count;
    }

    public static void setTeamSandCount(int teamId, int count) {
        int safe = Math.max(0, count);
        if (teamId == 1) {
            team_1_sand_count = safe;
        } else if (teamId == 2) {
            team_2_sand_count = safe;
        }
    }

    public static void addTeamSand(int teamId, int delta) {
        setTeamSandCount(teamId, getTeamSandCount(teamId) + delta);
    }

    public static Player getTopKiller() {
        UUID uuid = stats.getTopKiller();
        return uuid == null ? null : Bukkit.getPlayer(uuid);
    }

    public static long elapsedSeconds() {
        if (matchStartTimeMs <= 0L) {
            return 0L;
        }
        return Math.max(0L, (System.currentTimeMillis() - matchStartTimeMs) / 1000L);
    }

    public static void shutdown() {
        cancelStartCountdown();
        cancelAllRespawnTasks();
        clearAllReconnectSessions();
        if (isstart) {
            end.endgame(false, true);
        } else {
            clearArenaHolograms();
            removeTrackedEntities();
            com.mlc.mlcgames.sandgame.managers.DeviceManager.cleanup();
        }
    }
}
