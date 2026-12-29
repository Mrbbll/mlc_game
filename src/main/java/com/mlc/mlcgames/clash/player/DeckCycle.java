package com.mlc.mlcgames.clash.player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 皇室 4+1 卡牌循环队列（Slot 0~3 为当前手牌，next 为下一张预览）。 */
public final class DeckCycle {
    private final String[] hand = new String[4];
    private final Deque<String> queue = new ArrayDeque<>(4);

    public DeckCycle(List<String> deckIds) {
        List<String> shuffled = new ArrayList<>(deckIds);
        Collections.shuffle(shuffled, ThreadLocalRandom.current());
        for (int i = 0; i < 4; i++) {
            hand[i] = shuffled.get(i);
        }
        for (int i = 4; i < shuffled.size(); i++) {
            queue.addLast(shuffled.get(i));
        }
    }

    public String cardAt(int slot) {
        return slot >= 0 && slot < 4 ? hand[slot] : null;
    }

    public String nextCard() {
        return queue.peekFirst();
    }

    /** 使用某槽位手牌并返回打出的 cardId，同时推进循环。 */
    public String consume(int slot) {
        if (slot < 0 || slot >= 4) return null;
        String played = hand[slot];
        if (played == null) return null;
        String replacement = queue.pollFirst();
        hand[slot] = replacement != null ? replacement : played;
        if (replacement != null) {
            queue.addLast(played);
        }
        return played;
    }
}
