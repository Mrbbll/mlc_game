package com.mlc.mlcgames.clash.listener;

import com.mlc.mlcgames.clash.arena.ClashArena;
import com.mlc.mlcgames.clash.map.MapVoteGui;
import com.mlc.mlcgames.clash.map.MapVoteGui.VoteHolder;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;

/** 大厅地图投票菜单点击拦截。 */
public final class MapVoteListener implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final ClashArena arena;

    public MapVoteListener(ClashArena arena) {
        this.arena = arena;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof VoteHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getInventory()) return;
        String mapId = MapVoteGui.mapIdAtSlot(holder, event.getSlot());
        if (mapId == null) return;
        if (arena.mapSelector().vote(player.getUniqueId(), mapId)) {
            player.sendMessage(MM.deserialize("<green>已投票给地图 <yellow>" + mapId + "</yellow></green>"));
            player.closeInventory();
        }
    }
}
