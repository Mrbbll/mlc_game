package com.mlc.mlcgames.clash.listener;

import com.mlc.mlcgames.clash.arena.ClashArena;
import com.mlc.mlcgames.clash.state.GameState;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.ui.TeamSelectGui;
import com.mlc.mlcgames.clash.ui.TeamSelectGui.TeamSelectHolder;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;

/** 准备阶段队伍选择菜单点击监听（实时广播刷新所有已打开菜单）。 */
public final class TeamSelectListener implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final ClashArena arena;

    public TeamSelectListener(ClashArena arena) {
        this.arena = arena;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof TeamSelectHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getInventory()) return;

        GameState st = arena.state();
        if (st == GameState.ACTIVE || st == GameState.ENDING || st == GameState.RESETTING) {
            player.sendMessage(MM.deserialize("<red>对局已开始，无法切换队伍。</red>"));
            player.closeInventory();
            return;
        }

        int slot = event.getSlot();
        if (slot == TeamSelectGui.SLOT_RED) {
            arena.setLobbyTeamPreference(player, TeamSide.RED);
            player.sendMessage(MM.deserialize("<red>你已选择加入 <bold>红队</bold>。</red>"));
        } else if (slot == TeamSelectGui.SLOT_RANDOM) {
            arena.setLobbyTeamPreference(player, null);
            player.sendMessage(MM.deserialize("<yellow>你已切换为 <bold>随机分队</bold>。</yellow>"));
        } else if (slot == TeamSelectGui.SLOT_BLUE) {
            arena.setLobbyTeamPreference(player, TeamSide.BLUE);
            player.sendMessage(MM.deserialize("<blue>你已选择加入 <bold>蓝队</bold>。</blue>"));
        } else if (slot == TeamSelectGui.SLOT_SPECTATOR) {
            arena.setLobbySpectator(player);
            player.sendMessage(MM.deserialize("<light_purple>你已选择 <bold>旁观模式</bold>（开战后可见双方所有人与全部预览框）。</light_purple>"));
        } else {
            return;
        }
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
        TeamSelectGui.refreshAllOpen(arena);
    }
}
