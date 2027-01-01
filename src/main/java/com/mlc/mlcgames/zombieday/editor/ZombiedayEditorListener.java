package com.mlc.mlcgames.zombieday.editor;

import com.mlc.mlcgames.zombieday.editor.ZombiedayEditorGui.EditorHolder;
import com.mlc.mlcgames.zombieday.editor.ZombiedayEditorGui.PriceListHolder;
import com.mlc.mlcgames.zombieday.editor.ZombiedayEditorGui.SkyListHolder;
import com.mlc.mlcgames.zombieday.editor.ZombiedayEditorWand.PointTarget;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** 僵尸末日配置菜单与选点魔杖事件监听。 */
public final class ZombiedayEditorListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        var holder = event.getInventory().getHolder();
        if (holder instanceof EditorHolder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (event.getClickedInventory() != event.getInventory()) return;
            ZombiedayEditorGui.handleClick(player, event.getInventory(), event.getSlot(), event.getClick());
        } else if (holder instanceof SkyListHolder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (event.getClickedInventory() != event.getInventory()) return;
            ZombiedayEditorGui.handleSkyListClick(player, event.getInventory(), event.getSlot(), event.getClick());
        } else if (holder instanceof PriceListHolder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (event.getClickedInventory() != event.getInventory()) return;
            ZombiedayEditorGui.handlePriceListClick(player, event.getInventory(), event.getSlot(), event.getClick());
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        var holder = event.getInventory().getHolder();
        if (holder instanceof EditorHolder || holder instanceof SkyListHolder || holder instanceof PriceListHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onWandInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!ZombiedayEditorWand.isWand(player.getInventory().getItemInMainHand())) return;
        Block block = event.getClickedBlock();
        if (block == null) return;

        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            event.setCancelled(true);
            ZombiedayEditorWand.setPos1(player, block.getLocation());
            if (player.isSneaking()) {
                PointTarget target = ZombiedayEditorWand.getTarget(player.getUniqueId());
                ZombiedayEditorGui.applyPoint(player, target, block.getLocation().add(0, 1, 0));
            }
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            ZombiedayEditorWand.setPos2(player, block.getLocation());
        }
    }
}
