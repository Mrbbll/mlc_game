package com.mlc.mlcgames.clash.listener;

import com.mlc.mlcgames.clash.deck.DeckBuilderGui;
import com.mlc.mlcgames.clash.deck.DeckBuilderGui.DeckHolder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/** 54 格配卡菜单点击拦截与分发。 */
public final class DeckGuiListener implements Listener {
    private final DeckBuilderGui deckGui;

    public DeckGuiListener(DeckBuilderGui deckGui) {
        this.deckGui = deckGui;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof DeckHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getInventory()) return;
        deckGui.handleClick(player, event.getInventory(), holder, event.getSlot());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof DeckHolder) {
            event.setCancelled(true);
        }
    }
}
