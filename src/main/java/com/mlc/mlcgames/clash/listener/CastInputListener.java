package com.mlc.mlcgames.clash.listener;

import com.mlc.mlcgames.clash.arena.ClashArena;
import com.mlc.mlcgames.clash.deck.DeckBuilderGui;
import com.mlc.mlcgames.clash.map.MapVoteGui;
import com.mlc.mlcgames.clash.state.GameState;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** 局内右键出牌与等待大厅快捷栏物品交互监听。 */
public final class CastInputListener implements Listener {
    private final ClashArena arena;
    private final DeckBuilderGui deckGui;

    public CastInputListener(ClashArena arena, DeckBuilderGui deckGui) {
        this.arena = arena;
        this.deckGui = deckGui;
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!arena.isParticipant(player.getUniqueId())) return;
        if (arena.handleEntityRangePreview(player, event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        if (!arena.isParticipant(player.getUniqueId())) return;

        if (arena.state() == GameState.ACTIVE) {
            event.setCancelled(true);
            arena.handleCardUse(player);
            return;
        }
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType() == Material.BOOK) {
            event.setCancelled(true);
            deckGui.open(player);
        } else if (item.getType() == Material.MAP) {
            event.setCancelled(true);
            MapVoteGui.open(player, arena);
        } else if (item.getType() == Material.WHITE_BANNER
                || item.getType() == Material.RED_BANNER
                || item.getType() == Material.BLUE_BANNER) {
            event.setCancelled(true);
            com.mlc.mlcgames.clash.ui.TeamSelectGui.open(player, arena);
        }
    }
}
