package com.mlc.mlcgames.clash.map;

import com.mlc.mlcgames.clash.map.MapGeometry.Axis;
import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapTemplate.DeployZoneSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.TeamLayout;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.state.TeamSide;

import java.util.ArrayList;
import java.util.List;

/**
 * 一键镜像服务：沿 origin 与河道轴线翻转出生点、部署区、口袋区与防御塔，
 * 并严格按 RED_ ↔ BLUE_ 前缀自动翻转塔 ID 与 unlocked-by-tower 依赖。
 */
public final class MapMirrorService {
    private MapMirrorService() {}

    public static void mirror(MapTemplate map, TeamSide source, TeamSide target) {
        if (source == target) {
            throw new IllegalArgumentException("源阵营与目标阵营不能相同。");
        }
        Axis axis = map.river().axis();
        double center = map.river().center();
        TeamLayout src = map.team(source);
        TeamLayout dst = map.team(target);

        if (src.commanderSpawn() != null) {
            dst.setCommanderSpawn(src.commanderSpawn().mirror(axis, center));
        }

        dst.deployZones().clear();
        for (DeployZoneSpec zone : src.deployZones()) {
            String newId = flipSideToken(zone.id(), source, target);
            String newUnlock = zone.unlockedByTower() == null ? null : flipTowerId(zone.unlockedByTower());
            List<Box2D> mirroredBoxes = new ArrayList<>(zone.boxes().size());
            for (Box2D box : zone.boxes()) {
                mirroredBoxes.add(box.mirror(axis, center));
            }
            dst.deployZones().add(new DeployZoneSpec(newId, zone.unlockedByDefault(), newUnlock, mirroredBoxes));
        }

        dst.towers().clear();
        for (TowerSpec tower : src.towers()) {
            String newTowerId = flipTowerId(tower.id());
            Box3D mirroredHitbox = tower.hitbox().mirror(axis, center);
            Box3D mirroredStruct = tower.structureBounds().mirror(axis, center);
            RelPos mirroredShoot = tower.shootOrigin().mirror(axis, center);
            RelPos mirroredHp = tower.hpDisplay().mirror(axis, center);
            dst.towers().add(new TowerSpec(newTowerId, tower.role(), mirroredHitbox, mirroredStruct, mirroredShoot, mirroredHp));
        }
    }

    public static String flipTowerId(String id) {
        if (id == null) return null;
        if (id.startsWith("RED_")) return "BLUE_" + id.substring(4);
        if (id.startsWith("BLUE_")) return "RED_" + id.substring(5);
        return id;
    }

    private static String flipSideToken(String id, TeamSide source, TeamSide target) {
        String sLow = source.name().toLowerCase();
        String tLow = target.name().toLowerCase();
        String sUp = source.name();
        String tUp = target.name();
        if (id.startsWith(sLow + "_")) return tLow + "_" + id.substring(sLow.length() + 1);
        if (id.startsWith(sUp + "_")) return tUp + "_" + id.substring(sUp.length() + 1);
        return tLow + "_" + id;
    }
}
