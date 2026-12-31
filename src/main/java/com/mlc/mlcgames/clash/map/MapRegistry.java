package com.mlc.mlcgames.clash.map;

import com.mlc.mlcgames.clash.map.MapGeometry.Axis;
import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapGeometry.SpawnPos;
import com.mlc.mlcgames.clash.map.MapTemplate.BoundsSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.BridgeSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.DeployZoneSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.MatchmakingSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.ModifiersSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.RiverSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.TeamLayout;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.TowerRole;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/** 地图模板加载、保存与注册表（maps/<mapId>.yml）。 */
public final class MapRegistry {
    private final JavaPlugin plugin;
    private final File mapsDir;
    private final Map<String, MapTemplate> templates = new LinkedHashMap<>();

    public MapRegistry(JavaPlugin plugin) {
        this.plugin = plugin;
        this.mapsDir = new File(plugin.getDataFolder(), "clash/maps");
    }

    public void loadAll() {
        templates.clear();
        if (!mapsDir.exists()) {
            mapsDir.mkdirs();
        }
        File[] files = mapsDir.listFiles((dir, name) -> name.endsWith(".yml") || name.endsWith(".yaml"));
        if (files == null) return;
        for (File file : files) {
            try {
                MapTemplate tpl = loadFile(file);
                if (tpl != null) {
                    templates.put(tpl.id().toLowerCase(), tpl);
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "[Clash] 加载地图失败: " + file.getName(), e);
            }
        }
        plugin.getLogger().info("[Clash] 已加载地图模板数量: " + templates.size());
    }

    public Collection<MapTemplate> all() {
        return Collections.unmodifiableCollection(templates.values());
    }

    public List<MapTemplate> enabledMapsFor(int playerCount) {
        List<MapTemplate> result = new ArrayList<>();
        for (MapTemplate map : templates.values()) {
            if (!map.enabled()) continue;
            if (playerCount >= map.matchmaking().minPlayers() && playerCount <= map.matchmaking().maxPlayers()) {
                result.add(map);
            }
        }
        return result;
    }

    public List<MapTemplate> enabledMaps() {
        List<MapTemplate> result = new ArrayList<>();
        for (MapTemplate map : templates.values()) {
            if (map.enabled()) result.add(map);
        }
        return result;
    }

    public MapTemplate get(String id) {
        return id == null ? null : templates.get(id.toLowerCase());
    }

    public void registerAndSave(MapTemplate template) {
        templates.put(template.id().toLowerCase(), template);
        save(template);
    }

    public boolean delete(String id) {
        if (id == null) return false;
        MapTemplate removed = templates.remove(id.toLowerCase());
        File file = new File(mapsDir, id.toLowerCase() + ".yml");
        boolean fileDeleted = file.exists() && file.delete();
        if (removed != null && !fileDeleted) {
            File exact = new File(mapsDir, removed.id() + ".yml");
            if (exact.exists()) fileDeleted = exact.delete();
        }
        return removed != null || fileDeleted;
    }

    public void save(MapTemplate tpl) {
        if (!mapsDir.exists()) mapsDir.mkdirs();
        File file = new File(mapsDir, tpl.id() + ".yml");
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("id", tpl.id());
        yml.set("enabled", tpl.enabled());
        yml.set("display-name", tpl.displayName());
        yml.set("icon", tpl.icon().name());
        yml.set("world", tpl.worldName());
        writeRelPos(yml.createSection("origin"), tpl.origin());

        yml.set("matchmaking.min-players", tpl.matchmaking().minPlayers());
        yml.set("matchmaking.max-players", tpl.matchmaking().maxPlayers());
        yml.set("matchmaking.weight", tpl.matchmaking().weight());

        yml.set("modifiers.elixir-multiplier", tpl.modifiers().elixirMultiplier());
        yml.set("modifiers.allow-river-jump", tpl.modifiers().allowRiverJump());
        yml.set("modifiers.princess-range", tpl.modifiers().princessRange());
        yml.set("modifiers.king-range", tpl.modifiers().kingRange());
        yml.set("modifiers.princess-damage", tpl.modifiers().princessDamage());
        yml.set("modifiers.princess-interval-ticks", tpl.modifiers().princessIntervalTicks());
        yml.set("modifiers.king-damage", tpl.modifiers().kingDamage());
        yml.set("modifiers.king-interval-ticks", tpl.modifiers().kingIntervalTicks());
        yml.set("modifiers.princess-base-hp", tpl.modifiers().princessBaseHp());
        yml.set("modifiers.king-base-hp", tpl.modifiers().kingBaseHp());

        Box3D b = tpl.bounds().box();
        writeRelPos(yml.createSection("bounds.min"), new RelPos(b.minX(), b.minY(), b.minZ()));
        writeRelPos(yml.createSection("bounds.max"), new RelPos(b.maxX(), b.maxY(), b.maxZ()));
        yml.set("bounds.fly-min-y", tpl.bounds().flyMinY());
        yml.set("bounds.fly-max-y", tpl.bounds().flyMaxY());

        yml.set("river.axis", tpl.river().axis().name());
        yml.set("river.center", tpl.river().center());
        yml.set("river.half-width", tpl.river().halfWidth());

        List<Map<String, Object>> bridgeList = new ArrayList<>();
        for (BridgeSpec br : tpl.bridges()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", br.id());
            m.put("red-entry", posMap(br.redEntry()));
            m.put("center", posMap(br.center()));
            m.put("blue-entry", posMap(br.blueEntry()));
            bridgeList.add(m);
        }
        yml.set("bridges", bridgeList);

        List<Map<String, Object>> blockList = new ArrayList<>();
        for (Box2D box : tpl.blockedZones()) {
            blockList.add(box2Map(box));
        }
        yml.set("blocked-zones", blockList);

        for (TeamSide side : TeamSide.values()) {
            TeamLayout layout = tpl.team(side);
            String prefix = "teams." + side.name();
            if (layout.commanderSpawn() != null) {
                SpawnPos sp = layout.commanderSpawn();
                ConfigurationSection s = yml.createSection(prefix + ".commander-spawn");
                s.set("x", sp.x());
                s.set("y", sp.y());
                s.set("z", sp.z());
                s.set("yaw", sp.yaw());
                s.set("pitch", sp.pitch());
            }
            List<Map<String, Object>> zoneList = new ArrayList<>();
            for (DeployZoneSpec z : layout.deployZones()) {
                Map<String, Object> zm = new LinkedHashMap<>();
                zm.put("id", z.id());
                zm.put("unlocked-by-default", z.unlockedByDefault());
                if (z.unlockedByTower() != null && !z.unlockedByTower().isBlank()) {
                    zm.put("unlocked-by-tower", z.unlockedByTower());
                }
                List<Map<String, Object>> boxes = new ArrayList<>();
                for (Box2D zb : z.boxes()) boxes.add(box2Map(zb));
                zm.put("boxes", boxes);
                zoneList.add(zm);
            }
            yml.set(prefix + ".deploy-zones", zoneList);

            List<Map<String, Object>> towerList = new ArrayList<>();
            for (TowerSpec t : layout.towers()) {
                Map<String, Object> tm = new LinkedHashMap<>();
                tm.put("id", t.id());
                tm.put("role", t.role().name());
                tm.put("hitbox", box3Map(t.hitbox()));
                tm.put("structure-bounds", box3Map(t.structureBounds()));
                tm.put("shoot-origin", posMap(t.shootOrigin()));
                tm.put("hp-display", posMap(t.hpDisplay()));
                towerList.add(tm);
            }
            yml.set(prefix + ".towers", towerList);
        }

        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "[Clash] 保存地图失败: " + file.getName(), e);
        }
    }

    private MapTemplate loadFile(File file) {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        String id = yml.getString("id", file.getName().replaceAll("\\.ya?ml$", ""));
        String worldName = yml.getString("world", "clash_arenas");
        RelPos origin = readRelPos(yml.getConfigurationSection("origin"), new RelPos(0, 64, 0));
        MapTemplate tpl = new MapTemplate(id, worldName, origin);
        tpl.setEnabled(yml.getBoolean("enabled", false));
        tpl.setDisplayName(yml.getString("display-name", id));
        Material icon = Material.matchMaterial(yml.getString("icon", "GRASS_BLOCK"));
        if (icon != null && !icon.isAir()) tpl.setIcon(icon);

        tpl.setMatchmaking(new MatchmakingSpec(
                yml.getInt("matchmaking.min-players", 2),
                yml.getInt("matchmaking.max-players", 20),
                Math.max(1, yml.getInt("matchmaking.weight", 10))
        ));
        tpl.setModifiers(new ModifiersSpec(
                yml.getDouble("modifiers.elixir-multiplier", 1.0),
                yml.getBoolean("modifiers.allow-river-jump", true),
                yml.getDouble("modifiers.princess-range", 7.5),
                yml.getDouble("modifiers.king-range", 7.0),
                yml.getDouble("modifiers.princess-damage", 90.0),
                yml.getInt("modifiers.princess-interval-ticks", 16),
                yml.getDouble("modifiers.king-damage", 110.0),
                yml.getInt("modifiers.king-interval-ticks", 20),
                yml.getDouble("modifiers.princess-base-hp", 2500.0),
                yml.getDouble("modifiers.king-base-hp", 4200.0)
        ));

        RelPos bMin = readRelPos(yml.getConfigurationSection("bounds.min"), new RelPos(-30, -5, -45));
        RelPos bMax = readRelPos(yml.getConfigurationSection("bounds.max"), new RelPos(30, 35, 45));
        tpl.setBounds(new BoundsSpec(
                new Box3D(bMin.x(), bMin.y(), bMin.z(), bMax.x(), bMax.y(), bMax.z()),
                yml.getDouble("bounds.fly-min-y", 4),
                yml.getDouble("bounds.fly-max-y", 22)
        ));
        tpl.setRiver(new RiverSpec(
                Axis.parse(yml.getString("river.axis", "Z")),
                yml.getDouble("river.center", 0.0),
                yml.getDouble("river.half-width", 2.5)
        ));

        for (Map<?, ?> bm : yml.getMapList("bridges")) {
            String bid = String.valueOf(bm.get("id"));
            tpl.bridges().add(new BridgeSpec(
                    bid,
                    mapToPos(bm.get("red-entry")),
                    mapToPos(bm.get("center")),
                    mapToPos(bm.get("blue-entry"))
            ));
        }
        for (Map<?, ?> zm : yml.getMapList("blocked-zones")) {
            tpl.blockedZones().add(mapToBox2(zm));
        }
        for (TeamSide side : TeamSide.values()) {
            TeamLayout layout = tpl.team(side);
            String prefix = "teams." + side.name();
            ConfigurationSection sp = yml.getConfigurationSection(prefix + ".commander-spawn");
            if (sp != null) {
                layout.setCommanderSpawn(new SpawnPos(
                        sp.getDouble("x"), sp.getDouble("y"), sp.getDouble("z"),
                        (float) sp.getDouble("yaw"), (float) sp.getDouble("pitch")
                ));
            }
            for (Map<?, ?> zm : yml.getMapList(prefix + ".deploy-zones")) {
                String zid = String.valueOf(zm.get("id"));
                boolean byDefault = Boolean.TRUE.equals(zm.get("unlocked-by-default"));
                Object ubt = zm.get("unlocked-by-tower");
                String unlockTower = ubt == null ? null : String.valueOf(ubt);
                List<Box2D> boxes = new ArrayList<>();
                Object rawBoxes = zm.get("boxes");
                if (rawBoxes instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof Map<?, ?> bm) boxes.add(mapToBox2(bm));
                    }
                }
                layout.deployZones().add(new DeployZoneSpec(zid, byDefault, unlockTower, boxes));
            }
            for (Map<?, ?> tm : yml.getMapList(prefix + ".towers")) {
                String tid = String.valueOf(tm.get("id"));
                TowerRole role = TowerRole.parse(String.valueOf(tm.get("role")));
                if (role == null) role = TowerRole.PRINCESS;
                Box3D hitbox = mapToBox3((Map<?, ?>) tm.get("hitbox"));
                Box3D structure = tm.containsKey("structure-bounds")
                        ? mapToBox3((Map<?, ?>) tm.get("structure-bounds")) : hitbox;
                RelPos shoot = tm.containsKey("shoot-origin")
                        ? mapToPos(tm.get("shoot-origin")) : new RelPos(hitbox.center().x(), hitbox.maxY() + 0.2, hitbox.center().z());
                RelPos hpDisp = tm.containsKey("hp-display")
                        ? mapToPos(tm.get("hp-display")) : new RelPos(shoot.x(), shoot.y() + 2.0, shoot.z());
                layout.towers().add(new TowerSpec(tid, role, hitbox, structure, shoot, hpDisp));
            }
        }
        return tpl;
    }

    private static void writeRelPos(ConfigurationSection s, RelPos p) {
        s.set("x", p.x());
        s.set("y", p.y());
        s.set("z", p.z());
    }

    private static RelPos readRelPos(ConfigurationSection s, RelPos def) {
        if (s == null) return def;
        return new RelPos(s.getDouble("x", def.x()), s.getDouble("y", def.y()), s.getDouble("z", def.z()));
    }

    private static Map<String, Object> posMap(RelPos p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("x", p.x());
        m.put("y", p.y());
        m.put("z", p.z());
        return m;
    }

    private static RelPos mapToPos(Object raw) {
        if (!(raw instanceof Map<?, ?> m)) return new RelPos(0, 0, 0);
        return new RelPos(num(m.get("x")), num(m.get("y")), num(m.get("z")));
    }

    private static Map<String, Object> box2Map(Box2D b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("min-x", b.minX());
        m.put("min-z", b.minZ());
        m.put("max-x", b.maxX());
        m.put("max-z", b.maxZ());
        m.put("top-y", b.topY());
        return m;
    }

    private static Box2D mapToBox2(Map<?, ?> m) {
        double topY = m.containsKey("top-y") ? num(m.get("top-y")) : 0.0;
        return new Box2D(num(m.get("min-x")), num(m.get("min-z")), num(m.get("max-x")), num(m.get("max-z")), topY);
    }

    private static Map<String, Object> box3Map(Box3D b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("min-x", b.minX());
        m.put("min-y", b.minY());
        m.put("min-z", b.minZ());
        m.put("max-x", b.maxX());
        m.put("max-y", b.maxY());
        m.put("max-z", b.maxZ());
        return m;
    }

    private static Box3D mapToBox3(Map<?, ?> m) {
        if (m == null) return new Box3D(0, 0, 0, 1, 1, 1);
        return new Box3D(num(m.get("min-x")), num(m.get("min-y")), num(m.get("min-z")),
                num(m.get("max-x")), num(m.get("max-y")), num(m.get("max-z")));
    }

    private static double num(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o == null) return 0.0;
        return Double.parseDouble(String.valueOf(o));
    }
}
