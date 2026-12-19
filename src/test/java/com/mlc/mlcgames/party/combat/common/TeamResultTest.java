package com.mlc.mlcgames.party.combat.common;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TeamResultTest {
    @Test void simultaneousEliminationIsADraw() {
        TeamResult result = TeamResult.evaluate(List.<Integer>of(), Integer::intValue);
        assertEquals(TeamResult.DRAW, result);
        assertEquals(-1, result.winner());
    }

    @Test void eitherTeamCanWinWithOneOrSeveralSurvivors() {
        assertEquals(0, TeamResult.evaluate(List.of(0), Integer::intValue).winner());
        assertEquals(1, TeamResult.evaluate(List.of(1, 1), Integer::intValue).winner());
    }

    @Test void noWinnerWhileBothTeamsAreAlive() {
        TeamResult result = TeamResult.evaluate(List.of(1, 1, 0), Integer::intValue);
        assertEquals(TeamResult.PLAYING, result);
        assertThrows(IllegalStateException.class, result::winner);
    }
}
