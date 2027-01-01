package com.mlc.mlcgames.zombieday.zombie;

import com.mlc.mlcgames.zombieday.Item;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public class ZombieLoot {
    private static final Map<String, List<LootEntry>> lootTable = new HashMap<>();

    public static void init(){
        int playerCount = Math.max(1, Zombiedaygame.players != null ? Zombiedaygame.players.size() : 1);
        ItemStack emerald = Item.emerald.clone();
        emerald.setAmount(playerCount/2+1);

        addLoot(Zombietype.NORMAL.getType(),
            new LootEntry(emerald, 0.9),
            new LootEntry(new ItemStack(Material.FEATHER, playerCount*2), 0.3)
        );

        addLoot(Zombietype.FAST.getType(),
            new LootEntry(emerald, 0.9),
            new LootEntry(new ItemStack(Material.FEATHER, playerCount*6), 0.3)
        );
        addLoot(Zombietype.HIGHJUMP.getType(),
            new LootEntry(emerald, 0.9),
            new LootEntry(new ItemStack(Material.FEATHER, playerCount*6), 0.3)
        );
        addLoot(Zombietype.POLICE.getType(),
            new LootEntry(emerald, 0.9),
                new LootEntry(Item.handgun.clone(),0.1),
                new LootEntry(Item.rifle.clone(),0.02),
                new LootEntry(Item.shotgun.clone(),0.02),
                new LootEntry(Item.submachine_gun.clone(),0.02),
                new LootEntry(Item.grenade.clone(),0.2)
        );
        addLoot(Zombietype.RICH.getType(),
            new LootEntry(emerald, 1),
            new LootEntry(emerald, 1),
            new LootEntry(emerald, 1)
        );
        ItemStack bossEmerald = Item.emerald.clone();
        bossEmerald.setAmount(Math.min(64, playerCount * 6 + 12));
        addLoot(Zombietype.BOSS.getType(),
            new LootEntry(bossEmerald, 1),
            new LootEntry(Item.emerald.clone(), 1),
            new LootEntry(Item.grenade.clone(), 0.5),
            new LootEntry(Item.molotov.clone(), 0.5),
            new LootEntry(Item.landmine.clone(), 0.4),
            new LootEntry(Item.turret.clone(), 0.15)
        );
    }

    private static void addLoot(String type, LootEntry... entries) {
        lootTable.put(type, Arrays.asList(entries));
    }

    public static List<ItemStack> generateLoot(String type) {
        List<LootEntry> entries = lootTable.get(type);
        if (entries == null) return Collections.emptyList();

        List<ItemStack> drops = new ArrayList<>();
        for (LootEntry entry : entries) {
            if (Math.random() < entry.chance) {
                drops.add(entry.item.clone());
            }
        }
        return drops;
    }


    private static class LootEntry {
        final ItemStack item;
        final double chance;

        LootEntry(ItemStack item, double chance) {
            this.item = item;
            this.chance = chance;
        }
    }
}