package com.mlc.mlcgames.clash.deck;

import com.mlc.mlcgames.clash.card.CardDefinition;
import com.mlc.mlcgames.clash.card.CardEnums.CardCategory;
import com.mlc.mlcgames.clash.card.CardRegistry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 默认 8 卡与均衡随机配卡生成器。 */
public final class DefaultDeckProvider {
    private static final List<String> DEFAULT_IDS = List.of(
            "skeleton_squad",
            "iron_zombie_guard",
            "skeleton_archers",
            "wither_swordsman",
            "hoglin_rider",
            "guardian_cannon",
            "zap_lightning",
            "ghast_fireball_spell"
    );

    private DefaultDeckProvider() {}

    public static List<String> defaultDeck(CardRegistry registry) {
        List<String> deck = new ArrayList<>(8);
        for (String id : DEFAULT_IDS) {
            if (registry.get(id) != null) deck.add(id);
        }
        if (deck.size() < 8) {
            for (CardDefinition c : registry.sorted()) {
                if (!deck.contains(c.id())) deck.add(c.id());
                if (deck.size() == 8) break;
            }
        }
        return deck;
    }

    /** 均衡随机配卡：4~5 部队 + 1 建筑 + 2 法术（缺则兜底补齐）。 */
    public static List<String> randomBalancedDeck(CardRegistry registry) {
        List<CardDefinition> units = new ArrayList<>(registry.filtered(CardCategory.UNIT));
        List<CardDefinition> buildings = new ArrayList<>(registry.filtered(CardCategory.BUILDING));
        List<CardDefinition> spells = new ArrayList<>(registry.filtered(CardCategory.SPELL));
        var rnd = ThreadLocalRandom.current();
        Collections.shuffle(units, rnd);
        Collections.shuffle(buildings, rnd);
        Collections.shuffle(spells, rnd);

        List<String> deck = new ArrayList<>(8);
        pickUpTo(deck, units, 5);
        pickUpTo(deck, buildings, 1);
        pickUpTo(deck, spells, 2);
        if (deck.size() < 8) {
            List<CardDefinition> all = new ArrayList<>(registry.sorted());
            Collections.shuffle(all, rnd);
            pickUpTo(deck, all, 8 - deck.size());
        }
        return deck;
    }

    private static void pickUpTo(List<String> deck, List<CardDefinition> pool, int count) {
        int added = 0;
        for (CardDefinition c : pool) {
            if (added >= count || deck.size() >= 8) return;
            if (!deck.contains(c.id())) {
                deck.add(c.id());
                added++;
            }
        }
    }
}
