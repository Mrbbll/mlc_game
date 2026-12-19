package com.mlc.mlcgames.party.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RaceClockTest {
    @Test void finishThresholdNeverExtendsOrReannouncesTheDeadline() {
        RaceClock clock = new RaceClock(60);
        assertFalse(clock.shorten(600, 30));
        assertFalse(clock.shorten(601, 30));
        assertEquals(1, clock.remainingSeconds(1199));
        assertTrue(clock.expired(1200));
        assertEquals(0, clock.remainingSeconds(1300));
    }

    @Test void shorteningUsesExactTicksAndRoundsTheDisplayUp() {
        RaceClock clock = new RaceClock(240);
        assertTrue(clock.shorten(17, 30));
        assertEquals(30, clock.remainingSeconds(18));
        assertFalse(clock.shorten(18, 30));
        assertFalse(clock.expired(616));
        assertTrue(clock.expired(617));
    }
}
