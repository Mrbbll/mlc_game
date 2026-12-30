package com.mlc.mlcgames.clash.tower;

import com.mlc.mlcgames.clash.state.TeamSide;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Skeleton;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;

/**
 * 塔顶装饰驻守射手：无敌、无重力、无原生 AI、禁掉落。
 * 副塔为弓箭骷髅，国王塔为金头盔附魔弩守卫（休眠低头，唤醒抬头）。
 */
public final class TowerGarrison {
    private LivingEntity entity;
    private Location anchor;

    public void spawn(World world, Location shootOrigin, TeamSide team, TowerRole role, float defaultYaw) {
        remove();
        double surfaceY = findSurfaceY(world, shootOrigin);
        this.anchor = new Location(world, shootOrigin.getX(), surfaceY, shootOrigin.getZ(), defaultYaw,
                role == TowerRole.KING ? 38.0f : 10.0f);

        if (role == TowerRole.KING) {
            entity = world.spawn(anchor, Pillager.class, p -> configureCommon(p, team, role));
        } else {
            entity = world.spawn(anchor, Skeleton.class, s -> configureCommon(s, team, role));
        }
    }

    /** 从选区顶面向下探测真实方块碰撞顶面，避免旧 YAML 多加 +0.2 或塔顶镂空导致驻守射手浮空。 */
    private static double findSurfaceY(World world, Location shootOrigin) {
        int bx = shootOrigin.getBlockX();
        int bz = shootOrigin.getBlockZ();
        int startY = (int) Math.floor(shootOrigin.getY() + 0.05);
        for (int dy = 0; dy <= 4; dy++) {
            var block = world.getBlockAt(bx, startY - dy, bz);
            if (block.getType().isAir() || block.isPassable()) continue;
            var box = block.getBoundingBox();
            if (box.getHeight() > 0.05) {
                return box.getMaxY();
            }
            return block.getY() + 1.0;
        }
        return shootOrigin.getY();
    }

    private void configureCommon(LivingEntity living, TeamSide team, TowerRole role) {
        living.setAI(false);
        living.setGravity(false);
        living.setInvulnerable(true);
        living.setCollidable(false);
        living.setSilent(true);
        living.setCanPickupItems(false);
        living.setRemoveWhenFarAway(false);
        living.setPersistent(false);

        EntityEquipment eq = living.getEquipment();
        if (eq == null) return;
        eq.setHelmetDropChance(0f);
        eq.setChestplateDropChance(0f);
        eq.setLeggingsDropChance(0f);
        eq.setBootsDropChance(0f);
        eq.setItemInMainHandDropChance(0f);
        eq.setItemInOffHandDropChance(0f);

        Color color = team.leatherColor();
        eq.setChestplate(dyed(Material.LEATHER_CHESTPLATE, color));
        eq.setLeggings(dyed(Material.LEATHER_LEGGINGS, color));
        eq.setBoots(dyed(Material.LEATHER_BOOTS, color));
        if (role == TowerRole.KING) {
            eq.setHelmet(new ItemStack(Material.GOLDEN_HELMET));
            ItemStack crossbow = new ItemStack(Material.CROSSBOW);
            crossbow.addUnsafeEnchantment(Enchantment.QUICK_CHARGE, 2);
            eq.setItemInMainHand(crossbow);
        } else {
            eq.setHelmet(new ItemStack(Material.IRON_HELMET));
            eq.setItemInMainHand(new ItemStack(Material.BOW));
        }
    }

    public void onKingWakeUp() {
        if (entity == null || !entity.isValid() || anchor == null) return;
        Location loc = entity.getLocation();
        loc.setPitch(0.0f);
        entity.setRotation(loc.getYaw(), 0.0f);
        entity.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, loc.clone().add(0, 1.5, 0), 20, 0.5, 0.5, 0.5, 0.1);
        entity.getWorld().playSound(loc, Sound.ITEM_GOAT_HORN_SOUND_0, 1.2f, 1.0f);
    }

    public void aimAndSwing(Location target) {
        if (entity == null || !entity.isValid()) return;
        Location from = entity.getEyeLocation();
        double dx = target.getX() - from.getX();
        double dy = target.getY() - from.getY();
        double dz = target.getZ() - from.getZ();
        double horiz = Math.hypot(dx, dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
        entity.setRotation(yaw, pitch);
        entity.swingMainHand();
    }

    public Entity entity() {
        return entity;
    }

    public void remove() {
        if (entity != null) {
            if (entity.isValid()) entity.remove();
            entity = null;
        }
    }

    private static ItemStack dyed(Material mat, Color color) {
        ItemStack stack = new ItemStack(mat);
        if (stack.getItemMeta() instanceof LeatherArmorMeta meta) {
            meta.setColor(color);
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
