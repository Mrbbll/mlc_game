package com.mlc.mlcgames.clash;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 纯 JDK 校验 cards.yml：44 张卡、27/5/12 分类、图标严格无重复、4 个内部衍生单位存在。 */
class CardRegistryTest {
    @Test
    void cardsYamlContains44CardsWithUniqueIcons() throws Exception {
        InputStream stream = getClass().getClassLoader().getResourceAsStream("clash/cards.yml");
        assertNotNull(stream, "clash/cards.yml should exist in resources");

        String section = "";
        int cardCount = 0;
        Map<String, Integer> categories = new HashMap<>();
        Set<String> icons = new HashSet<>();
        Set<String> internalIds = new HashSet<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                if (line.startsWith("cards:")) { section = "cards"; continue; }
                if (line.startsWith("internal-units:")) { section = "internal"; continue; }

                if ("cards".equals(section)) {
                    if (line.startsWith("  ") && !line.startsWith("    ") && trimmed.endsWith(":")) {
                        cardCount++;
                    } else if (trimmed.startsWith("category:")) {
                        String cat = trimmed.substring("category:".length()).trim().split("#")[0].trim();
                        categories.merge(cat, 1, Integer::sum);
                    } else if (trimmed.startsWith("icon:")) {
                        String icon = trimmed.substring("icon:".length()).trim().split("#")[0].trim();
                        assertTrue(icons.add(icon), "Duplicate icon in cards.yml: " + icon);
                    }
                } else if ("internal".equals(section)) {
                    if (line.startsWith("  ") && !line.startsWith("    ") && trimmed.endsWith(":")) {
                        internalIds.add(trimmed.substring(0, trimmed.length() - 1));
                    }
                }
            }
        }

        assertEquals(54, cardCount, "Expected exactly 54 cards");
        assertEquals(30, categories.getOrDefault("UNIT", 0));
        assertEquals(10, categories.getOrDefault("BUILDING", 0));
        assertEquals(14, categories.getOrDefault("SPELL", 0));
        assertEquals(54, icons.size(), "All 54 cards must have unique vanilla Material icons");

        assertTrue(internalIds.contains("_summoned_vex"));
        assertTrue(internalIds.contains("_spawner_skeleton"));
        assertTrue(internalIds.contains("_magma_medium"));
        assertTrue(internalIds.contains("_magma_small"));
        assertTrue(internalIds.contains("_spawner_baby_zombie"));
        assertTrue(internalIds.contains("_spawner_bee"));
        assertTrue(internalIds.contains("_spawner_piglin"));
        assertTrue(internalIds.contains("_barrel_villager"));
    }
}
