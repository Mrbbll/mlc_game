package com.mlc.mlcgames.clash.arena;

import com.mlc.mlcgames.clash.card.AimRaycastTask;
import com.mlc.mlcgames.clash.card.CardDefinition;
import com.mlc.mlcgames.clash.card.CardDefinition.UnitSpec;
import com.mlc.mlcgames.clash.card.CardEnums.CardCategory;
import com.mlc.mlcgames.clash.card.CardLoreRenderer;
import com.mlc.mlcgames.clash.card.CardLoreRenderer.RenderMode;
import com.mlc.mlcgames.clash.card.CardRegistry;
import com.mlc.mlcgames.clash.card.CastValidator;
import com.mlc.mlcgames.clash.deck.DeckStorage;
import com.mlc.mlcgames.clash.map.ArenaWorldManager;
import com.mlc.mlcgames.clash.map.MapRegistry;
import com.mlc.mlcgames.clash.map.MapSelector;
import com.mlc.mlcgames.clash.map.MapTemplate;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.map.ZoneEvaluator;
import com.mlc.mlcgames.clash.packet.CommanderVisibilityInterceptor;
import com.mlc.mlcgames.clash.packet.VirtualPreviewService;
import com.mlc.mlcgames.clash.packet.VirtualPreviewService.IndicatorKind;
import com.mlc.mlcgames.clash.player.ClashPlayer;
import com.mlc.mlcgames.clash.scaling.DynamicScalingPolicy;
import com.mlc.mlcgames.clash.state.GameState;
import com.mlc.mlcgames.clash.state.MatchPhase;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.ClashTower;
import com.mlc.mlcgames.clash.tower.TowerRole;
import com.mlc.mlcgames.clash.ui.ClashHudService;
import com.mlc.mlcgames.clash.unit.BuildingInstance;
import com.mlc.mlcgames.clash.unit.ClashUnit;
import com.mlc.mlcgames.clash.unit.ClashUnitGoal;
import com.mlc.mlcgames.clash.unit.SpellExecutor;
import com.mlc.mlcgames.clash.unit.UnitRegistry;
import com.mlc.mlcgames.clash.unit.UnitVisualConfigurator;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * ClashMC 核心对局控制器：管理状态机、地图投票、四阶段圣水与加时/Tiebreaker 胜负、
 * 1v1~10v10 掉线实时补速、塔防回滚、发包隐身与无残留清理。
 */
public final class ClashArena implements ClashUnitGoal.MatchHooks {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final JavaPlugin plugin;
    private final ArenaWorldManager worldManager;
    private final MapRegistry mapRegistry;
    private final CardRegistry cardRegistry;
    private final CardLoreRenderer loreRenderer;
    private final DeckStorage deckStorage;
    private final CommanderVisibilityInterceptor visibility;
    private final VirtualPreviewService previews;
    private final ClashHudService hud = new ClashHudService();
    private final MapSelector mapSelector = new MapSelector();

    private final Map<UUID, ClashPlayer> players = new LinkedHashMap<>();
    private final Map<String, ClashTower> towers = new LinkedHashMap<>();
    private final Set<String> destroyedTowerIds = new HashSet<>();
    private final Map<TeamSide, Integer> crowns = new EnumMap<>(TeamSide.class);

    private GameState state = GameState.WAITING;
    private MatchPhase phase = MatchPhase.NORMAL;
    private MapTemplate activeMap;
    private ZoneEvaluator zones;
    private UnitRegistry unitRegistry;
    private ClashUnitGoal unitGoal;
    private SpellExecutor spellExecutor;
    private AimRaycastTask aimTask;

    private BukkitTask mainTicker;
    private int tickCounter;
    private int stateSecondsLeft;
    private int matchElapsedSec;
    private int phaseTotalSec = 180;
    private boolean mapLocked;
    private boolean debugSinglePlayer;
    private TeamSide winner;

    // 可配置参数
    private int minPlayersToStart = 2;
    private int maxPlayers = 20;
    private int countdownSeconds = 30;
    private int lockMapAtSeconds = 5;
    private int endingSeconds = 10;
    private int voteChoices = 3;
    private int normalSeconds = 120;
    private int doubleElixirSeconds = 60;
    private int overtimeSeconds = 120;
    private int tiebreakerSeconds = 3;
    private int maxElixir = 10;
    private int elixirSyncTicks = 2;
    private int deployDelayTicks = 20;
    private boolean showTeammateAim = true;
    private int aiEvalInterval = 4;
    private int bucketSize = 8;

    public ClashArena(JavaPlugin plugin, ArenaWorldManager worldManager, MapRegistry mapRegistry,
                      CardRegistry cardRegistry, CardLoreRenderer loreRenderer, DeckStorage deckStorage,
                      CommanderVisibilityInterceptor visibility, VirtualPreviewService previews) {
        this.plugin = plugin;
        this.worldManager = worldManager;
        this.mapRegistry = mapRegistry;
        this.cardRegistry = cardRegistry;
        this.loreRenderer = loreRenderer;
        this.deckStorage = deckStorage;
        this.visibility = visibility;
        this.previews = previews;
        crowns.put(TeamSide.RED, 0);
        crowns.put(TeamSide.BLUE, 0);
    }

    public void reloadSettings(org.bukkit.configuration.file.FileConfiguration cfg) {
        this.minPlayersToStart = cfg.getInt("matchmaking.min-players-to-start", 2);
        this.maxPlayers = cfg.getInt("matchmaking.max-players", 20);
        this.countdownSeconds = cfg.getInt("matchmaking.countdown-seconds", 30);
        this.lockMapAtSeconds = cfg.getInt("matchmaking.lock-map-at-seconds", 5);
        this.endingSeconds = cfg.getInt("matchmaking.ending-seconds", 10);
        this.voteChoices = cfg.getInt("matchmaking.vote-choices", 3);
        this.normalSeconds = cfg.getInt("phases.normal-seconds", 120);
        this.doubleElixirSeconds = cfg.getInt("phases.double-elixir-seconds", 60);
        this.overtimeSeconds = cfg.getInt("phases.overtime-seconds", 120);
        this.tiebreakerSeconds = cfg.getInt("phases.tiebreaker-seconds", 3);
        this.maxElixir = cfg.getInt("elixir.max", 10);
        this.elixirSyncTicks = Math.max(1, cfg.getInt("elixir.sync-interval-ticks", 2));
        this.deployDelayTicks = Math.max(1, cfg.getInt("preview.deploy-delay-ticks", 20));
        this.showTeammateAim = cfg.getBoolean("preview.show-teammate-aim-cursor", true);
        this.aiEvalInterval = Math.max(1, cfg.getInt("performance.ai-eval-interval-ticks", 4));
        this.bucketSize = Math.max(2, cfg.getInt("performance.bucket-size", 8));
        this.aimTask = new AimRaycastTask(previews, cardRegistry, showTeammateAim);
    }

    public void startTicker() {
        stopTicker();
        mainTicker = plugin.getServer().getScheduler().runTaskTimer(plugin, this::onTick, 1L, 1L);
    }

    public void stopTicker() {
        if (mainTicker != null) {
            mainTicker.cancel();
            mainTicker = null;
        }
    }

    public GameState state() { return state; }
    public MapTemplate activeMap() { return activeMap; }
    public MapSelector mapSelector() { return mapSelector; }
    public boolean isParticipant(UUID uuid) { return players.containsKey(uuid); }
    public ClashPlayer getPlayer(UUID uuid) { return players.get(uuid); }

    public void join(Player player) {
        if (players.containsKey(player.getUniqueId())) {
            player.sendMessage(MM.deserialize("<yellow>你已在 Clash 对局队列中。</yellow>"));
            return;
        }
        if (state == GameState.ACTIVE || state == GameState.ENDING || state == GameState.RESETTING) {
            player.sendMessage(MM.deserialize("<red>当前对局正在进行中，请稍后再加入。</red>"));
            return;
        }
        if (players.size() >= maxPlayers) {
            player.sendMessage(MM.deserialize("<red>房间已满（" + maxPlayers + " 人）。</red>"));
            return;
        }
        ClashPlayer cp = new ClashPlayer(player);
        players.put(player.getUniqueId(), cp);
        giveLobbyItems(player);
        hud.broadcast(players.values(), "<green>+ " + player.getName() + "</green> <gray>加入了 Clash (" + players.size() + "/" + maxPlayers + ")</gray>");

        if (state == GameState.WAITING && players.size() >= minPlayersToStart) {
            enterCountdown();
        }
    }

    public void leave(UUID uuid) {
        ClashPlayer cp = players.remove(uuid);
        if (cp == null) return;
        Player p = cp.bukkit();
        if (p != null) {
            hud.hideFromPlayer(p);
            visibility.removePlayer(uuid, p.getEntityId());
            previews.remove("aim_" + uuid);
            cp.snapshot().restore(p);
            p.sendMessage(MM.deserialize("<gray>已退出 Clash 并还原状态。</gray>"));
        }
        if (state == GameState.ACTIVE) {
            // 动态重算少打多补速与塔缩放；若某队全空则直接判负
            int red = teamCount(TeamSide.RED);
            int blue = teamCount(TeamSide.BLUE);
            if (!debugSinglePlayer && (red == 0 || blue == 0)) {
                endMatch(red == 0 ? TeamSide.BLUE : TeamSide.RED, "对方全员离场");
                return;
            }
            int maxTeam = Math.max(1, Math.max(red, blue));
            for (ClashTower t : towers.values()) {
                if (!t.isDestroyed()) t.applyScaling(maxTeam, false);
            }
            hud.broadcast(players.values(), "<yellow>" + cp.name() + " 离场，已重新平衡圣水回复与防御塔强度。</yellow>");
        } else if (state == GameState.COUNTDOWN && players.size() < minPlayersToStart) {
            state = GameState.WAITING;
            mapSelector.clear();
            hud.broadcast(players.values(), "<yellow>人数不足，已暂停倒计时。</yellow>");
        }
    }

    public boolean forceStart(String requestedMapId, boolean allowSinglePlayer) {
        if (players.isEmpty()) return false;
        MapTemplate chosen = requestedMapId != null ? mapRegistry.get(requestedMapId) : null;
        if (chosen == null) {
            List<MapTemplate> pool = mapRegistry.enabledMapsFor(Math.max(2, players.size()));
            if (pool.isEmpty()) pool = mapRegistry.enabledMaps();
            if (pool.isEmpty()) return false;
            chosen = pool.getFirst();
        }
        this.debugSinglePlayer = allowSinglePlayer && players.size() == 1;
        this.activeMap = chosen;
        beginMatch();
        return true;
    }

    public void forceStop() {
        if (state == GameState.WAITING) return;
        enterResetting();
    }

    public void handleCardUse(Player player) {
        if (state != GameState.ACTIVE) return;
        ClashPlayer cp = players.get(player.getUniqueId());
        if (cp == null || cp.cycle() == null) return;
        int slot = player.getInventory().getHeldItemSlot();
        if (slot < 0 || slot > 3) return;
        String cardId = cp.cycle().cardAt(slot);
        CardDefinition card = cardRegistry.get(cardId);
        if (card == null) return;

        Location ground = AimRaycastTask.raycastGround(player, activeMap.origin().y(), activeMap);
        if (ground == null) {
            hud.sendActionBar(player, "<red>请准星对准地面再释放</red>");
            return;
        }
        List<double[]> footprints = unitRegistry.buildingFootprints();
        CastValidator.Result res = CastValidator.validate(cp, card, ground, activeMap, zones, destroyedTowerIds, footprints);
        if (!res.valid()) {
            hud.sendActionBar(player, res.reason());
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            return;
        }
        if (!cp.elixir().spend(card.cost())) {
            hud.sendActionBar(player, "<red>圣水不足</red>");
            return;
        }
        cp.cycle().consume(slot);
        cp.incCardsPlayed();
        syncHotbar(cp);

        // 发送仅本队可见的 1 秒部署前摇贴图
        List<Player> teamViewers = onlineTeamPlayers(cp.team());
        float size = (float) (card.previewRadius() * 2.0);
        previews.showTimed(plugin, "deploy_" + UUID.randomUUID(), IndicatorKind.TEAMMATE_PREVIEW,
                ground, size, size, cp.team() == TeamSide.RED ? 0f : 180f, teamViewers, deployDelayTicks);

        if (card.category() == CardCategory.SPELL && card.spell() != null) {
            spellExecutor.cast(cp.uuid(), cp.team(), card.spell(), ground);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
        } else if (card.category() == CardCategory.BUILDING && card.building() != null) {
            Location loc = ground.clone();
            UUID owner = cp.uuid();
            String ownerName = cp.name();
            TeamSide team = cp.team();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (state != GameState.ACTIVE) return;
                BuildingInstance b = new BuildingInstance(owner, ownerName, team, card.id(), card.name(), card.building(), loc);
                b.spawn();
                unitRegistry.addBuilding(b);
            }, deployDelayTicks);
        } else if (card.category() == CardCategory.UNIT && card.unit() != null) {
            Location loc = ground.clone();
            UUID owner = cp.uuid();
            TeamSide team = cp.team();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (state != GameState.ACTIVE) return;
                UnitSpec u = card.unit();
                for (int i = 0; i < u.count(); i++) {
                    double angle = (2.0 * Math.PI * i) / Math.max(1, u.count());
                    double r = u.count() > 1 ? Math.min(1.6, 0.5 + u.count() * 0.08) : 0.0;
                    Location spawnLoc = loc.clone().add(Math.cos(angle) * r, 0.05, Math.sin(angle) * r);
                    spawnUnitFromSpec(owner, team, card.id(), u, spawnLoc, 0);
                }
            }, deployDelayTicks);
        }
    }

    private void enterCountdown() {
        state = GameState.COUNTDOWN;
        stateSecondsLeft = countdownSeconds;
        mapLocked = false;
        mapSelector.pickCandidates(mapRegistry, players.size(), voteChoices);
        hud.broadcast(players.values(), "<gold>人满准备！</gold> <yellow>" + countdownSeconds + "s 后开战，使用 <aqua>/clash vote</aqua> 或快捷栏地图投票。</yellow>");
    }

    private void beginMatch() {
        if (activeMap == null) {
            state = GameState.WAITING;
            return;
        }
        World world = worldManager.resolveWorld(activeMap.worldName());
        if (world == null) {
            hud.broadcast(players.values(), "<red>地图世界加载失败: " + activeMap.worldName() + "</red>");
            state = GameState.WAITING;
            return;
        }

        state = GameState.ACTIVE;
        phase = MatchPhase.NORMAL;
        matchElapsedSec = 0;
        phaseTotalSec = normalSeconds + doubleElixirSeconds;
        winner = null;
        crowns.put(TeamSide.RED, 0);
        crowns.put(TeamSide.BLUE, 0);
        destroyedTowerIds.clear();
        towers.clear();

        zones = new ZoneEvaluator(activeMap);
        unitRegistry = new UnitRegistry(bucketSize);
        unitGoal = new ClashUnitGoal(plugin, activeMap, zones, unitRegistry, cardRegistry, this, aiEvalInterval);
        spellExecutor = new SpellExecutor(plugin, unitRegistry, this);

        // 随机均分阵营
        List<ClashPlayer> shuffled = new ArrayList<>(players.values());
        Collections.shuffle(shuffled);
        Map<UUID, TeamSide> teamMap = new HashMap<>();
        for (int i = 0; i < shuffled.size(); i++) {
            TeamSide side = (i % 2 == 0) ? TeamSide.RED : TeamSide.BLUE;
            ClashPlayer cp = shuffled.get(i);
            cp.setTeam(side);
            teamMap.put(cp.uuid(), side);
        }

        int maxTeam = Math.max(1, Math.max(teamCount(TeamSide.RED), teamCount(TeamSide.BLUE)));
        // 生成双方主防御塔及塔顶守卫
        for (TeamSide side : TeamSide.values()) {
            for (TowerSpec spec : activeMap.team(side).towers()) {
                ClashTower tower = new ClashTower(spec, side, world, activeMap.origin(), maxTeam);
                tower.initVisuals();
                towers.put(spec.id().toUpperCase(), tower);
            }
        }

        // 传送指挥官、开启飞行、初始化圣水与 4+1 卡组循环
        for (ClashPlayer cp : players.values()) {
            Player p = cp.bukkit();
            if (p == null || !p.isOnline()) continue;
            var sp = activeMap.team(cp.team()).commanderSpawn();
            if (sp != null) p.teleport(sp.toWorld(world, activeMap.origin()));
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(true);
            p.setFlying(true);
            p.setCollidable(false);
            p.setInvulnerable(true);
            p.setFoodLevel(20);
            p.setHealth(20.0);
            cp.initMatchState(maxElixir, 5.0, deckStorage.getDeck(cp.uuid()));
            syncHotbar(cp);
            cp.elixir().syncXpBar(p);
        }

        visibility.activateMatch(teamMap);
        hud.createBossBar(players.values());
        hud.showTitle(players.values(), "<gold><bold>ClashMC 开战！</bold></gold>", activeMap.displayName());
    }

    private void onTick() {
        tickCounter++;
        if (state == GameState.COUNTDOWN) {
            if (tickCounter % 20 == 0) {
                stateSecondsLeft--;
                if (!mapLocked && stateSecondsLeft <= lockMapAtSeconds) {
                    mapLocked = true;
                    activeMap = mapSelector.finalizeWinner();
                    if (activeMap != null) {
                        hud.broadcast(players.values(), "<gold>地图已锁定: </gold>" + activeMap.displayName());
                    }
                }
                if (stateSecondsLeft <= 0) {
                    if (activeMap == null) activeMap = mapSelector.finalizeWinner();
                    debugSinglePlayer = false;
                    beginMatch();
                } else if (stateSecondsLeft <= 5 || stateSecondsLeft % 10 == 0) {
                    hud.broadcast(players.values(), "<yellow>距开战还有 <white>" + stateSecondsLeft + "</white> 秒...</yellow>");
                }
            }
            return;
        }

        if (state == GameState.ACTIVE) {
            tickActive();
            return;
        }

        if (state == GameState.ENDING) {
            if (tickCounter % 20 == 0) {
                stateSecondsLeft--;
                if (stateSecondsLeft <= 0) enterResetting();
            }
        }
    }

    private void tickActive() {
        double mapMult = activeMap.modifiers().elixirMultiplier();
        int redN = Math.max(1, teamCount(TeamSide.RED));
        int blueN = Math.max(1, teamCount(TeamSide.BLUE));

        // 1. 圣水回复与经验条同步
        if (tickCounter % elixirSyncTicks == 0) {
            for (ClashPlayer cp : players.values()) {
                Player p = cp.bukkit();
                if (p == null || !p.isOnline()) continue;
                int mine = cp.team() == TeamSide.RED ? redN : blueN;
                int opp = cp.team() == TeamSide.RED ? blueN : redN;
                double iv = DynamicScalingPolicy.finalElixirIntervalSeconds(mine, opp);
                cp.elixir().tick(elixirSyncTicks, iv, phase.elixirMultiplier(), mapMult);
                cp.elixir().syncXpBar(p);
                if (cp.elixir().whole() != cp.lastSyncedWholeElixir()) {
                    cp.setLastSyncedWholeElixir(cp.elixir().whole());
                    syncHotbar(cp);
                }
            }
        }

        // 2. 指挥官飞行边界钳制 & 仅本队可见地面贴图预览
        if (tickCounter % 2 == 0) {
            List<double[]> footprints = unitRegistry.buildingFootprints();
            for (ClashPlayer cp : players.values()) {
                Player p = cp.bukkit();
                if (p == null || !p.isOnline()) continue;
                clampCommanderFlight(p);
                aimTask.updatePlayer(cp, activeMap, zones, destroyedTowerIds, footprints, onlineTeamPlayers(cp.team()));
            }
        }

        // 3. 战斗单位、建筑、法术、主防御塔 Tick
        if (phase != MatchPhase.TIEBREAKER) {
            unitGoal.tickAll(tickCounter);
            unitRegistry.runSpellEffects();
            List<ClashUnit> units = new ArrayList<>(unitRegistry.allUnits());
            for (ClashTower t : towers.values()) {
                t.tick(units);
            }
        } else {
            // Tiebreaker 3 秒内全塔同步高速掉血，最低血量塔先倒塌一方判负
            for (ClashTower t : towers.values()) {
                if (t.isDestroyed()) continue;
                double drain = t.maxHp() / (tiebreakerSeconds * 20.0);
                if (t.damage(drain)) {
                    endMatch(t.team().opposite(), "绝杀判定（" + t.team().displayName() + "塔率先倒塌）");
                    return;
                }
            }
        }

        // 4. 每秒推进阶段与 HUD
        if (tickCounter % 20 == 0) {
            matchElapsedSec++;
            updatePhase();
            int remaining = Math.max(0, currentRemainingSeconds());
            hud.updateBossBar(crowns.get(TeamSide.RED), crowns.get(TeamSide.BLUE), remaining, phaseTotalSec,
                    phase, phase.elixirMultiplier() * mapMult);
            hud.updateScoreboards(players.values(), activeMap, teamCount(TeamSide.RED), teamCount(TeamSide.BLUE),
                    towers.values(), side -> DynamicScalingPolicy.finalElixirIntervalSeconds(
                            Math.max(1, teamCount(side)), Math.max(1, teamCount(side.opposite()))));
        }
    }

    private void updatePhase() {
        int endNormal = normalSeconds;
        int endDouble = endNormal + doubleElixirSeconds;
        int endOt1 = endDouble + overtimeSeconds / 2;
        int endOt2 = endDouble + overtimeSeconds;

        if (phase == MatchPhase.NORMAL && matchElapsedSec >= endNormal) {
            phase = MatchPhase.DOUBLE_ELIXIR;
            hud.showTitle(players.values(), "<yellow>双倍圣水！</yellow>", "<gray>回费速度 ×2</gray>");
        } else if (phase == MatchPhase.DOUBLE_ELIXIR && matchElapsedSec >= endDouble) {
            int rc = crowns.get(TeamSide.RED), bc = crowns.get(TeamSide.BLUE);
            if (rc != bc) {
                endMatch(rc > bc ? TeamSide.RED : TeamSide.BLUE, "常规时间皇冠领先");
            } else {
                phase = MatchPhase.OVERTIME;
                phaseTotalSec = overtimeSeconds;
                hud.showTitle(players.values(), "<gold>加时突然死亡！</gold>", "<gray>先摧毁一座塔者胜</gray>");
            }
        } else if (phase == MatchPhase.OVERTIME && matchElapsedSec >= endOt1) {
            phase = MatchPhase.TRIPLE_ELIXIR;
            hud.showTitle(players.values(), "<red>三倍圣水！</red>", "<gray>回费速度 ×3</gray>");
        } else if (phase == MatchPhase.TRIPLE_ELIXIR && matchElapsedSec >= endOt2) {
            phase = MatchPhase.TIEBREAKER;
            phaseTotalSec = tiebreakerSeconds;
            hud.showTitle(players.values(), "<red><bold>绝杀判定！</bold></red>", "<gray>全塔高速掉血中</gray>");
        }
    }

    private int currentRemainingSeconds() {
        int endDouble = normalSeconds + doubleElixirSeconds;
        int endOt2 = endDouble + overtimeSeconds;
        return switch (phase) {
            case NORMAL, DOUBLE_ELIXIR -> endDouble - matchElapsedSec;
            case OVERTIME, TRIPLE_ELIXIR -> endOt2 - matchElapsedSec;
            case TIEBREAKER -> Math.max(0, tiebreakerSeconds - (matchElapsedSec - endOt2));
        };
    }

    private void clampCommanderFlight(Player p) {
        Location loc = p.getLocation();
        var b = activeMap.bounds().box();
        var o = activeMap.origin();
        double minX = o.x() + b.minX(), maxX = o.x() + b.maxX();
        double minZ = o.z() + b.minZ(), maxZ = o.z() + b.maxZ();
        double minY = o.y() + activeMap.bounds().flyMinY();
        double maxY = o.y() + activeMap.bounds().flyMaxY();
        double cx = Math.clamp(loc.getX(), minX, maxX);
        double cy = Math.clamp(loc.getY(), minY, maxY);
        double cz = Math.clamp(loc.getZ(), minZ, maxZ);
        if (Math.abs(cx - loc.getX()) > 0.05 || Math.abs(cy - loc.getY()) > 0.05 || Math.abs(cz - loc.getZ()) > 0.05) {
            p.teleport(new Location(loc.getWorld(), cx, cy, cz, loc.getYaw(), loc.getPitch()));
        }
    }

    private void endMatch(TeamSide winSide, String reason) {
        if (state == GameState.ENDING || state == GameState.RESETTING) return;
        this.state = GameState.ENDING;
        this.winner = winSide;
        this.stateSecondsLeft = endingSeconds;
        previews.clearAll();

        ClashPlayer mvp = players.values().stream()
                .max(Comparator.comparingDouble(ClashPlayer::towerDamageDealt))
                .orElse(null);
        String mvpText = mvp != null
                ? String.format(Locale.ROOT, "<gold>拆塔 MVP:</gold> <white>%s (%.0f 伤害)</white>", mvp.name(), mvp.towerDamageDealt())
                : "";
        hud.showTitle(players.values(),
                winSide.miniMessageTag() + "<bold>" + winSide.displayName() + " 胜利！</bold>",
                "<gray>" + reason + "</gray>");
        hud.broadcast(players.values(), winSide.miniMessageTag() + "═══ " + winSide.displayName() + " 获胜！═══ "
                + "<gray>(" + reason + ")</gray>\n" + mvpText);
    }

    public void enterResetting() {
        state = GameState.RESETTING;
        previews.clearAll();
        visibility.clearAllWithPlugin(plugin);
        if (unitRegistry != null) unitRegistry.clearAll();
        for (ClashTower t : towers.values()) t.cleanup();
        towers.clear();
        destroyedTowerIds.clear();
        hud.removeBossBar(players.values());

        for (ClashPlayer cp : new ArrayList<>(players.values())) {
            Player p = cp.bukkit();
            if (p != null && p.isOnline()) cp.snapshot().restore(p);
        }
        players.clear();
        mapSelector.clear();
        activeMap = null;
        state = GameState.WAITING;
        phase = MatchPhase.NORMAL;
        debugSinglePlayer = false;
    }

    private void syncHotbar(ClashPlayer cp) {
        Player p = cp.bukkit();
        if (p == null || !p.isOnline() || cp.cycle() == null) return;
        for (int s = 0; s < 4; s++) {
            CardDefinition card = cardRegistry.get(cp.cycle().cardAt(s));
            if (card == null) continue;
            RenderMode mode = cp.elixir().canAfford(card.cost()) ? RenderMode.HAND_READY : RenderMode.HAND_NO_ELIXIR;
            p.getInventory().setItem(s, loreRenderer.render(card, mode));
        }
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        pane.setData(DataComponentTypes.ITEM_NAME, MM.deserialize("<dark_gray> </dark_gray>").decoration(TextDecoration.ITALIC, false));
        for (int s = 4; s <= 6; s++) p.getInventory().setItem(s, pane);

        CardDefinition next = cardRegistry.get(cp.cycle().nextCard());
        p.getInventory().setItem(7, next != null ? loreRenderer.render(next, RenderMode.NEXT_PREVIEW) : pane);

        ItemStack tip = new ItemStack(Material.COMPASS);
        tip.setData(DataComponentTypes.ITEM_NAME, MM.deserialize("<aqua>回中线提示</aqua>").decoration(TextDecoration.ITALIC, false));
        p.getInventory().setItem(8, tip);
    }

    private void giveLobbyItems(Player p) {
        p.getInventory().clear();
        ItemStack deckBook = new ItemStack(Material.BOOK);
        deckBook.setData(DataComponentTypes.ITEM_NAME, MM.deserialize("<gold><bold>编辑卡组</bold></gold> <gray>(右键)</gray>").decoration(TextDecoration.ITALIC, false));
        p.getInventory().setItem(0, deckBook);

        ItemStack voteMap = new ItemStack(Material.MAP);
        voteMap.setData(DataComponentTypes.ITEM_NAME, MM.deserialize("<aqua><bold>地图投票</bold></aqua> <gray>(右键)</gray>").decoration(TextDecoration.ITALIC, false));
        p.getInventory().setItem(4, voteMap);
    }

    private int teamCount(TeamSide side) {
        int c = 0;
        for (ClashPlayer cp : players.values()) {
            if (cp.team() == side) c++;
        }
        return c;
    }

    private List<Player> onlineTeamPlayers(TeamSide side) {
        List<Player> list = new ArrayList<>();
        for (ClashPlayer cp : players.values()) {
            if (cp.team() != side) continue;
            Player p = cp.bukkit();
            if (p != null && p.isOnline()) list.add(p);
        }
        return list;
    }

    // ==================== MatchHooks ====================
    @Override
    public ClashPlayer findPlayer(UUID uuid) {
        return players.get(uuid);
    }

    @Override
    public boolean isPlayerActive(UUID uuid) {
        ClashPlayer cp = players.get(uuid);
        return cp != null && cp.bukkit() != null && cp.bukkit().isOnline();
    }

    @Override
    public Collection<ClashTower> towers() {
        return towers.values();
    }

    @Override
    public void onTowerDamaged(UUID attackerOwner, ClashTower tower, boolean destroyed) {
        ClashPlayer owner = findPlayer(attackerOwner);
        if (owner != null) {
            owner.addTowerDamage(destroyed ? tower.maxHp() * 0.05 : 25.0);
        }
        // 副塔被毁唤醒己方国王塔
        if (destroyed) {
            destroyedTowerIds.add(tower.id().toUpperCase());
            TeamSide attackerTeam = tower.team().opposite();
            if (tower.role() == TowerRole.KING) {
                int fullCrowns = (int) activeMap.team(tower.team()).towers().stream()
                        .filter(t -> t.role() == TowerRole.PRINCESS).count() + 1;
                crowns.put(attackerTeam, fullCrowns);
                endMatch(attackerTeam, "摧毁国王主塔");
                return;
            }
            crowns.put(attackerTeam, crowns.get(attackerTeam) + 1);
            for (ClashTower ally : towers.values()) {
                if (ally.team() == tower.team() && ally.role() == TowerRole.KING) {
                    ally.wakeUp();
                }
            }
            hud.broadcast(players.values(), attackerTeam.miniMessageTag() + attackerTeam.displayName()
                    + " 摧毁了 " + tower.id() + "！<gold>(+1 皇冠)</gold>");
            if (phase == MatchPhase.OVERTIME || phase == MatchPhase.TRIPLE_ELIXIR) {
                endMatch(attackerTeam, "加时突然死亡破塔");
            }
        }
    }

    @Override
    public void spawnUnitFromSpec(UUID ownerUuid, TeamSide team, String cardId, UnitSpec spec, Location loc, int lifetimeTicks) {
        World w = loc.getWorld();
        if (w == null) return;
        Entity rawMount = w.spawnEntity(loc, spec.entityType());
        if (!(rawMount instanceof LivingEntity mount)) {
            rawMount.remove();
            return;
        }
        UnitVisualConfigurator.configure(mount, team, spec.scale(), spec.baby(), spec.slimeSize(), spec.equipment(), false);

        LivingEntity passenger = null;
        if (spec.passengerType() != null) {
            Entity rawPass = w.spawnEntity(loc, spec.passengerType());
            if (rawPass instanceof LivingEntity lp) {
                UnitVisualConfigurator.configure(lp, team, Math.max(0.75, spec.scale()), false, 1, spec.passengerEquipment(), true);
                mount.addPassenger(lp);
                passenger = lp;
            } else {
                rawPass.remove();
            }
        }

        ClashUnit unit = new ClashUnit(ownerUuid, team, cardId, spec, mount, passenger, lifetimeTicks);
        unitRegistry.addUnit(unit);
    }
}
