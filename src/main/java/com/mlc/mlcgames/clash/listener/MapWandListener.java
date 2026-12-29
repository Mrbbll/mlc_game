package com.mlc.mlcgames.clash.listener;

import com.mlc.mlcgames.clash.map.MapEditorWand;
import com.mlc.mlcgames.clash.map.MapRegistry;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** 地图选区魔杖交互监听（左键 pos1 / 右键 pos2）。 */
public final class MapWandListener implements Listener {
    private final MapEditorWand wand;
    private final MapRegistry registry;

    public MapWandListener(MapEditorWand wand, MapRegistry registry) {
        this.wand = wand;
        this.registry = registry;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!wand.isWand(event.getPlayer().getInventory().getItemInMainHand())) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            event.setCancelled(true);
            wand.setPos1(event.getPlayer(), block.getLocation(), registry);
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            wand.setPos2(event.getPlayer(), block.getLocation(), registry);
        }
    }
}
