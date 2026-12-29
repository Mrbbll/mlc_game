package com.mlc.mlcgames.clash;

import com.mlc.mlcgames.clash.scaling.DynamicScalingPolicy;
import com.mlc.mlcgames.clash.tower.TowerRole;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DynamicScalingPolicyTest {
    @Test
    void elixirIntervalNeverExceedsFourSeconds() {
        assertEquals(2.8, DynamicScalingPolicy.baseElixirIntervalSeconds(1), 1e-6);
        assertEquals(4.0, DynamicScalingPolicy.baseElixirIntervalSeconds(10), 1e-6);
        for (int n = 1; n <= 10; n++) {
            double iv = DynamicScalingPolicy.baseElixirIntervalSeconds(n);
            assertTrue(iv >= 2.8 && iv <= 4.0, "n=" + n + " iv=" + iv);
        }
    }

    @Test
    void outnumberedCompensationStaysAtLeastOnePointEightSeconds() {
        double comp = DynamicScalingPolicy.finalElixirIntervalSeconds(2, 10);
        assertEquals(1.8, comp, 1e-6);
        double mid = DynamicScalingPolicy.finalElixirIntervalSeconds(5, 10);
        assertEquals(2.0, mid, 1e-6);
    }

    @Test
    void towerScalingMatchesSpecTable() {
        assertEquals(2500.0, DynamicScalingPolicy.towerMaxHp(TowerRole.PRINCESS, 1));
        assertEquals(4200.0, DynamicScalingPolicy.towerMaxHp(TowerRole.KING, 1));
        assertEquals(16, DynamicScalingPolicy.towerAttackIntervalTicks(TowerRole.PRINCESS, 1));
        assertEquals(20, DynamicScalingPolicy.towerAttackIntervalTicks(TowerRole.KING, 1));
        assertEquals(1, DynamicScalingPolicy.towerVolleyTargets(1));

        assertEquals(17125.0, DynamicScalingPolicy.towerMaxHp(TowerRole.PRINCESS, 10));
        assertEquals(28770.0, DynamicScalingPolicy.towerMaxHp(TowerRole.KING, 10));
        assertEquals(6, DynamicScalingPolicy.towerAttackIntervalTicks(TowerRole.PRINCESS, 10));
        assertEquals(8, DynamicScalingPolicy.towerAttackIntervalTicks(TowerRole.KING, 10));
        assertEquals(6, DynamicScalingPolicy.towerVolleyTargets(10));
    }
}
