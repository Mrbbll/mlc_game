package com.mlc.mlcgames.clash.map;

import com.mlc.mlcgames.clash.map.MapTemplate.BridgeSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.DeployZoneSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.TeamLayout;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.TowerRole;

import java.util.ArrayList;
import java.util.List;

/** 地图完整性校验器，全部通过后允许启用上线。 */
public final class MapValidator {
    private MapValidator() {}

    public static List<String> validate(MapTemplate map) {
        List<String> errors = new ArrayList<>();
        if (map.matchmaking().minPlayers() < 1 || map.matchmaking().maxPlayers() < map.matchmaking().minPlayers()
                || map.matchmaking().maxPlayers() > 20) {
            errors.add("人数范围非法：需满足 1 <= minPlayers <= maxPlayers <= 20");
        }
        if (map.bounds().flyMinY() >= map.bounds().flyMaxY()) {
            errors.add("飞行高度区间非法：flyMinY 必须小于 flyMaxY");
        }
        if (map.bridges().isEmpty()) {
            errors.add("至少需要配置 1 座桥梁（bridges）");
        } else {
            for (BridgeSpec b : map.bridges()) {
                double rCoord = map.river().coord(b.redEntry().x(), b.redEntry().z());
                double bCoord = map.river().coord(b.blueEntry().x(), b.blueEntry().z());
                if (!map.river().crosses(rCoord, bCoord)) {
                    errors.add("桥梁 [" + b.id() + "] 未跨越河道区间（center=" + map.river().center()
                            + ", halfWidth=" + map.river().halfWidth() + "）");
                }
            }
        }
        for (TeamSide side : TeamSide.values()) {
            TeamLayout layout = map.team(side);
            if (layout.commanderSpawn() == null) {
                errors.add(side.displayName() + " 缺少指挥官出生点（setspawn）");
            } else {
                var sp = layout.commanderSpawn();
                if (!map.bounds().box().containsXZ(sp.x(), sp.z(), 0.0)) {
                    errors.add(side.displayName() + " 指挥官出生点不在地图边界 bounds 内");
                }
            }
            if (layout.deployZones().isEmpty()) {
                errors.add(side.displayName() + " 缺少部署区（addzone）");
            } else {
                boolean hasDefault = layout.deployZones().stream().anyMatch(DeployZoneSpec::unlockedByDefault);
                if (!hasDefault) {
                    errors.add(side.displayName() + " 至少需要 1 个默认解锁的基础部署区");
                }
                for (DeployZoneSpec zone : layout.deployZones()) {
                    if (zone.unlockedByTower() != null && !zone.unlockedByTower().isBlank()) {
                        if (map.findTower(zone.unlockedByTower()) == null) {
                            errors.add(side.displayName() + " 部署区 [" + zone.id() + "] 引用的塔不存在: " + zone.unlockedByTower());
                        }
                    }
                    if (zone.boxes().isEmpty()) {
                        errors.add(side.displayName() + " 部署区 [" + zone.id() + "] 没有任何矩形框");
                    }
                }
            }
            long kingCount = layout.towers().stream().filter(t -> t.role() == TowerRole.KING).count();
            long princessCount = layout.towers().stream().filter(t -> t.role() == TowerRole.PRINCESS).count();
            if (kingCount != 1) {
                errors.add(side.displayName() + " 必须且只能有 1 座 KING 主塔（当前 " + kingCount + "）");
            }
            if (princessCount < 1 || princessCount > 3) {
                errors.add(side.displayName() + " PRINCESS 副塔数量需在 1~3 之间（当前 " + princessCount + "）");
            }
            for (TowerSpec tower : layout.towers()) {
                if (!tower.id().startsWith(side.towerPrefix())) {
                    errors.add(side.displayName() + " 塔 ID [" + tower.id() + "] 必须以 " + side.towerPrefix() + " 开头");
                }
            }
        }
        return errors;
    }
}
