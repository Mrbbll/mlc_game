package com.mlc.mlcgames.clash;

import com.mlc.mlcgames.clash.arena.ClashArena;
import com.mlc.mlcgames.clash.card.CardLoreRenderer;
import com.mlc.mlcgames.clash.card.CardRegistry;
import com.mlc.mlcgames.clash.command.ClashAdminCommand;
import com.mlc.mlcgames.clash.command.ClashCommand;
import com.mlc.mlcgames.clash.command.ClashMapCommand;
import com.mlc.mlcgames.clash.command.ClashWorldCommand;
import com.mlc.mlcgames.clash.deck.CardEditGui;
import com.mlc.mlcgames.clash.deck.DeckBuilderGui;
import com.mlc.mlcgames.clash.deck.DeckStorage;
import com.mlc.mlcgames.clash.listener.CastInputListener;
import com.mlc.mlcgames.clash.listener.DeckGuiListener;
import com.mlc.mlcgames.clash.listener.MapEditorGuiListener;
import com.mlc.mlcgames.clash.listener.MapVoteListener;
import com.mlc.mlcgames.clash.listener.MapWandListener;
import com.mlc.mlcgames.clash.listener.ProtectionListener;
import com.mlc.mlcgames.clash.map.ArenaWorldManager;
import com.mlc.mlcgames.clash.map.MapEditorGui;
import com.mlc.mlcgames.clash.map.MapEditorWand;
import com.mlc.mlcgames.clash.map.MapParticlePreviewer;
import com.mlc.mlcgames.clash.map.MapRegistry;
import com.mlc.mlcgames.clash.packet.CommanderVisibilityInterceptor;
import com.mlc.mlcgames.clash.packet.VirtualPreviewService;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Objects;

/**
 * ClashMC 独立附属模块入口。
 * 对接宿主 Mlcgames 启停、PacketEvents 发包层与 /clash 指令，零侵入宿主其他模块。
 */
public final class ClashModule implements AutoCloseable {
    private final JavaPlugin plugin;
    private final ArenaWorldManager worldManager;
    private final MapRegistry mapRegistry;
    private final MapEditorWand wand;
    private final MapParticlePreviewer previewer;
    private final CardRegistry cardRegistry;
    private final CardLoreRenderer loreRenderer;
    private final DeckStorage deckStorage;
    private final DeckBuilderGui deckGui;
    private final CommanderVisibilityInterceptor visibility;
    private final VirtualPreviewService previews;
    private final ClashArena arena;
    private YamlConfiguration config;

    public ClashModule(JavaPlugin plugin) {
        this.plugin = plugin;
        loadConfig();

        String arenaWorldName = config.getString("arena-world.name", "clash_arenas");
        int platformY = config.getInt("arena-world.platform-y", 63);
        this.worldManager = new ArenaWorldManager(plugin, arenaWorldName, platformY);
        worldManager.setMatchGroundY(config.getInt("arena-world.match-ground-y", 0));
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (config.getBoolean("arena-world.auto-create", true)) {
                try {
                    worldManager.ensureLoaded();
                } catch (RuntimeException e) {
                    plugin.getLogger().log(java.util.logging.Level.SEVERE, "[Clash] 自动加载虚空世界失败", e);
                }
            }
        });

        this.mapRegistry = new MapRegistry(plugin);
        mapRegistry.loadAll();

        this.wand = new MapEditorWand(plugin);
        this.previewer = new MapParticlePreviewer(plugin, worldManager);

        this.cardRegistry = new CardRegistry();
        cardRegistry.load(plugin);

        this.loreRenderer = new CardLoreRenderer(new NamespacedKey(plugin, "clash_card_id"));
        this.deckStorage = new DeckStorage(plugin, cardRegistry);
        deckStorage.load();

        this.deckGui = new DeckBuilderGui(cardRegistry, loreRenderer, deckStorage);
        CardEditGui cardEditGui = new CardEditGui(plugin, cardRegistry);
        cardEditGui.setReturnGui(deckGui);
        deckGui.setCardEditGui(cardEditGui);

        this.visibility = new CommanderVisibilityInterceptor();
        visibility.register();

        this.previews = new VirtualPreviewService();
        previews.load(plugin);

        this.arena = new ClashArena(plugin, worldManager, mapRegistry, cardRegistry,
                loreRenderer, deckStorage, visibility, previews);
        arena.reloadSettings(config);
        arena.startTicker();

        MapEditorGui editorGui = new MapEditorGui(worldManager, mapRegistry, wand, previewer);
        var pm = Bukkit.getPluginManager();
        pm.registerEvents(new CastInputListener(arena, deckGui), plugin);
        pm.registerEvents(new DeckGuiListener(deckGui, cardEditGui), plugin);
        pm.registerEvents(new MapEditorGuiListener(editorGui), plugin);
        pm.registerEvents(new MapVoteListener(arena), plugin);
        pm.registerEvents(new com.mlc.mlcgames.clash.listener.TeamSelectListener(arena), plugin);
        pm.registerEvents(new MapWandListener(wand, mapRegistry), plugin);
        pm.registerEvents(new ProtectionListener(arena, previewer, arenaWorldName), plugin);

        ClashCommand cmd = new ClashCommand(
                this,
                new ClashWorldCommand(worldManager),
                new ClashMapCommand(worldManager, mapRegistry, wand, previewer, editorGui),
                new ClashAdminCommand(this)
        );
        var clashCmd = Objects.requireNonNull(plugin.getCommand("clash"), "plugin.yml 缺少 clash 命令");
        clashCmd.setExecutor(cmd);
        clashCmd.setTabCompleter(cmd);

        plugin.getLogger().info("[Clash] ClashMC 模块已启用（54 卡数据驱动 + 内置虚空世界 + PacketEvents 隐身/预览）。");
    }

    public void reloadAll() {
        loadConfig();
        worldManager.reconfigure(
                config.getString("arena-world.name", "clash_arenas"),
                config.getInt("arena-world.platform-y", 63)
        );
        worldManager.setMatchGroundY(config.getInt("arena-world.match-ground-y", 0));
        mapRegistry.loadAll();
        cardRegistry.load(plugin);
        previews.load(plugin);
        deckStorage.load();
        arena.reloadSettings(config);
    }

    private void loadConfig() {
        File file = new File(plugin.getDataFolder(), "clash/config.yml");
        if (!file.exists()) {
            plugin.saveResource("clash/config.yml", false);
        }
        this.config = YamlConfiguration.loadConfiguration(file);
    }

    public ClashArena arena() { return arena; }
    public MapRegistry mapRegistry() { return mapRegistry; }
    public CardRegistry cardRegistry() { return cardRegistry; }
    public DeckBuilderGui deckGui() { return deckGui; }
    public ArenaWorldManager worldManager() { return worldManager; }

    @Override
    public void close() {
        arena.stopTicker();
        arena.enterResetting();
        previewer.stopAll();
        previews.clearAll();
        visibility.unregister();
        deckStorage.flush();
        plugin.getLogger().info("[Clash] ClashMC 模块已安全卸载并完成全量回滚。");
    }
}
