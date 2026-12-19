package com.mlc.mlcgames.party.combat.jobpvp;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JobSelectionTest {
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final List<UUID> players = List.of(a, b);
    private final JobSelection selection = new JobSelection(List.of("tank", "normal", "assassin"), 5);

    @Test void previewIsEditableUntilConfirmed() {
        assertFalse(selection.confirm(a));
        assertTrue(selection.preview(a, "tank"));
        assertTrue(selection.preview(a, "assassin"));
        assertFalse(selection.preview(a, "unknown"));
        assertTrue(selection.confirm(a));
        assertFalse(selection.confirm(a));
        assertFalse(selection.preview(a, "tank"));
        assertEquals("assassin", selection.choice(a));
        assertFalse(selection.advance(players));
    }

    @Test void everyoneReadyEndsThePhaseEarly() {
        for (UUID id : players) {
            assertTrue(selection.preview(id, "tank"));
            assertTrue(selection.confirm(id));
        }
        assertTrue(selection.advance(players));
        assertFalse(selection.preview(b, "normal"));
    }

    @Test void timeoutKeepsPreviewAndAssignsNormalToUndecidedPlayers() {
        selection.preview(a, "assassin");
        for (int tick = 1; tick < 100; tick++) assertFalse(selection.advance(players));
        assertEquals(1, selection.secondsLeft());
        assertTrue(selection.advance(players));
        assertEquals(0, selection.secondsLeft());
        assertEquals("assassin", selection.choice(a));
        assertEquals("normal", selection.choice(b));
        assertFalse(selection.preview(a, "tank"));
        assertFalse(selection.confirm(b));
        assertTrue(selection.advance(players));
    }

    @Test void aDepartedPlayerDoesNotBlockOrPrematurelyEndSelection() {
        selection.preview(a, "tank");
        selection.confirm(a);
        assertFalse(selection.advance(List.of(b)));
        assertTrue(selection.advance(List.of(a)));
    }

    @Test void customKitsKeepConfigurationOrderAndNewMatchesHaveNoLocks() {
        var custom = new JobSelection(List.of("scout", "archer"), 30);
        assertEquals("scout", custom.fallback());
        assertEquals(List.of("scout", "archer"), custom.jobs());
        assertTrue(custom.preview(a, "archer"));
        assertFalse(selection.locked(a));
        assertNull(selection.choice(a));
        assertThrows(IllegalArgumentException.class, () -> new JobSelection(List.of(), 30));
    }
}
