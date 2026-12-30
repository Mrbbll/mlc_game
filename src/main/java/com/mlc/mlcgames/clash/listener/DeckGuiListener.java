package com.mlc.mlcgames.clash.listener;

import com.mlc.mlcgames.clash.deck.CardEditGui;
import com.mlc.mlcgames.clash.deck.CardEditGui.CardEditHolder;
import com.mlc.mlcgames.clash.deck.DeckBuilderGui;
import com.mlc.mlcgames.clash.deck.DeckBuilderGui.DeckHolder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/** 54 格配卡菜单及隐藏管理员卡牌数值编辑器点击拦截与分发。 */
public final class DeckGuiListener implements Listener {
    private final DeckBuilderGui deckGui;
    private final CardEditGui cardEditGui;

    public DeckGuiListener(DeckBuilderGui deckGui, CardEditGui cardEditGui) {
        this.deckGui = deckGui;
        this.cardEditGui = cardEditGui;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        var holderObj = event.getInventory().getHolder();
        if (holderObj instanceof DeckHolder holder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (event.getClickedInventory() != event.getInventory()) return;
            deckGui.handleClick(player, event.getInventory(), holder, event.getSlot(), event.getClick());
        } else if (holderObj instanceof CardEditHolder editHolder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (event.getClickedInventory() != event.getInventory()) return;
            cardEditGui.handleClick(player, event.getInventory(), editHolder, event.getSlot(), event.getClick());
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        var holderObj = event.getInventory().getHolder();
        if (holderObj instanceof DeckHolder || holderObj instanceof CardEditHolder) {
            event.setCancelled(true);
        }
    }
}
