package com.mlc.mlcgames.clash.listener;

import com.mlc.mlcgames.clash.arena.ClashArena;
import com.mlc.mlcgames.clash.map.MapParticlePreviewer;
import com.mlc.mlcgames.clash.state.GameState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.SlimeSplitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

/** 对局保护、原生干扰屏蔽（禁岩浆怪原版分裂/经验变动/爆炸破地形/背包锁/退服重算）。 */
public final class ProtectionListener implements Listener {
    private final ClashArena arena;
    private final MapParticlePreviewer previewer;
    private final String arenaWorldName;

    public ProtectionListener(ClashArena arena, MapParticlePreviewer previewer, String arenaWorldName) {
        this.arena = arena;
        this.previewer = previewer;
        this.arenaWorldName = arenaWorldName;
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && arena.isParticipant(p.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player p && arena.isParticipant(p.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onExpChange(PlayerExpChangeEvent event) {
        if (arena.isParticipant(event.getPlayer().getUniqueId()) && arena.state() == GameState.ACTIVE) {
            event.setAmount(0);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (arena.isParticipant(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (arena.isParticipant(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (!arena.isParticipant(p.getUniqueId())) return;
        if (arena.state() == GameState.ACTIVE && event.getClickedInventory() == p.getInventory()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (arena.isParticipant(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (arena.isParticipant(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent event) {
        if (event.getLocation().getWorld() != null
                && event.getLocation().getWorld().getName().equalsIgnoreCase(arenaWorldName)) {
            event.blockList().clear();
        }
    }

    @EventHandler
    public void onSlimeSplit(SlimeSplitEvent event) {
        if (event.getEntity().getWorld().getName().equalsIgnoreCase(arenaWorldName)) {
            event.setCancelled(true); // 岩浆怪分裂完全由模块 RECURSIVE_SPLIT 控制
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        if (arena.isParticipant(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        previewer.stop(event.getPlayer().getUniqueId());
        if (arena.isParticipant(event.getPlayer().getUniqueId())) {
            arena.leave(event.getPlayer().getUniqueId());
        }
    }
}
