package com.mlc.mlcgames.party;

import java.util.List;

public record PartyPage<T>(List<T> items, int index, int pages) {
    private static final int CAPACITY = 28;

    public static <T> PartyPage<T> of(List<T> source, int requested) {
        int pages = Math.max(1, Math.ceilDiv(source.size(), CAPACITY));
        int index = Math.clamp(requested, 0, pages - 1);
        int first = index * CAPACITY;
        return new PartyPage<>(List.copyOf(source.subList(first, Math.min(first + CAPACITY, source.size()))), index, pages);
    }

    public static int slot(int i) {
        return 10 + i / 7 * 9 + i % 7;
    }
}
