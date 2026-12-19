package com.mlc.mlcgames.party.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Process at most one inventory action per viewer after the click event has returned. */
final class MenuActions {
    private final Map<UUID, Runnable> pending = new LinkedHashMap<>();

    void submit(UUID viewer, Runnable action) {
        pending.putIfAbsent(viewer, action);
    }

    void drain() {
        if (pending.isEmpty()) return;
        List<Runnable> actions = List.copyOf(pending.values());
        pending.clear();
        actions.forEach(Runnable::run);
    }

    void clear() {
        pending.clear();
    }
}
