package com.mlc.mlcgames.zombieday.tactical;

import com.mlc.mlcgames.utils.item.Throwable;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.listener.EntityListener;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

/** 僵尸末日战术道具管理器：火防线、减速铁丝网、地雷、燃烧瓶火圈、自动炮台与货币工具。 */
public final class TacticalManager {
    public static final NamespacedKey MOLOTOV_PROJECTILE_KEY = new NamespacedKey(instance, "zombieday_molotov");
    public static final NamespacedKey TURRET_ENTITY_KEY = new NamespacedKey(instance, "zombieday_turret");

    private static final List<FireTrap> fireTraps = new ArrayList<>();
    private static final List<CobwebTrap> cobwebTraps = new ArrayList<>();
    private static final List<LandmineTrap> landmines = new ArrayList<>();
    private static final List<FireZone> fireZones = new ArrayList<>();
    private static final List<TurretUnit> turrets = new ArrayList<>();

    private static BukkitTask tickTask;
    private static int tickCounter = 0;

    private TacticalManager() {}

    public static void startLoop() {
        stopLoop();
        tickCounter = 0;
        tickTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!Zombiedaygame.isstart) {
                    stopLoop();
                    return;
                }
                tickCounter++;
                tickFireTraps();
                tickCobwebTraps();
                tickLandmines();
                tickFireZones();
                tickTurrets();
            }
        }.runTaskTimer(instance, 10L, 10L);
    }

    public static void stopLoop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
    }

    public static void clearAll() {
        stopLoop();
        for (FireTrap trap : fireTraps) {
            trap.restoreBlock();
        }
        fireTraps.clear();
        for (CobwebTrap trap : cobwebTraps) {
            trap.restoreBlock();
        }
        cobwebTraps.clear();
        for (LandmineTrap mine : landmines) {
            mine.restoreBlock();
        }
        landmines.clear();
        fireZones.clear();
        for (TurretUnit turret : turrets) {
            turret.cleanup();
        }
        turrets.clear();
    }

    public static boolean deployFireTrap(Player owner, Block targetBlock) {
        if (!canPlaceAt(targetBlock)) return false;
        BlockData previous = targetBlock.getBlockData().clone();
        targetBlock.setType(Material.CAMPFIRE, false);
        long expireAt = System.currentTimeMillis() + Zombiedaygame.campfireDurationSeconds * 1000L;
        fireTraps.add(new FireTrap(targetBlock.getLocation(), previous, owner.getUniqueId(), expireAt, 30));
        targetBlock.getWorld().playSound(targetBlock.getLocation(), Sound.ITEM_FLINTANDSTEEL_USE, 1.0f, 1.0f);
        owner.sendActionBar(miniMessage.deserialize("<b><#ff7722>已部署火防线（" + Zombiedaygame.campfireDurationSeconds + "s）</b>"));
        return true;
    }

    public static boolean deployCobwebTrap(Player owner, Block targetBlock) {
        if (!canPlaceAt(targetBlock)) return false;
        BlockData previous = targetBlock.getBlockData().clone();
        targetBlock.setType(Material.COBWEB, false);
        // 不会自动消失，耐久按僵尸减速总时长消耗：40 次 * 10 tick = 20 秒
        cobwebTraps.add(new CobwebTrap(targetBlock.getLocation(), previous, 40));
        targetBlock.getWorld().playSound(targetBlock.getLocation(), Sound.BLOCK_WOOL_PLACE, 1.0f, 1.3f);
        owner.sendActionBar(miniMessage.deserialize("<b><#d9e6ff>已放置蜘蛛网（减速耐久 20s，可用剑拆除）</b>"));
        return true;
    }

    /** 玩家用剑拆除蜘蛛网时调用，移除记录并清理方块。 */
    public static boolean breakCobwebTrapAt(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        Iterator<CobwebTrap> it = cobwebTraps.iterator();
        while (it.hasNext()) {
            CobwebTrap trap = it.next();
            if (trap.loc.getWorld() == loc.getWorld()
                    && trap.loc.getBlockX() == loc.getBlockX()
                    && trap.loc.getBlockY() == loc.getBlockY()
                    && trap.loc.getBlockZ() == loc.getBlockZ()) {
                it.remove();
                return true;
            }
        }
        return false;
    }

    public static boolean deployLandmine(Player owner, Block targetBlock) {
        if (!canPlaceAt(targetBlock)) return false;
        BlockData previous = targetBlock.getBlockData().clone();
        targetBlock.setType(Material.HEAVY_WEIGHTED_PRESSURE_PLATE, false);
        long armedAt = System.currentTimeMillis() + 1000L;
        landmines.add(new LandmineTrap(targetBlock.getLocation(), previous, owner.getUniqueId(), armedAt));
        targetBlock.getWorld().playSound(targetBlock.getLocation(), Sound.BLOCK_METAL_PRESSURE_PLATE_CLICK_ON, 1.0f, 0.8f);
        owner.sendActionBar(miniMessage.deserialize("<b><#ff4444>已埋设地雷（1秒后激活）</b>"));
        return true;
    }

    public static boolean deployTurret(Player owner, Block targetBlock) {
        if (!canPlaceAt(targetBlock)) return false;
        World world = targetBlock.getWorld();

        // 无碰撞箱设计：用 BlockDisplay 展示底座方块，ArmorStand 设置 marker=true
        Location baseEntityLoc = targetBlock.getLocation().add(0.5, 0.0, 0.5);
        BlockDisplay baseDisplay = (BlockDisplay) world.spawnEntity(baseEntityLoc, EntityType.BLOCK_DISPLAY);
        baseDisplay.setBlock(Material.IRON_BLOCK.createBlockData());
        baseDisplay.setTransformation(new Transformation(
                new Vector3f(-0.35f, 0.0f, -0.35f),
                new AxisAngle4f(),
                new Vector3f(0.7f, 0.25f, 0.7f),
                new AxisAngle4f()
        ));
        baseDisplay.setPersistent(false);
        baseDisplay.getPersistentDataContainer().set(TURRET_ENTITY_KEY, PersistentDataType.BYTE, (byte) 1);

        Location headLoc = targetBlock.getLocation().add(0.5, 0.2, 0.5);
        ArmorStand stand = (ArmorStand) world.spawnEntity(headLoc, EntityType.ARMOR_STAND);
        stand.setSmall(true);
        stand.setInvisible(true);
        stand.setGravity(false);
        stand.setMarker(true);
        stand.setInvulnerable(true);
        stand.setBasePlate(false);
        stand.setCanPickupItems(false);
        stand.getEquipment().setHelmet(new ItemStack(Material.DISPENSER));
        stand.addEquipmentLock(EquipmentSlot.HEAD, ArmorStand.LockType.REMOVING_OR_CHANGING);
        stand.customName(miniMessage.deserialize("<#55e6ff><b>自动炮台</b> <gray>(" + Zombiedaygame.turretDurationSeconds + "s)</gray>"));
        stand.setCustomNameVisible(true);
        stand.getPersistentDataContainer().set(TURRET_ENTITY_KEY, PersistentDataType.BYTE, (byte) 1);

        long expireAt = System.currentTimeMillis() + Zombiedaygame.turretDurationSeconds * 1000L;
        turrets.add(new TurretUnit(targetBlock.getLocation(), baseDisplay, stand, owner.getUniqueId(), expireAt));
        world.playSound(headLoc, Sound.BLOCK_ANVIL_PLACE, 0.9f, 1.4f);
        owner.sendActionBar(miniMessage.deserialize("<b><#55e6ff>已架设自动炮台（" + Zombiedaygame.turretDurationSeconds + "s）</b>"));
        return true;
    }

    public static void throwMolotov(Player player) {
        Vector dir = player.getEyeLocation().getDirection().normalize().multiply(1.1);
        Snowball bottle = player.launchProjectile(Snowball.class, dir);
        bottle.setItem(new ItemStack(Material.FIRE_CHARGE));
        bottle.getPersistentDataContainer().set(MOLOTOV_PROJECTILE_KEY, PersistentDataType.BYTE, (byte) 1);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.9f, 1.1f);
    }

    public static void spawnFireZone(Location loc, UUID ownerId) {
        World world = loc.getWorld();
        if (world == null) return;
        world.playSound(loc, Sound.BLOCK_GLASS_BREAK, 1.0f, 0.9f);
        world.playSound(loc, Sound.ITEM_FIRECHARGE_USE, 1.0f, 0.8f);
        world.spawnParticle(Particle.FLAME, loc, 40, 1.5, 0.3, 1.5, 0.05);
        long expireAt = System.currentTimeMillis() + 8_000L;
        fireZones.add(new FireZone(loc.clone(), ownerId, expireAt, 3.5));
    }

    public static boolean isTurretEntity(Entity entity) {
        return entity != null && entity.getPersistentDataContainer().has(TURRET_ENTITY_KEY, PersistentDataType.BYTE);
    }

    /** 统计玩家背包中的绿宝石总数。 */
    public static int countEmerald(Player player) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && stack.getType() == Material.EMERALD) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    /** 从玩家背包中扣除指定数量的绿宝石。 */
    public static boolean consumeEmerald(Player player, int cost) {
        if (cost <= 0) return true;
        if (countEmerald(player) < cost) return false;
        int remaining = cost;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack stack = contents[i];
            if (stack != null && stack.getType() == Material.EMERALD) {
                int amt = stack.getAmount();
                if (amt > remaining) {
                    stack.setAmount(amt - remaining);
                    player.getInventory().setItem(i, stack);
                    remaining = 0;
                } else {
                    remaining -= amt;
                    player.getInventory().setItem(i, null);
                }
            }
        }
        return remaining == 0;
    }

    private static boolean canPlaceAt(Block block) {
        if (block == null || block.getWorld() == null) return false;
        Material type = block.getType();
        if (!type.isAir() && type != Material.SHORT_GRASS && type != Material.TALL_GRASS && type != Material.SNOW) {
            return false;
        }
        Block below = block.getRelative(0, -1, 0);
        return below.getType().isSolid();
    }

    private static boolean isEnemyZombie(Entity entity) {
        return entity instanceof Zombie zombie
                && zombie.isValid()
                && !zombie.getPersistentDataContainer().has(EntityListener.REVIVE_TARGET_KEY, PersistentDataType.STRING);
    }

    private static void damageZombie(Zombie zombie, double damage, UUID ownerId, Location loc, DamageType type) {
        Entity owner = ownerId != null ? org.bukkit.Bukkit.getEntity(ownerId) : null;
        DamageSource.Builder builder = DamageSource.builder(type).withDamageLocation(loc);
        if (owner != null) {
            builder.withDirectEntity(owner);
        }
        zombie.damage(damage, builder.build());
    }

    private static void tickFireTraps() {
        long now = System.currentTimeMillis();
        Iterator<FireTrap> it = fireTraps.iterator();
        while (it.hasNext()) {
            FireTrap trap = it.next();
            if (now >= trap.expireAt || trap.remainingTriggers <= 0 || trap.loc.getWorld() == null) {
                trap.restoreBlock();
                it.remove();
                continue;
            }
            Location center = trap.loc.clone().add(0.5, 0.5, 0.5);
            trap.loc.getWorld().spawnParticle(Particle.FLAME, center, 4, 0.5, 0.2, 0.5, 0.01);
            boolean hitAny = false;
            for (Entity entity : center.getNearbyEntities(1.8, 1.5, 1.8)) {
                if (isEnemyZombie(entity)) {
                    Zombie zombie = (Zombie) entity;
                    zombie.setFireTicks(Math.max(zombie.getFireTicks(), 80));
                    damageZombie(zombie, 4.0, trap.ownerId, center, DamageType.ON_FIRE);
                    hitAny = true;
                }
            }
            if (hitAny) {
                trap.remainingTriggers--;
            }
        }
    }

    private static void tickCobwebTraps() {
        Iterator<CobwebTrap> it = cobwebTraps.iterator();
        while (it.hasNext()) {
            CobwebTrap trap = it.next();
            if (trap.loc.getWorld() == null || trap.loc.getBlock().getType() != Material.COBWEB) {
                it.remove();
                continue;
            }
            if (trap.remainingSlowTicks <= 0) {
                trap.loc.getWorld().playSound(trap.loc, Sound.BLOCK_WOOL_BREAK, 0.9f, 1.0f);
                trap.restoreBlock();
                it.remove();
                continue;
            }
            Location center = trap.loc.clone().add(0.5, 0.5, 0.5);
            boolean slowedAny = false;
            for (Entity entity : center.getNearbyEntities(1.2, 1.2, 1.2)) {
                if (isEnemyZombie(entity)) {
                    ((Zombie) entity).addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 2, true, false));
                    slowedAny = true;
                }
            }
            if (slowedAny) {
                trap.remainingSlowTicks--;
                trap.loc.getWorld().spawnParticle(Particle.DUST, center, 4, 0.35, 0.25, 0.35,
                        new Particle.DustOptions(Color.fromRGB(220, 235, 255), 0.7f));
            }
        }
    }

    private static void tickLandmines() {
        long now = System.currentTimeMillis();
        Iterator<LandmineTrap> it = landmines.iterator();
        while (it.hasNext()) {
            LandmineTrap mine = it.next();
            if (mine.loc.getWorld() == null) {
                it.remove();
                continue;
            }
            Location center = mine.loc.clone().add(0.5, 0.25, 0.5);
            if (now < mine.armedAt) {
                continue;
            }
            if (tickCounter % 2 == 0) {
                mine.loc.getWorld().spawnParticle(Particle.DUST, center, 2, 0.1, 0.05, 0.1,
                        new Particle.DustOptions(Color.RED, 0.7f));
            }
            boolean triggered = false;
            for (Entity entity : center.getNearbyEntities(1.5, 1.2, 1.5)) {
                if (isEnemyZombie(entity)) {
                    triggered = true;
                    break;
                }
            }
            if (triggered) {
                mine.restoreBlock();
                Entity owner = mine.ownerId != null ? org.bukkit.Bukkit.getEntity(mine.ownerId) : null;
                Throwable.explodeAt(center, owner, 5.0, 60.0, false);
                it.remove();
            }
        }
    }

    private static void tickFireZones() {
        long now = System.currentTimeMillis();
        Iterator<FireZone> it = fireZones.iterator();
        while (it.hasNext()) {
            FireZone zone = it.next();
            if (now >= zone.expireAt || zone.center.getWorld() == null) {
                it.remove();
                continue;
            }
            World world = zone.center.getWorld();
            world.spawnParticle(Particle.FLAME, zone.center, 18, zone.radius * 0.55, 0.2, zone.radius * 0.55, 0.02);
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, zone.center, 4, zone.radius * 0.4, 0.3, zone.radius * 0.4, 0.01);
            for (Entity entity : zone.center.getNearbyEntities(zone.radius, 2.0, zone.radius)) {
                if (isEnemyZombie(entity)) {
                    Zombie zombie = (Zombie) entity;
                    zombie.setFireTicks(Math.max(zombie.getFireTicks(), 80));
                    damageZombie(zombie, 5.0, zone.ownerId, zone.center, DamageType.ON_FIRE);
                }
            }
        }
    }

    private static void tickTurrets() {
        long now = System.currentTimeMillis();
        Iterator<TurretUnit> it = turrets.iterator();
        while (it.hasNext()) {
            TurretUnit turret = it.next();
            if (now >= turret.expireAt || !turret.stand.isValid() || turret.baseLoc.getWorld() == null) {
                turret.cleanup();
                it.remove();
                continue;
            }
            long remainSec = Math.max(1L, (turret.expireAt - now + 999L) / 1000L);
            turret.stand.customName(miniMessage.deserialize("<#55e6ff><b>自动炮台</b> <gray>(" + remainSec + "s)</gray>"));

            Location muzzle = turret.stand.getLocation().add(0, 0.7, 0);
            Zombie target = findNearestZombie(muzzle, Zombiedaygame.turretRange);
            if (target == null) continue;

            Location targetPoint = target.getLocation().add(0, target.getHeight() * 0.6, 0);
            Vector dir = targetPoint.toVector().subtract(muzzle.toVector());
            double dist = dir.length();
            if (dist > 0.01) {
                Location look = muzzle.clone().setDirection(dir);
                turret.stand.setRotation(look.getYaw(), 0f);
                Vector step = dir.normalize();
                World world = muzzle.getWorld();
                for (double d = 0.5; d <= dist; d += 0.9) {
                    world.spawnParticle(Particle.CRIT, muzzle.clone().add(step.clone().multiply(d)), 1, 0, 0, 0, 0);
                }
                world.playSound(muzzle, Sound.ENTITY_ARROW_SHOOT, 0.8f, 1.8f);
            }
            damageZombie(target, Zombiedaygame.turretDamage, turret.ownerId, muzzle, DamageType.ARROW);
        }
    }

    private static Zombie findNearestZombie(Location origin, double range) {
        World world = origin.getWorld();
        if (world == null) return null;
        Zombie best = null;
        double bestSq = range * range;
        for (Entity entity : origin.getNearbyEntities(range, range, range)) {
            if (!isEnemyZombie(entity)) continue;
            Zombie candidate = (Zombie) entity;
            Location targetPoint = candidate.getLocation().add(0, candidate.getHeight() * 0.6, 0);
            double sq = targetPoint.distanceSquared(origin);
            if (sq >= bestSq) continue;
            // 视线遮挡检测：避免自动炮台隔墙锁敌
            double dist = Math.sqrt(sq);
            if (dist > 0.1) {
                Vector dir = targetPoint.toVector().subtract(origin.toVector()).normalize();
                if (world.rayTraceBlocks(origin, dir, dist, FluidCollisionMode.NEVER, true) != null) {
                    continue;
                }
            }
            bestSq = sq;
            best = candidate;
        }
        return best;
    }

    private static final class FireTrap {
        final Location loc;
        final BlockData previous;
        final UUID ownerId;
        final long expireAt;
        int remainingTriggers;

        FireTrap(Location loc, BlockData previous, UUID ownerId, long expireAt, int remainingTriggers) {
            this.loc = loc;
            this.previous = previous;
            this.ownerId = ownerId;
            this.expireAt = expireAt;
            this.remainingTriggers = remainingTriggers;
        }

        void restoreBlock() {
            if (loc.getWorld() != null) {
                loc.getBlock().setBlockData(previous, false);
            }
        }
    }

    private static final class CobwebTrap {
        final Location loc;
        final BlockData previous;
        int remainingSlowTicks;

        CobwebTrap(Location loc, BlockData previous, int remainingSlowTicks) {
            this.loc = loc;
            this.previous = previous;
            this.remainingSlowTicks = remainingSlowTicks;
        }

        void restoreBlock() {
            if (loc.getWorld() != null) {
                loc.getBlock().setBlockData(previous, false);
            }
        }
    }

    private static final class LandmineTrap {
        final Location loc;
        final BlockData previous;
        final UUID ownerId;
        final long armedAt;

        LandmineTrap(Location loc, BlockData previous, UUID ownerId, long armedAt) {
            this.loc = loc;
            this.previous = previous;
            this.ownerId = ownerId;
            this.armedAt = armedAt;
        }

        void restoreBlock() {
            if (loc.getWorld() != null) {
                loc.getBlock().setBlockData(previous, false);
            }
        }
    }

    private static final class FireZone {
        final Location center;
        final UUID ownerId;
        final long expireAt;
        final double radius;

        FireZone(Location center, UUID ownerId, long expireAt, double radius) {
            this.center = center;
            this.ownerId = ownerId;
            this.expireAt = expireAt;
            this.radius = radius;
        }
    }

    private static final class TurretUnit {
        final Location baseLoc;
        final BlockDisplay baseDisplay;
        final ArmorStand stand;
        final UUID ownerId;
        final long expireAt;

        TurretUnit(Location baseLoc, BlockDisplay baseDisplay, ArmorStand stand, UUID ownerId, long expireAt) {
            this.baseLoc = baseLoc;
            this.baseDisplay = baseDisplay;
            this.stand = stand;
            this.ownerId = ownerId;
            this.expireAt = expireAt;
        }

        void cleanup() {
            if (baseDisplay != null && baseDisplay.isValid()) {
                baseDisplay.remove();
            }
            if (stand != null && stand.isValid()) {
                stand.remove();
            }
        }
    }
}
