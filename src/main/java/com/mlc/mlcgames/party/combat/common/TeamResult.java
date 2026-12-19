package com.mlc.mlcgames.party.combat.common;

import java.util.Collection;
import java.util.function.ToIntFunction;

/** Two-team elimination, evaluated after processing the entire batch of hazards. */
public enum TeamResult {
    PLAYING, DRAW, FIRST, SECOND;

    public static <T> TeamResult evaluate(Collection<T> survivors, ToIntFunction<T> teamOf) {
        boolean first = false;
        boolean second = false;
        for (T player : survivors) {
            switch (teamOf.applyAsInt(player)) {
                case 0 -> first = true;
                case 1 -> second = true;
                default -> throw new IllegalArgumentException("存活玩家没有有效队伍");
            }
            if (first && second) return PLAYING;
        }
        if (first) return FIRST;
        if (second) return SECOND;
        return DRAW;
    }

    public int winner() {
        return switch (this) {
            case DRAW -> -1;
            case FIRST -> 0;
            case SECOND -> 1;
            case PLAYING -> throw new IllegalStateException("比赛尚未结束");
        };
    }
}
