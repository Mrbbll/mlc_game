package com.mlc.mlcgames.zombieday.inv;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

public class TrashCan {
    private static final class TrashHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    public static void open(Player player){
        TrashHolder holder = new TrashHolder();
        Inventory inventory = Bukkit.createInventory(holder, 9 * 6, Component.text("垃圾桶"));
        holder.inventory = inventory;
        player.openInventory(inventory);
    }

    public static boolean isTrashCan(Inventory inventory) {
        return inventory != null && inventory.getHolder() instanceof TrashHolder;
    }
}
