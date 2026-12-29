package com.mlc.mlcgames.clash.deck;

import com.mlc.mlcgames.clash.card.CardRegistry;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** 按玩家 UUID 持久化存储 8 张自选卡组（clash/decks.yml）。 */
public final class DeckStorage {
    private final JavaPlugin plugin;
    private final CardRegistry cardRegistry;
    private final File file;
    private final Map<UUID, List<String>> cache = new ConcurrentHashMap<>();

    public DeckStorage(JavaPlugin plugin, CardRegistry cardRegistry) {
        this.plugin = plugin;
        this.cardRegistry = cardRegistry;
        this.file = new File(plugin.getDataFolder(), "clash/decks.yml");
    }

    public void load() {
        cache.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (String key : yml.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                List<String> raw = yml.getStringList(key);
                List<String> clean = sanitize(raw);
                if (clean.size() == 8) {
                    cache.put(uuid, clean);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public List<String> getDeck(UUID uuid) {
        List<String> stored = cache.get(uuid);
        if (stored != null) {
            List<String> clean = sanitize(stored);
            if (clean.size() == 8) return clean;
        }
        return DefaultDeckProvider.defaultDeck(cardRegistry);
    }

    public void saveDeck(UUID uuid, List<String> deck) {
        List<String> clean = sanitize(deck);
        if (clean.size() != 8) {
            throw new IllegalArgumentException("卡组必须恰好包含 8 张不同且有效的卡牌。");
        }
        cache.put(uuid, clean);
        flush();
    }

    public synchronized void flush() {
        if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, List<String>> e : cache.entrySet()) {
            yml.set(e.getKey().toString(), e.getValue());
        }
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "[Clash] 保存卡组数据失败", e);
        }
    }

    private List<String> sanitize(List<String> raw) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String id : raw) {
            if (cardRegistry.get(id) != null) set.add(id);
            if (set.size() == 8) break;
        }
        return new ArrayList<>(set);
    }
}
