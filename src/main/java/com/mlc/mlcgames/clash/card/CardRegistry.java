package com.mlc.mlcgames.clash.card;

import com.mlc.mlcgames.clash.card.CardDefinition.BlockPartSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.BuildingSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.EquipmentSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.SpellSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.TraitSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.UnitSpec;
import com.mlc.mlcgames.clash.card.CardEnums.CardCategory;
import com.mlc.mlcgames.clash.card.CardEnums.MoveLayer;
import com.mlc.mlcgames.clash.card.CardEnums.SpellKind;
import com.mlc.mlcgames.clash.card.CardEnums.TargetFilter;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** 读取 cards.yml 并管理全部 44 张卡定义与内部衍生单位。 */
public final class CardRegistry {
    private final Map<String, CardDefinition> cards = new LinkedHashMap<>();
    private final List<CardDefinition> sortedCards = new ArrayList<>();
    private final Map<String, UnitSpec> internalUnits = new LinkedHashMap<>();
    private final Map<String, String> internalUnitNames = new LinkedHashMap<>();

    public void load(JavaPlugin plugin) {
        File target = new File(plugin.getDataFolder(), "clash/cards.yml");
        if (!target.exists()) {
            plugin.saveResource("clash/cards.yml", false);
        } else {
            // 自动合并新版本新增的卡牌与内部衍生单位，保留管理员已通过 Shift+左键 修改过的旧卡数值
            try (InputStream bundled = plugin.getResource("clash/cards.yml")) {
                if (bundled != null) {
                    YamlConfiguration existing = YamlConfiguration.loadConfiguration(target);
                    YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                            new InputStreamReader(bundled, StandardCharsets.UTF_8));
                    int added = 0;
                    for (String root : List.of("cards", "internal-units")) {
                        ConfigurationSection dSec = defaults.getConfigurationSection(root);
                        if (dSec == null) continue;
                        for (String key : dSec.getKeys(false)) {
                            if (!existing.contains(root + "." + key)) {
                                existing.set(root + "." + key, dSec.get(key));
                                added++;
                            }
                        }
                    }
                    if (added > 0) {
                        existing.save(target);
                        plugin.getLogger().info("[Clash] 已自动向 clash/cards.yml 补充 " + added + " 项新增卡牌/衍生单位（旧卡数值已保留）");
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[Clash] 自动合并 cards.yml 新卡牌失败", e);
            }
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(target);
        loadFromYaml(yml, plugin.getLogger());
    }

    /** 实时修改单张卡牌的某个数值字段，持久化写回 clash/cards.yml 并热重载内存。 */
    public synchronized void updateCardValue(JavaPlugin plugin, String cardId, String subPath, Object value) {
        updateYamlValue(plugin, "cards." + cardId + "." + subPath, value);
    }

    /** 实时修改 cards.yml 中任意完整路径字段（支持 cards.* 与 internal-units.*），持久化并热重载。 */
    public synchronized void updateYamlValue(JavaPlugin plugin, String fullPath, Object value) {
        File target = new File(plugin.getDataFolder(), "clash/cards.yml");
        if (!target.exists()) {
            plugin.saveResource("clash/cards.yml", false);
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(target);
        yml.set(fullPath, value);
        try {
            yml.save(target);
        } catch (java.io.IOException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "[Clash] 保存卡牌数值失败: " + fullPath, e);
            return;
        }
        loadFromYaml(yml, null);
    }

    /** 实时修改卡牌 traits 列表中指定 type 的某个字段（例如造兵建筑 SPAWNER 的 count / interval），持久化并热重载。 */
    @SuppressWarnings("unchecked")
    public synchronized void updateTraitValue(JavaPlugin plugin, String cardId, String sectionKey,
                                              String traitType, String fieldKey, Object value) {
        File target = new File(plugin.getDataFolder(), "clash/cards.yml");
        if (!target.exists()) {
            plugin.saveResource("clash/cards.yml", false);
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(target);
        String listPath = "cards." + cardId + "." + sectionKey + ".traits";
        List<Map<?, ?>> rawList = yml.getMapList(listPath);
        List<Map<String, Object>> updated = new ArrayList<>();
        boolean found = false;
        for (Map<?, ?> raw : rawList) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : raw.entrySet()) {
                copy.put(String.valueOf(e.getKey()), e.getValue());
            }
            if (!found && traitType.equalsIgnoreCase(String.valueOf(copy.get("type")))) {
                copy.put(fieldKey, value);
                found = true;
            }
            updated.add(copy);
        }
        if (!found) return;
        yml.set(listPath, updated);
        try {
            yml.save(target);
        } catch (java.io.IOException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "[Clash] 保存卡牌 trait 数值失败: " + cardId, e);
            return;
        }
        loadFromYaml(yml, null);
    }

    public void loadFromResource(InputStream stream, Logger logger) {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
        loadFromYaml(yml, logger);
    }

    public void loadFromYaml(YamlConfiguration yml, Logger logger) {
        cards.clear();
        sortedCards.clear();
        internalUnits.clear();
        internalUnitNames.clear();

        Set<Material> usedIcons = new HashSet<>();
        ConfigurationSection sec = yml.getConfigurationSection("cards");
        if (sec != null) {
            for (String id : sec.getKeys(false)) {
                ConfigurationSection c = sec.getConfigurationSection(id);
                if (c == null) continue;
                String name = c.getString("name", id);
                CardCategory cat = CardCategory.valueOf(c.getString("category", "UNIT").toUpperCase());
                int cost = Math.max(1, c.getInt("cost", 3));
                String iconRaw = c.getString("icon", "STONE");
                Material icon = Material.matchMaterial(iconRaw);
                if (icon == null || icon.isAir()) {
                    throw new IllegalStateException("卡牌 [" + id + "] 图标材质无效: " + iconRaw);
                }
                if (!usedIcons.add(icon)) {
                    logger.warning("[Clash] 卡牌 [" + id + "] 图标重复: " + icon.name());
                }

                UnitSpec unit = null;
                BuildingSpec building = null;
                SpellSpec spell = null;
                String note = "";

                if (cat == CardCategory.UNIT && c.isConfigurationSection("unit")) {
                    ConfigurationSection us = c.getConfigurationSection("unit");
                    unit = parseUnit(us);
                    note = us.getString("note", "");
                } else if (cat == CardCategory.BUILDING && c.isConfigurationSection("building")) {
                    ConfigurationSection bs = c.getConfigurationSection("building");
                    building = parseBuilding(bs);
                    note = bs.getString("note", "");
                } else if (cat == CardCategory.SPELL && c.isConfigurationSection("spell")) {
                    ConfigurationSection ss = c.getConfigurationSection("spell");
                    spell = parseSpell(ss);
                    note = ss.getString("note", "");
                }

                CardDefinition def = new CardDefinition(id, name, cat, cost, icon, unit, building, spell, note);
                cards.put(id, def);
            }
        }

        sortedCards.addAll(cards.values());
        sortedCards.sort(Comparator.comparingInt(CardDefinition::cost)
                .thenComparing(d -> d.category().ordinal())
                .thenComparing(CardDefinition::id));

        ConfigurationSection internal = yml.getConfigurationSection("internal-units");
        if (internal != null) {
            for (String uid : internal.getKeys(false)) {
                ConfigurationSection us = internal.getConfigurationSection(uid);
                if (us == null) continue;
                internalUnits.put(uid, parseUnit(us));
                internalUnitNames.put(uid, us.getString("name", uid));
            }
        }

        if (logger != null) {
            logger.info("[Clash] 已加载卡牌: " + cards.size() + " 张（内部衍生单位 " + internalUnits.size() + " 个）");
        }
    }

    public CardDefinition get(String id) {
        return id == null ? null : cards.get(id);
    }

    public Collection<CardDefinition> all() {
        return Collections.unmodifiableCollection(cards.values());
    }

    public List<CardDefinition> sorted() {
        return Collections.unmodifiableList(sortedCards);
    }

    public List<CardDefinition> filtered(CardCategory category) {
        if (category == null) return sorted();
        List<CardDefinition> list = new ArrayList<>();
        for (CardDefinition d : sortedCards) {
            if (d.category() == category) list.add(d);
        }
        return list;
    }

    public UnitSpec internalUnit(String id) {
        return id == null ? null : internalUnits.get(id);
    }

    public String internalUnitName(String id) {
        return id == null ? "" : internalUnitNames.getOrDefault(id, id);
    }

    private static UnitSpec parseUnit(ConfigurationSection s) {
        EntityType type = parseEntity(s.getString("entity", "ZOMBIE"));
        EntityType passenger = s.contains("passenger") ? parseEntity(s.getString("passenger")) : null;
        return new UnitSpec(
                type,
                passenger,
                s.getBoolean("baby", false),
                s.getInt("size", 1),
                Math.max(1, s.getInt("count", 1)),
                s.getDouble("scale", 1.0),
                s.getDouble("hp", 100.0),
                s.getDouble("damage", 50.0),
                s.getDouble("attack-interval", 1.0),
                s.getDouble("range", 1.5),
                s.getDouble("move-speed", 2.8),
                MoveLayer.valueOf(s.getString("layer", "GROUND").toUpperCase()),
                TargetFilter.valueOf(s.getString("target", "GROUND_ONLY").toUpperCase()),
                s.getDouble("splash-radius", 0.0),
                s.getString("projectile", null),
                parseEquipment(s.getConfigurationSection("equipment")),
                parseEquipment(s.getConfigurationSection("passenger-equipment")),
                parseTraits(s.getMapList("traits"))
        );
    }

    private static BuildingSpec parseBuilding(ConfigurationSection s) {
        String coreRaw = s.getString("core-entity", "NONE");
        EntityType core = ("NONE".equalsIgnoreCase(coreRaw) || coreRaw.isBlank()) ? null : parseEntity(coreRaw);
        List<BlockPartSpec> parts = new ArrayList<>();
        for (Map<?, ?> m : s.getMapList("base-blocks")) {
            parts.add(new BlockPartSpec(
                    num(m.get("dx"), 0), num(m.get("dy"), 0), num(m.get("dz"), 0),
                    String.valueOf(m.get("material")),
                    (float) num(m.get("sx"), 1.0), (float) num(m.get("sy"), 1.0), (float) num(m.get("sz"), 1.0)
            ));
        }
        return new BuildingSpec(
                core,
                s.getDouble("core-scale", 1.0),
                s.getDouble("core-offset-y", 1.2),
                s.getDouble("hp", 800.0),
                s.getDouble("lifetime", 30.0),
                s.getDouble("damage", 0.0),
                s.getDouble("attack-interval", 0.0),
                s.getDouble("range", 0.0),
                TargetFilter.valueOf(s.getString("target", "GROUND_ONLY").toUpperCase()),
                s.getDouble("radius", 1.2),
                s.getDouble("splash-radius", 0.0),
                s.getString("projectile", null),
                parts,
                parseTraits(s.getMapList("traits"))
        );
    }

    private static SpellSpec parseSpell(ConfigurationSection s) {
        Particle particle = parseParticle(s.getString("particle", "CRIT"));
        Sound sound = parseSound(s.getString("sound", "ENTITY_EXPERIENCE_ORB_PICKUP"));
        return new SpellSpec(
                SpellKind.valueOf(s.getString("kind", "INSTANT_CIRCLE").toUpperCase()),
                s.getDouble("flight-seconds", 0.0),
                s.getDouble("duration", 0.0),
                s.getDouble("radius", 2.5),
                s.getDouble("width", 3.0),
                s.getDouble("length", 8.0),
                s.getDouble("speed", 9.0),
                Math.max(1, s.getInt("waves", 1)),
                Math.max(1, s.getInt("wave-gap-ticks", 4)),
                Math.max(1, s.getInt("ticks", 1)),
                Math.max(1, s.getInt("targets", 3)),
                s.getDouble("damage", 0.0),
                s.getDouble("tower-damage", 0.0),
                s.getDouble("building-multiplier", 1.0),
                s.getBoolean("ground-only", false),
                s.getDouble("stun-seconds", 0.0),
                s.getDouble("freeze-seconds", 0.0),
                s.getDouble("slow-seconds", 0.0),
                s.getDouble("slow-ratio", 0.0),
                s.getDouble("knockback", 0.0),
                s.getDouble("pull-strength", 0.0),
                s.getDouble("ally-rage-boost", 0.0),
                particle,
                sound,
                s.contains("visual-item") ? Material.matchMaterial(s.getString("visual-item", "")) : null,
                s.getDouble("visual-scale", 2.0),
                s.contains("roll-block") ? Material.matchMaterial(s.getString("roll-block", "")) : null,
                s.getBoolean("lightning", false),
                s.getString("summon-unit-id", null),
                Math.max(0, s.getInt("summon-count", 0))
        );
    }

    private static EquipmentSpec parseEquipment(ConfigurationSection s) {
        if (s == null) return EquipmentSpec.EMPTY;
        return new EquipmentSpec(
                s.getString("helmet", null),
                s.getString("chest", null),
                s.getString("legs", null),
                s.getString("boots", null),
                s.getString("main-hand", null),
                s.getString("off-hand", null),
                s.getBoolean("glint-main-hand", false)
        );
    }

    private static List<TraitSpec> parseTraits(List<Map<?, ?>> list) {
        List<TraitSpec> out = new ArrayList<>();
        for (Map<?, ?> raw : list) {
            String type = String.valueOf(raw.get("type"));
            Map<String, Object> params = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : raw.entrySet()) {
                params.put(String.valueOf(e.getKey()), e.getValue());
            }
            out.add(new TraitSpec(type, params));
        }
        return out;
    }

    private static EntityType parseEntity(String name) {
        if (name == null) return EntityType.ZOMBIE;
        try { return EntityType.valueOf(name.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { return EntityType.ZOMBIE; }
    }

    private static Particle parseParticle(String name) {
        if (name == null) return Particle.CRIT;
        try { return Particle.valueOf(name.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { return Particle.CRIT; }
    }

    private static Sound parseSound(String name) {
        if (name == null) return Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
        String keyStr = name.trim().toLowerCase().replace('_', '.');
        Sound byRegistry = Registry.SOUNDS.get(NamespacedKey.minecraft(keyStr));
        if (byRegistry != null) return byRegistry;
        // 兼容常见旧式常量名回退映射
        return switch (name.trim().toUpperCase()) {
            case "ENTITY_LIGHTNING_BOLT_THUNDER" -> Sound.ENTITY_LIGHTNING_BOLT_THUNDER;
            case "ENTITY_LIGHTNING_BOLT_IMPACT" -> Sound.ENTITY_LIGHTNING_BOLT_IMPACT;
            case "ENTITY_SNOWBALL_THROW" -> Sound.ENTITY_SNOWBALL_THROW;
            case "BLOCK_WOOD_BREAK" -> Sound.BLOCK_WOOD_BREAK;
            case "ENTITY_ENDER_DRAGON_SHOOT" -> Sound.ENTITY_ENDER_DRAGON_SHOOT;
            case "ENTITY_ARROW_SHOOT" -> Sound.ENTITY_ARROW_SHOOT;
            case "ENTITY_WIND_CHARGE_WIND_BURST" -> Sound.ENTITY_WIND_CHARGE_WIND_BURST;
            case "BLOCK_POINTED_DRIPSTONE_LAND" -> Sound.BLOCK_POINTED_DRIPSTONE_LAND;
            case "ENTITY_GENERIC_EXPLODE" -> Sound.ENTITY_GENERIC_EXPLODE;
            case "ENTITY_SPLASH_POTION_BREAK" -> Sound.ENTITY_SPLASH_POTION_BREAK;
            case "BLOCK_POWDER_SNOW_BREAK" -> Sound.BLOCK_POWDER_SNOW_BREAK;
            case "ENTITY_FIREWORK_ROCKET_LARGE_BLAST" -> Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST;
            default -> Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
        };
    }

    private static double num(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        if (o == null) return def;
        try { return Double.parseDouble(String.valueOf(o)); }
        catch (NumberFormatException e) { return def; }
    }
}
