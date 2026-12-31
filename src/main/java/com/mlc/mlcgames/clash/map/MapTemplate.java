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

    public record ModifiersSpec(double elixirMultiplier, boolean allowRiverJump,
                                double princessRange, double kingRange,
                                double princessDamage, int princessIntervalTicks,
                                double kingDamage, int kingIntervalTicks,
                                double princessBaseHp, double kingBaseHp) {
        public ModifiersSpec(double elixirMultiplier, boolean allowRiverJump) {
            this(elixirMultiplier, allowRiverJump, 7.5, 7.0, 90.0, 16, 110.0, 20, 2500.0, 4200.0);
        }

        public ModifiersSpec(double elixirMultiplier, boolean allowRiverJump,
                             double princessRange, double kingRange) {
            this(elixirMultiplier, allowRiverJump, princessRange, kingRange, 90.0, 16, 110.0, 20, 2500.0, 4200.0);
        }

        public ModifiersSpec(double elixirMultiplier, boolean allowRiverJump,
                             double princessRange, double kingRange,
                             double princessDamage, int princessIntervalTicks,
                             double kingDamage, int kingIntervalTicks) {
            this(elixirMultiplier, allowRiverJump, princessRange, kingRange,
                    princessDamage, princessIntervalTicks, kingDamage, kingIntervalTicks, 2500.0, 4200.0);
        }
    }

    public record BoundsSpec(Box3D box, double flyMinY, double flyMaxY) {}

    public record RiverSpec(Axis axis, double center, double halfWidth) {
        public boolean crosses(double a, double b) {
            double min = Math.min(a, b);
            double max = Math.max(a, b);
            // 只要连线穿过河道中线或完整跨越河道带，均视为需要过桥（防止敌人在河边/河内时无视河流）
            return (min < center && max > center)
                    || (min <= center - halfWidth && max >= center + halfWidth);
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

    /**
     * 平移 origin 到新的精确几何中心，并同步重算所有已录入元素的相对坐标，确保世界绝对位置不变。
     */
    public void recenterOrigin(RelPos newOrigin) {
        double dx = this.origin.x() - newOrigin.x();
        double dy = this.origin.y() - newOrigin.y();
        double dz = this.origin.z() - newOrigin.z();
        if (Math.abs(dx) < 1e-9 && Math.abs(dy) < 1e-9 && Math.abs(dz) < 1e-9) return;

        this.origin = newOrigin;
        Box3D ob = bounds.box();
        this.bounds = new BoundsSpec(
                new Box3D(ob.minX() + dx, ob.minY() + dy, ob.minZ() + dz,
                        ob.maxX() + dx, ob.maxY() + dy, ob.maxZ() + dz),
                bounds.flyMinY(), bounds.flyMaxY()
        );
        double riverShift = river.axis() == Axis.Z ? dz : dx;
        this.river = new RiverSpec(river.axis(), river.center() + riverShift, river.halfWidth());
        for (int i = 0; i < bridges.size(); i++) {
            BridgeSpec br = bridges.get(i);
            bridges.set(i, new BridgeSpec(br.id(),
                    br.redEntry().add(dx, dy, dz),
                    br.center().add(dx, dy, dz),
                    br.blueEntry().add(dx, dy, dz)));
        }
        for (int i = 0; i < blockedZones.size(); i++) {
            Box2D b = blockedZones.get(i);
            blockedZones.set(i, new Box2D(b.minX() + dx, b.minZ() + dz, b.maxX() + dx, b.maxZ() + dz, b.topY() + dy));
        }
        for (TeamLayout layout : teams.values()) {
            if (layout.commanderSpawn() != null) {
                SpawnPos sp = layout.commanderSpawn();
                layout.setCommanderSpawn(new SpawnPos(sp.x() + dx, sp.y() + dy, sp.z() + dz, sp.yaw(), sp.pitch()));
            }
            for (DeployZoneSpec zone : layout.deployZones()) {
                for (int i = 0; i < zone.boxes().size(); i++) {
                    Box2D b = zone.boxes().get(i);
                    zone.boxes().set(i, new Box2D(b.minX() + dx, b.minZ() + dz, b.maxX() + dx, b.maxZ() + dz, b.topY() + dy));
                }
            }
            for (int i = 0; i < layout.towers().size(); i++) {
                TowerSpec t = layout.towers().get(i);
                Box3D hb = t.hitbox();
                Box3D sb = t.structureBounds();
                layout.towers().set(i, new TowerSpec(
                        t.id(), t.role(),
                        new Box3D(hb.minX() + dx, hb.minY() + dy, hb.minZ() + dz, hb.maxX() + dx, hb.maxY() + dy, hb.maxZ() + dz),
                        new Box3D(sb.minX() + dx, sb.minY() + dy, sb.minZ() + dz, sb.maxX() + dx, sb.maxY() + dy, sb.maxZ() + dz),
                        t.shootOrigin().add(dx, dy, dz),
                        t.hpDisplay().add(dx, dy, dz)
                ));
            }
        }
    }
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

    /** 创建一个仅更换世界基准 origin（不改动相对坐标）的运行时副本视图，用于抬升副本世界高度。 */
    public MapTemplate copyAtOrigin(RelPos newOrigin) {
        MapTemplate copy = new MapTemplate(id, worldName, newOrigin);
        copy.enabled = this.enabled;
        copy.displayName = this.displayName;
        copy.icon = this.icon;
        copy.matchmaking = this.matchmaking;
        copy.modifiers = this.modifiers;
        copy.bounds = this.bounds;
        copy.river = this.river;
        copy.bridges.addAll(this.bridges);
        copy.blockedZones.addAll(this.blockedZones);
        for (TeamSide side : TeamSide.values()) {
            TeamLayout src = this.teams.get(side);
            TeamLayout dst = copy.teams.get(side);
            dst.setCommanderSpawn(src.commanderSpawn());
            dst.deployZones().addAll(src.deployZones());
            dst.towers().addAll(src.towers());
        }
        return copy;
    }

    public List<TowerSpec> allTowers() {
        List<TowerSpec> all = new ArrayList<>();
        all.addAll(teams.get(TeamSide.RED).towers());
        all.addAll(teams.get(TeamSide.BLUE).towers());
        return all;
    }

    /** 根据该点所在已录入部署区/禁放区/桥梁的顶面 topY 计算世界表面 Y（兜底返回 origin.y）。 */
    public double surfaceWorldYAt(double relX, double relZ) {
        double best = Double.NaN;
        for (TeamLayout layout : teams.values()) {
            for (DeployZoneSpec zone : layout.deployZones()) {
                for (Box2D box : zone.boxes()) {
                    if (box.contains(relX, relZ)) {
                        double y = origin.y() + box.topY();
                        if (Double.isNaN(best) || y > best) best = y;
                    }
                }
            }
        }
        for (Box2D box : blockedZones) {
            if (box.contains(relX, relZ)) {
                double y = origin.y() + box.topY();
                if (Double.isNaN(best) || y > best) best = y;
            }
        }
        return Double.isNaN(best) ? origin.y() : best;
    }
}
