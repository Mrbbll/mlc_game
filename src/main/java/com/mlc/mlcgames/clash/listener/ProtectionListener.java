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
            return;
        }
        // 屏蔽竞技场/副本世界内所有非 /kill 的原版伤害（尖牙/阳光/火焰/摔落/窒息/岩浆块等），
        // 避免原版血量仅 10~50 的生物（恶魂/骷髅/蜜蜂等）被原版伤害直接秒杀，血量 100% 由模块接管
        if (event.getCause() != EntityDamageEvent.DamageCause.KILL
                && isClashWorld(event.getEntity().getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onCombust(org.bukkit.event.entity.EntityCombustEvent event) {
        // 阻止正午阳光点燃骷髅/僵尸/幻翼等亡灵单位
        if (isClashWorld(event.getEntity().getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onTransform(org.bukkit.event.entity.EntityTransformEvent event) {
        // 阻止猪灵/疣猪兽/僵尸/苦力怕等原版形态转化
        if (isClashWorld(event.getEntity().getWorld())) {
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

    private boolean isClashWorld(org.bukkit.World world) {
        if (world == null) return false;
        String name = world.getName();
        return name.equalsIgnoreCase(arenaWorldName)
                || name.startsWith(com.mlc.mlcgames.clash.map.ArenaWorldManager.TEMP_WORLD_PREFIX);
    }

    @EventHandler
    public void onEntityDamageByEntity(org.bukkit.event.entity.EntityDamageByEntityEvent event) {
        // 屏蔽唤魔者尖牙的原版伤害，避免友军误伤及与模块伤害重复结算
        if (event.getDamager() instanceof org.bukkit.entity.EvokerFangs
                && isClashWorld(event.getDamager().getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent event) {
        if (isClashWorld(event.getLocation().getWorld())) {
            event.blockList().clear();
        }
    }

    @EventHandler
    public void onSlimeSplit(SlimeSplitEvent event) {
        if (isClashWorld(event.getEntity().getWorld())) {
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
    public void onEntityDeath(org.bukkit.event.entity.EntityDeathEvent event) {
        if (isClashWorld(event.getEntity().getWorld()) && !(event.getEntity() instanceof Player)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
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
