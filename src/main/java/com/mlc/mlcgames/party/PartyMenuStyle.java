package com.mlc.mlcgames.party;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class PartyMenuStyle {
    private PartyMenuStyle() {}

    public static final int MINT = 0xB8FFDE, GOLD = 0xFFD166, BODY = 0xD8E3DC;
    public static final int MUTED = 0xAAB8B0, ERROR = 0xFFB4A8, TITLE = 0x246451;

    public static void frame(Inventory inventory) {
        ItemStack pane = item(Material.GRAY_STAINED_GLASS_PANE, " ", MUTED, List.of());
        for (int i = 0; i < 54; i++) {
            if (i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8) inventory.setItem(i, pane);
        }
    }

    public static ItemStack item(Material icon, String name, int color, List<Component> lore) {
        ItemStack stack = new ItemStack(icon);
        stack.editMeta(meta -> {
            meta.displayName(text(name, color));
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        });
        return stack;
    }

    public static Component text(String value, int color) {
        return Component.text(value, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }
}
