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
        int slot = event.getSlot();
        if (slot == MapVoteGui.SLOT_NORMAL_TIME || slot == MapVoteGui.SLOT_DOUBLE_TIME || slot == MapVoteGui.SLOT_OVERTIME) {
            int delta = (event.isRightClick() ? 30 : -30) * (event.isShiftClick() ? 2 : 1);
            if (slot == MapVoteGui.SLOT_NORMAL_TIME) arena.setNormalSeconds(arena.normalSeconds() + delta);
            else if (slot == MapVoteGui.SLOT_DOUBLE_TIME) arena.setDoubleElixirSeconds(arena.doubleElixirSeconds() + delta);
            else arena.setOvertimeSeconds(arena.overtimeSeconds() + delta);
            player.playSound(player.getLocation(), org.bukkit.Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
            MapVoteGui.renderInto(event.getInventory(), player, arena.mapSelector(), arena);
            return;
        }
        String mapId = MapVoteGui.mapIdAtSlot(holder, slot);
        if (mapId == null) return;
        if (arena.mapSelector().vote(player.getUniqueId(), mapId)) {
            player.sendMessage(MM.deserialize("<green>已投票给地图 <yellow>" + mapId + "</yellow></green>"));
            player.closeInventory();
        }
    }
}
