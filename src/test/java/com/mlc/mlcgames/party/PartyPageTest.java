package com.mlc.mlcgames.party;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PartyPageTest {
    @Test void slotsStayInsideFrame() {
        assertEquals(List.of(10, 11, 12, 13, 14, 15, 16,
                             19, 20, 21, 22, 23, 24, 25,
                             28, 29, 30, 31, 32, 33, 34,
                             37, 38, 39, 40, 41, 42, 43),
                IntStream.range(0, 28).map(PartyPage::slot).boxed().toList());
    }

    @Test void emptyAndShrinkingCatalogClampToFirstPage() {
        assertEquals(new PartyPage<>(List.of(), 0, 1), PartyPage.of(List.of(), 2));
        var onePage = IntStream.range(0, 28).boxed().toList();
        assertEquals(new PartyPage<>(onePage, 0, 1), PartyPage.of(onePage, 1));
    }

    @Test void allGamesAppearExactlyOnce() {
        var games = IntStream.range(0, 52).boxed().toList();
        assertEquals(new PartyPage<>(games.subList(0, 28), 0, 2), PartyPage.of(games, -1));
        assertEquals(new PartyPage<>(games.subList(28, 52), 1, 2), PartyPage.of(games, 99));
    }
}
