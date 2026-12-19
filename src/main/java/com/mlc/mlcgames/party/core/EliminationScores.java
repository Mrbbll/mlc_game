package com.mlc.mlcgames.party.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A batch shares the place immediately behind everyone still alive. A draw has no champion. */
final class EliminationScores {
    private final List<UUID> batch = new ArrayList<>();
    private int tick;

    void record(int now, UUID eliminated, List<UUID> survivors, Map<UUID, Integer> scores,
                int first, int second, int third) {
        if (now != tick) {
            batch.clear();
            tick = now;
        }
        batch.add(eliminated);
        if (survivors.size() > 2) return;

        int award = survivors.size() == 2 ? third : second;
        for (UUID id : batch) scores.put(id, award);
        if (survivors.size() == 1) scores.put(survivors.getFirst(), first);
    }
}
