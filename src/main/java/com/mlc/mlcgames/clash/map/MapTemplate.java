package com.mlc.mlcgames.clash.map;

import com.mlc.mlcgames.clash.map.MapGeometry.Axis;
import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapGeometry.SpawnPos;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.TowerRole;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 可变拓扑地图模板（maps/<mapId>.yml），支持 1~N 桥、1~3 副塔 + 1 主塔、跨世界兼容。
 */
public final class MapTemplate {
    public record MatchmakingSpec(int minPlayers, int maxPlayers, int weight) {}

    public record ModifiersSpec(double elixirMultiplier, boolean allowRiverJump) {}

    public record BoundsSpec(Box3D box, double flyMinY, double flyMaxY) {}

    public record RiverSpec(Axis axis, double center, double halfWidth) {
        public boolean crosses(double a, double b) {
            double min = Math.min(a, b);
            double max = Math.max(a, b);
            return min <= center - halfWidth && max >= center + halfWidth;
        }

        public double coord(double x, double z) {
            return axis == Axis.Z ? z : x;
        }
    }

    public record BridgeSpec(String id, RelPos redEntry, RelPos center, RelPos blueEntry) {}

    public record DeployZoneSpec(String id, boolean unlockedByDefault, String unlockedByTower, List<Box2D> boxes) {
        public DeployZoneSpec(String id, boolean unlockedByDefault, String unlockedByTower, List<Box2D> boxes) {
            this.id = id;
            this.unlockedByDefault = unlockedByDefault;
            this.unlockedByTower = unlockedByTower;
            this.boxes = new ArrayList<>(boxes);
        }
    }

    public record TowerSpec(String id, TowerRole role, Box3D hitbox, Box3D structureBounds,
                            RelPos shootOrigin, RelPos hpDisplay) {}

    public static final class TeamLayout {
        private SpawnPos commanderSpawn;
        private final List<DeployZoneSpec> deployZones = new ArrayList<>();
        private final List<TowerSpec> towers = new ArrayList<>();

        public SpawnPos commanderSpawn() { return commanderSpawn; }
        public void setCommanderSpawn(SpawnPos commanderSpawn) { this.commanderSpawn = commanderSpawn; }
        public List<DeployZoneSpec> deployZones() { return deployZones; }
        public List<TowerSpec> towers() { return towers; }
    }

    private final String id;
    private boolean enabled;
    private String displayName;
    private Material icon;
    private String worldName;
    private RelPos origin;
    private MatchmakingSpec matchmaking;
    private ModifiersSpec modifiers;
    private BoundsSpec bounds;
    private RiverSpec river;
    private final List<BridgeSpec> bridges = new ArrayList<>();
    private final List<Box2D> blockedZones = new ArrayList<>();
    private final Map<TeamSide, TeamLayout> teams = new EnumMap<>(TeamSide.class);

    public MapTemplate(String id, String worldName, RelPos origin) {
        this.id = id;
        this.worldName = worldName;
        this.origin = origin;
        this.displayName = id;
        this.icon = Material.GRASS_BLOCK;
        this.matchmaking = new MatchmakingSpec(2, 20, 10);
        this.modifiers = new ModifiersSpec(1.0, true);
        this.bounds = new BoundsSpec(new Box3D(-30, -5, -45, 30, 35, 45), 4, 22);
        this.river = new RiverSpec(Axis.Z, 0.0, 2.5);
        this.teams.put(TeamSide.RED, new TeamLayout());
        this.teams.put(TeamSide.BLUE, new TeamLayout());
    }

    public String id() { return id; }
    public boolean enabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String displayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public Material icon() { return icon; }
    public void setIcon(Material icon) { this.icon = icon; }
    public String worldName() { return worldName; }
    public void setWorldName(String worldName) { this.worldName = worldName; }
    public RelPos origin() { return origin; }
    public void setOrigin(RelPos origin) { this.origin = origin; }
    public MatchmakingSpec matchmaking() { return matchmaking; }
    public void setMatchmaking(MatchmakingSpec matchmaking) { this.matchmaking = matchmaking; }
    public ModifiersSpec modifiers() { return modifiers; }
    public void setModifiers(ModifiersSpec modifiers) { this.modifiers = modifiers; }
    public BoundsSpec bounds() { return bounds; }
    public void setBounds(BoundsSpec bounds) { this.bounds = bounds; }
    public RiverSpec river() { return river; }
    public void setRiver(RiverSpec river) { this.river = river; }
    public List<BridgeSpec> bridges() { return bridges; }
    public List<Box2D> blockedZones() { return blockedZones; }
    public TeamLayout team(TeamSide side) { return teams.get(side); }

    public TowerSpec findTower(String towerId) {
        if (towerId == null) return null;
        for (TeamLayout layout : teams.values()) {
            for (TowerSpec tower : layout.towers()) {
                if (tower.id().equalsIgnoreCase(towerId)) return tower;
            }
        }
        return null;
    }

    public List<TowerSpec> allTowers() {
        List<TowerSpec> all = new ArrayList<>();
        all.addAll(teams.get(TeamSide.RED).towers());
        all.addAll(teams.get(TeamSide.BLUE).towers());
        return all;
    }
}
