package com.mlc.mlcgames.party.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuActionsTest {
    private final MenuActions actions = new MenuActions();
    private final UUID viewer = UUID.randomUUID();
    private final List<String> calls = new ArrayList<>();

    @Test void rapidClicksAreCoalescedPerPlayerUntilNextTick() {
        actions.submit(viewer, () -> calls.add("buy"));
        actions.submit(viewer, () -> calls.add("duplicate"));
        actions.submit(UUID.randomUUID(), () -> calls.add("other"));
        assertEquals(List.of(), calls);
        actions.drain();
        actions.drain();
        assertEquals(List.of("buy", "other"), calls);
    }

    @Test void resetDropsPendingActions() {
        actions.submit(viewer, () -> calls.add("old"));
        actions.clear();
        actions.submit(viewer, () -> calls.add("current"));
        actions.drain();
        assertEquals(List.of("current"), calls);
    }

    @Test void nestedActionsWaitForFollowingTick() {
        actions.submit(viewer, () -> actions.submit(viewer, () -> calls.add("later")));
        actions.drain();
        assertEquals(List.of(), calls);
        actions.drain();
        assertEquals(List.of("later"), calls);
    }
}
