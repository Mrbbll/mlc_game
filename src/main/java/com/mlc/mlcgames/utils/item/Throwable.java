package com.mlc.mlcgames.utils.item;

import org.bukkit.*;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.zombieday.Item.grenade;

public class Throwable {
    public static void throwgrenade(Player player){
        // 在玩家眼睛位置稍前生成一个物品实体作为手榴弹
        Location spawnLoc = player.getEyeLocation().add(player.getLocation().getDirection().multiply(0.5));
        Item grenadeEntity = player.getWorld().dropItem(spawnLoc, grenade);
        grenadeEntity.setPickupDelay(Integer.MAX_VALUE);  // 防止被捡起
        grenadeEntity.setVelocity(player.getLocation().getDirection().multiply(0.8)); // 投掷速度

        // 启动爆炸计时器
        new GrenadeFuseTask(grenadeEntity, player).runTaskTimer(instance, 0, 20);
    }

    public static class GrenadeFuseTask extends BukkitRunnable {

        private final Item grenade;
        private final Player thrower;
        private int ticksLeft = 3; // 3秒

        public GrenadeFuseTask(Item grenadeEntity, Player thrower) {
            this.grenade = grenadeEntity;
            this.thrower = thrower;
        }

        @Override
        public void run() {
            // 手榴弹可能已消失（如服务器重启或未知原因）
            if (grenade == null || !grenade.isValid()) {
                cancel();
                return;
            }

            if (ticksLeft <= 0) {
                explode(grenade, thrower, 8.0, 80.0);
                cancel();
                return;
            }

            //倒计时提示音效粒子
            grenade.getWorld().playSound(grenade.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 2.0f);
            ticksLeft--;
        }
    }

    public static void explode(Entity grenade, Entity thrower, Double range, Double damage) {
        explode(grenade, thrower, range, damage, true);
    }

    public static void explode(Entity grenade, Entity thrower, Double range, Double damage, boolean hurtPlayers) {
        Location loc = grenade.getLocation();
        grenade.remove(); // 移除手榴弹实体

        // 播放爆炸特效
        World world = loc.getWorld();

        world.spawnParticle(Particle.EXPLOSION_EMITTER, loc, 1, 0, 0, 0, 0);

        world.spawnParticle(Particle.EXPLOSION, loc, 5, 2.5, 2.5, 2.5, 0.1);

        world.spawnParticle(Particle.FLAME, loc, 30, 1.5, 1.5, 1.5, 0.05);
        world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.1f);

        double explosionRadius = range;
        double maxDamage = damage;

        // 获取范围内的所有生物（根据参数决定是否误伤玩家）
        for (LivingEntity entity : loc.getNearbyLivingEntities(explosionRadius)) {
            if (!hurtPlayers && entity instanceof Player) {
                continue;
            }

            // 计算距离因子（线性衰减：边缘伤害为0）
            double distance = entity.getLocation().distance(loc);
            double damageFactor = 1.0 - (distance / explosionRadius); // 0.0 到 1.0
            damageFactor = Math.max(0.0, damageFactor);
            double finalDamage = maxDamage * damageFactor;

            if (finalDamage <= 0) continue;

            // 使用 DamageSource 包装伤害
            DamageSource source = DamageSource.builder(DamageType.EXPLOSION)
                    .withDirectEntity(thrower)         // 来源是投掷者
                    .withDamageLocation(loc)
                    .build();

            entity.damage(finalDamage, source);
        }
    }

    public static void explodeAt(Location loc, Entity thrower, double range, double damage, boolean hurtPlayers) {
        World world = loc.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.EXPLOSION_EMITTER, loc, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.EXPLOSION, loc, 5, 2.0, 1.5, 2.0, 0.08);
        world.spawnParticle(Particle.FLAME, loc, 24, 1.2, 1.0, 1.2, 0.04);
        world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.6f);

        for (LivingEntity entity : loc.getNearbyLivingEntities(range)) {
            if (!hurtPlayers && entity instanceof Player) {
                continue;
            }
            double distance = entity.getLocation().distance(loc);
            double damageFactor = Math.max(0.0, 1.0 - (distance / range));
            double finalDamage = damage * damageFactor;
            if (finalDamage <= 0) continue;

            DamageSource source = DamageSource.builder(DamageType.EXPLOSION)
                    .withDirectEntity(thrower)
                    .withDamageLocation(loc)
                    .build();
            entity.damage(finalDamage, source);
        }
    }
}
