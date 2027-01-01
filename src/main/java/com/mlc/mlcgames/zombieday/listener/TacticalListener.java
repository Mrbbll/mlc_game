package com.mlc.mlcgames.zombieday.listener;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Item;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.tactical.TacticalManager;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

/** 僵尸末日战术道具部署、燃烧瓶投掷与炮台保护监听。 */
public final class TacticalListener implements Listener {

    @EventHandler
    public void onUseTacticalItem(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!Zombiedaygame.isstart) return;
        Player player = event.getPlayer();
        if (!Teammanager.isPlayerInTeam(player, Teammanager.zombieday_team)) return;

        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta() || item.getItemMeta() == null) return;

        String type = item.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Item.itemtype, PersistentDataType.STRING, "null");
        if ("null".equals(type)) return;

        Action action = event.getAction();
        if ("molotov".equals(type)) {
            if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
                event.setCancelled(true);
                consumeOne(item);
                TacticalManager.throwMolotov(player);
            }
            return;
        }

        if (action != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        Block target = event.getClickedBlock().getRelative(event.getBlockFace());

        boolean deployed = switch (type) {
            case "campfire_trap" -> TacticalManager.deployFireTrap(player, target);
            case "cobweb_trap" -> TacticalManager.deployCobwebTrap(player, target);
            case "landmine" -> TacticalManager.deployLandmine(player, target);
            case "turret" -> TacticalManager.deployTurret(player, target);
            default -> false;
        };
        if (deployed) {
            event.setCancelled(true);
            consumeOne(item);
        }
    }

    @EventHandler
    public void onMolotovHit(ProjectileHitEvent event) {
        Projectile proj = event.getEntity();
        if (!proj.getPersistentDataContainer().has(TacticalManager.MOLOTOV_PROJECTILE_KEY, PersistentDataType.BYTE)) {
            return;
        }
        UUID ownerId = proj.getShooter() instanceof Player p ? p.getUniqueId() : null;
        TacticalManager.spawnFireZone(proj.getLocation(), ownerId);
    }

    @EventHandler
    public void onTurretManipulate(PlayerArmorStandManipulateEvent event) {
        if (TacticalManager.isTurretEntity(event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onTurretDamage(EntityDamageEvent event) {
        if (TacticalManager.isTurretEntity(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBreakCobwebTrap(BlockBreakEvent event) {
        if (!Zombiedaygame.isstart) return;
        Block block = event.getBlock();
        if (block.getType() != Material.COBWEB) return;
        Player player = event.getPlayer();
        if (!Teammanager.isPlayerInTeam(player, Teammanager.zombieday_team)) return;
        if (TacticalManager.breakCobwebTrapAt(block.getLocation())) {
            event.setDropItems(false);
        }
    }

    private static void consumeOne(ItemStack item) {
        int amt = item.getAmount();
        if (amt > 0) {
            item.setAmount(amt - 1);
        }
    }
}
