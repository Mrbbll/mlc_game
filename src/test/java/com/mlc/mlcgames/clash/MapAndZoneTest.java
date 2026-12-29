package com.mlc.mlcgames.clash;

import com.mlc.mlcgames.clash.map.MapGeometry.Axis;
import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapGeometry.SpawnPos;
import com.mlc.mlcgames.clash.map.MapMirrorService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 纯 JDK 测试几何镜像与 RED_/BLUE_ 塔前缀翻转逻辑。 */
class MapAndZoneTest {
    @Test
    void mirrorFlipsTowerIdsAndCoordinatesAcrossRiverAxis() {
        assertEquals("BLUE_LEFT_PRINCESS", MapMirrorService.flipTowerId("RED_LEFT_PRINCESS"));
        assertEquals("RED_KING", MapMirrorService.flipTowerId("BLUE_KING"));
        assertEquals("OTHER_ID", MapMirrorService.flipTowerId("OTHER_ID"));

        RelPos redPos = new RelPos(-12, 0, -16);
        RelPos mirroredZ = redPos.mirror(Axis.Z, 0.0);
        assertEquals(-12.0, mirroredZ.x(), 1e-6);
        assertEquals(16.0, mirroredZ.z(), 1e-6);

        RelPos mirroredX = redPos.mirror(Axis.X, 0.0);
        assertEquals(12.0, mirroredX.x(), 1e-6);
        assertEquals(-16.0, mirroredX.z(), 1e-6);

        Box2D base = new Box2D(-25, -38, 25, -3);
        Box2D mirBox = base.mirror(Axis.Z, 0.0);
        assertTrue(mirBox.contains(0, 10));
        assertFalse(mirBox.contains(0, -10));

        Box3D tower = new Box3D(-14, 0, -18, -10, 6, -14);
        Box3D mirTower = tower.mirror(Axis.Z, 0.0);
        assertTrue(mirTower.containsXZ(-12, 16, 0.0));
        assertFalse(mirTower.containsXZ(-12, -16, 0.0));

        SpawnPos spawn = new SpawnPos(0, 14, -26, 0, 40);
        SpawnPos mirSpawn = spawn.mirror(Axis.Z, 0.0);
        assertEquals(26.0, mirSpawn.z(), 1e-6);
        assertEquals(-180.0f, mirSpawn.yaw(), 1e-3);
    }
}
