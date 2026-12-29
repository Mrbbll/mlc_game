package com.mlc.mlcgames.clash.map;

import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapTemplate.BridgeSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.DeployZoneSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.state.TeamSide;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 区域判定器（「包含区 Include - 排除区 Exclude」）。
 * 所有主防御塔 hitbox 自动并入禁放区，管理员无需重复录入。
 */
public final class ZoneEvaluator {
    private final MapTemplate map;

    public ZoneEvaluator(MapTemplate map) {
        this.map = map;
    }

    /** 检查相对坐标是否在合法部署区内（已解锁 deploy-zone 且不在 blocked-zone 或主塔 hitbox 内）。 */
    public boolean canDeploy(TeamSide side, double relX, double relZ, Set<String> destroyedTowerIds) {
        if (isBlocked(relX, relZ)) return false;
        return isInUnlockedDeployZone(side, relX, relZ, destroyedTowerIds);
    }

    public boolean canDeploy(TeamSide side, double relX, double relZ, double margin, Set<String> destroyedTowerIds) {
        if (isBlocked(relX, relZ, margin)) return false;
        return isInUnlockedDeployZone(side, relX, relZ, destroyedTowerIds);
    }

    public boolean isInUnlockedDeployZone(TeamSide side, double relX, double relZ, Set<String> destroyedTowerIds) {
        List<DeployZoneSpec> zones = map.team(side).deployZones();
        for (DeployZoneSpec zone : zones) {
            boolean unlocked = zone.unlockedByDefault()
                    || (zone.unlockedByTower() != null && destroyedTowerIds.contains(zone.unlockedByTower().toUpperCase()));
            if (!unlocked) continue;
            for (Box2D box : zone.boxes()) {
                if (box.contains(relX, relZ)) return true;
            }
        }
        return false;
    }

    public boolean isBlocked(double relX, double relZ) {
        return isBlocked(relX, relZ, 0.0);
    }

    public boolean isBlocked(double relX, double relZ, double margin) {
        for (Box2D block : map.blockedZones()) {
            if (block.contains(relX, relZ, margin)) return true;
        }
        // 自动并入全部主防御塔 hitbox（无论存活或已毁废墟均禁放）
        for (TowerSpec tower : map.allTowers()) {
            if (tower.hitbox().containsXZ(relX, relZ, margin)) return true;
        }
        return false;
    }

    /** 检查落点是否接近任意桥面中心通道（防止建筑堵死主通道）。 */
    public boolean blocksBridgeCenter(double relX, double relZ, double radius) {
        for (BridgeSpec bridge : map.bridges()) {
            double dx = relX - bridge.center().x();
            double dz = relZ - bridge.center().z();
            double dist = Math.hypot(dx, dz);
            if (dist < radius + 1.5) return true;
        }
        return false;
    }

    /** 检查两相对位置是否跨越河道。 */
    public boolean crossesRiver(RelPos from, RelPos to) {
        double a = map.river().coord(from.x(), from.z());
        double b = map.river().coord(to.x(), to.z());
        return map.river().crosses(a, b);
    }

    /** 判断某相对坐标是否在河道范围内。 */
    public boolean isInRiver(double relX, double relZ) {
        double c = map.river().coord(relX, relZ);
        return Math.abs(c - map.river().center()) <= map.river().halfWidth();
    }

    /** 选取从 from 到 to 经过桥面总路程最短的一座桥。 */
    public BridgeSpec bestBridge(RelPos from, RelPos to) {
        BridgeSpec best = null;
        double bestLen = Double.MAX_VALUE;
        for (BridgeSpec bridge : map.bridges()) {
            double d = from.distanceXZ(bridge.center()) + bridge.center().distanceXZ(to);
            if (d < bestLen) {
                bestLen = d;
                best = bridge;
            }
        }
        return best;
    }

    /** 法术只校验在总 bounds 范围内（不限制敌我半场）。 */
    public boolean inMapBoundsXZ(double relX, double relZ) {
        return map.bounds().box().containsXZ(relX, relZ, 2.0);
    }

    /** 检查与其他已部署建筑中心距离是否过近。 */
    public boolean overlapsBuilding(double relX, double relZ, double radius, Collection<double[]> otherBuildings) {
        for (double[] ob : otherBuildings) {
            double dist = Math.hypot(relX - ob[0], relZ - ob[1]);
            if (dist < radius + ob[2]) return true;
        }
        return false;
    }
}
