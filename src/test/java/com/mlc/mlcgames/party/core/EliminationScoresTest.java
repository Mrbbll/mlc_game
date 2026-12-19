package com.mlc.mlcgames.party.core;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EliminationScoresTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
    private final EliminationScores ranking = new EliminationScores();
    private final Map<UUID, Integer> scores = new HashMap<>();

    private void eliminate(int tick, UUID player, UUID... survivors) {
        ranking.record(tick, player, List.of(survivors), scores, 8, 5, 2);
    }

    @Test void differentTicksRespectConfiguredPodium() {
        eliminate(1, a, b, c);
        eliminate(2, b, c);
        assertEquals(Map.of(a, 2, b, 5, c, 8), scores);
    }

    @Test void simultaneousFinalEliminationsLeaveNoChampion() {
        eliminate(1, a, b, c);
        eliminate(2, b, c);
        eliminate(2, c);
        assertEquals(Map.of(a, 2, b, 5, c, 5), scores);
    }

    @Test void tiedBatchIncludesPlayersOutsideInitialTopThree() {
        UUID d = UUID.randomUUID();
        eliminate(0, a, b, c, d);
        eliminate(0, b, c, d);
        eliminate(0, c, d);
        assertEquals(Map.of(a, 5, b, 5, c, 5, d, 8), scores);
    }
}
