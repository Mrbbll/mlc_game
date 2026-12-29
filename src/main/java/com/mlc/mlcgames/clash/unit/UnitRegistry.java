package com.mlc.mlcgames.clash.unit;

import com.mlc.mlcgames.clash.state.TeamSide;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 模块内部单位与建筑注册表（带 XZ 空间分桶，无数量上限）。 */
public final class UnitRegistry {
    private final Map<UUID, ClashUnit> units = new ConcurrentHashMap<>();
    private final Map<UUID, BuildingInstance> buildings = new ConcurrentHashMap<>();
    private final SpatialBucketIndex<ClashUnit> unitIndex;
    private final List<Runnable> activeSpellTicks = new ArrayList<>();

    public UnitRegistry(int bucketSize) {
        this.unitIndex = new SpatialBucketIndex<>(bucketSize);
    }

    public void addUnit(ClashUnit unit) {
        units.put(unit.id(), unit);
        Location loc = unit.location();
        unitIndex.update(unit, loc.getX(), loc.getZ());
    }

    public void updateUnitPosition(ClashUnit unit) {
        Location loc = unit.location();
        unitIndex.update(unit, loc.getX(), loc.getZ());
    }

    public void removeUnit(ClashUnit unit) {
        units.remove(unit.id());
        unitIndex.remove(unit);
        unit.removeEntities();
    }

    public Collection<ClashUnit> allUnits() {
        return List.copyOf(units.values());
    }

    public List<ClashUnit> unitsInRadius(double x, double z, double radius, TeamSide matchTeam) {
        List<ClashUnit> raw = unitIndex.queryRadius(x, z, radius);
        List<ClashUnit> out = new ArrayList<>();
        double r2 = radius * radius;
        for (ClashUnit u : raw) {
            if (!u.isAlive()) continue;
            if (matchTeam != null && u.team() != matchTeam) continue;
            Location l = u.location();
            double dx = l.getX() - x;
            double dz = l.getZ() - z;
            if (dx * dx + dz * dz <= r2) out.add(u);
        }
        return out;
    }

    public void addBuilding(BuildingInstance building) {
        buildings.put(building.id(), building);
    }

    public void removeBuilding(BuildingInstance building) {
        buildings.remove(building.id());
        building.remove();
    }

    public Collection<BuildingInstance> allBuildings() {
        return List.copyOf(buildings.values());
    }

    public List<double[]> buildingFootprints() {
        List<double[]> out = new ArrayList<>(buildings.size());
        for (BuildingInstance b : buildings.values()) {
            if (!b.isAlive()) continue;
            out.add(new double[]{b.location().getX(), b.location().getZ(), b.radius()});
        }
        return out;
    }

    public void addSpellEffect(Runnable tickTask) {
        activeSpellTicks.add(tickTask);
    }

    public void runSpellEffects() {
        if (activeSpellTicks.isEmpty()) return;
        List<Runnable> snapshot = new ArrayList<>(activeSpellTicks);
        for (Runnable r : snapshot) r.run();
    }

    public void removeSpellEffect(Runnable tickTask) {
        activeSpellTicks.remove(tickTask);
    }

    public int unitCount() { return units.size(); }
    public int buildingCount() { return buildings.size(); }

    public void clearAll() {
        for (ClashUnit u : List.copyOf(units.values())) u.removeEntities();
        units.clear();
        unitIndex.clear();
        for (BuildingInstance b : List.copyOf(buildings.values())) b.remove();
        buildings.clear();
        activeSpellTicks.clear();
    }
}
