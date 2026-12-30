package com.mlc.mlcgames.clash.listener;

import com.mlc.mlcgames.clash.map.MapEditorGui;
import com.mlc.mlcgames.clash.map.MapEditorGui.EditorHolder;
import com.mlc.mlcgames.clash.map.MapEditorGui.ListHolder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/** /clash map menu 地图配置检查菜单点击拦截与分发。 */
public final class MapEditorGuiListener implements Listener {
    private final MapEditorGui editorGui;

    public MapEditorGuiListener(MapEditorGui editorGui) {
        this.editorGui = editorGui;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        var invHolder = event.getInventory().getHolder();
        if (invHolder instanceof EditorHolder holder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (event.getClickedInventory() != event.getInventory()) return;
            editorGui.handleClick(player, event.getInventory(), holder, event.getSlot(), event.getClick());
        } else if (invHolder instanceof ListHolder listHolder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (event.getClickedInventory() != event.getInventory()) return;
            editorGui.handleListClick(player, event.getInventory(), listHolder, event.getSlot(), event.getClick());
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        var invHolder = event.getInventory().getHolder();
        if (invHolder instanceof EditorHolder || invHolder instanceof ListHolder) {
            event.setCancelled(true);
        }
    }
}
