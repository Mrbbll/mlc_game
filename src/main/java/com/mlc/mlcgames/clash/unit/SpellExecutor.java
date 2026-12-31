package com.mlc.mlcgames.clash.unit;

import com.mlc.mlcgames.clash.card.CardDefinition.SpellSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.UnitSpec;
import com.mlc.mlcgames.clash.card.CardRegistry;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.ClashTower;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** 全数据驱动法术原语与动画执行器（覆盖全部 13 张法术牌，含高空坠落虚拟实体、滚动原木与骷髅海召唤）。 */
public final class SpellExecutor {
    private final JavaPlugin plugin;
    private final UnitRegistry registry;
    private final CardRegistry cardRegistry;
    private final ClashUnitGoal.MatchHooks hooks;

    private com.mlc.mlcgames.clash.packet.VirtualProjectileService virtualProjectiles;

    public SpellExecutor(JavaPlugin plugin, UnitRegistry registry, CardRegistry cardRegistry,
                         ClashUnitGoal.MatchHooks hooks) {
        this.plugin = plugin;
        this.registry = registry;
        this.cardRegistry = cardRegistry;
        this.hooks = hooks;
    }

    public void setVirtualProjectiles(com.mlc.mlcgames.clash.packet.VirtualProjectileService vp) {
        this.virtualProjectiles = vp;
    }

    public void cast(UUID ownerUuid, TeamSide team, SpellSpec s, Location target) {
        World world = target.getWorld();
        if (world == null) return;
        switch (s.kind()) {
            case INSTANT_CIRCLE -> {
                if (s.lightning()) {
                    world.strikeLightningEffect(target);
                }
                applyCircleWave(ownerUuid, team, s, target, s.damage(), s.towerDamage());
            }
            case PROJECTILE_CIRCLE -> {
                long delay = Math.max(1L, Math.round(s.flightSeconds() * 20.0));
                if (s.visualItem() != null) {
                    spawnFallingItemVisual(team, s, target, delay);
                } else if (s.waves() > 1) {
                    spawnArrowVolleyVisual(team, s, target, delay);
                }
                int waves = s.waves();
                double unitDmgPerWave = s.damage() / waves;
                double towerDmgPerWave = s.towerDamage() / waves;
                for (int w = 0; w < waves; w++) {
                    final int waveIdx = w;
                    long t = delay + (long) w * s.waveGapTicks();
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                        if (!hooks.isMatchActive()) return;
                        if (s.waves() > 1 && s.visualItem() == null) {
                            spawnArrowRainImpact(world, target, s.radius());
                        }
                        if (s.visualItem() == Material.FIRE_CHARGE || s.visualItem() == Material.FIREWORK_ROCKET) {
                            world.spawnParticle(Particle.EXPLOSION_EMITTER, target.clone().add(0, 0.8, 0), 1, 0.3, 0.3, 0.3, 0);
                        }
                        if (waveIdx == 0 && s.visualItem() == Material.BARREL) {
                            world.spawnParticle(Particle.BLOCK, target.clone().add(0, 0.6, 0),
                                    20, 0.5, 0.4, 0.5, 0.12, Material.OAK_PLANKS.createBlockData());
                            world.playSound(target, Sound.BLOCK_WOOD_BREAK, 1.1f, 0.85f);
                        }
                        applyCircleWave(ownerUuid, team, s, target, unitDmgPerWave, towerDmgPerWave);
                        // 村民飞桶等落地召唤单位（仅首波触发一次，自动避开主塔/建筑内部防卡住）
                        if (waveIdx == 0 && s.summonCount() > 0 && s.summonUnitId() != null && !s.summonUnitId().isBlank()) {
                            UnitSpec unitSpec = cardRegistry.internalUnit(s.summonUnitId());
                            if (unitSpec != null) {
                                for (int i = 0; i < s.summonCount(); i++) {
                                    double ang = (2.0 * Math.PI * i) / s.summonCount();
                                    Location raw = target.clone().add(Math.cos(ang) * 0.9, 0.0, Math.sin(ang) * 0.9);
                                    Location sp = safeSummonLocation(raw, target.getY());
                                    hooks.spawnUnitFromSpec(ownerUuid, team, s.summonUnitId(), unitSpec, sp, 0);
                                }
                            }
                        }
                    }, t);
                }
            }
            case LINE_ROLL -> launchLineRoll(ownerUuid, team, s, target);
            case ZONE_DOT -> launchZoneDot(ownerUuid, team, s, target);
            case HIGHEST_HP_STRIKE -> castHighestHpStrike(ownerUuid, team, s, target);
        }
    }

    /** 高空斜向坠落放大版虚拟 ItemDisplay（火球/巨型雪球/烟花火箭），落地自动销毁。 */
    private void spawnFallingItemVisual(TeamSide team, SpellSpec s, Location target, long flightTicks) {
        World world = target.getWorld();
        if (world == null) return;
        double backZ = team == TeamSide.RED ? -8.5 : 8.5;
        Location start = target.clone().add(0.0, 17.0, backZ);
        float scale = (float) Math.max(0.8, s.visualScale());
        ItemDisplay display = world.spawn(start, ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(s.visualItem()));
            d.setBillboard(Display.Billboard.FIXED);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(
                    new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()
            ));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.setInvulnerable(true);
        });
        registry.trackEntity(display);
        world.playSound(start, s.sound(), 0.7f, 1.1f);

        int[] tick = {0};
        Runnable[] holder = new Runnable[1];
        holder[0] = () -> {
            if (!display.isValid() || tick[0] >= flightTicks) {
                if (display.isValid()) display.remove();
                registry.untrackEntity(display);
                registry.removeSpellEffect(holder[0]);
                return;
            }
            double t = (double) tick[0] / Math.max(1L, flightTicks);
            double x = start.getX() + (target.getX() - start.getX()) * t;
            double y = start.getY() + (target.getY() + 0.6 - start.getY()) * t;
            double z = start.getZ() + (target.getZ() - start.getZ()) * t;
            Location cur = new Location(world, x, y, z, (float) (tick[0] * 18), (float) (tick[0] * 24));
            display.teleport(cur);
            spawnSafeParticle(world, s.particle(), cur.getX(), cur.getY(), cur.getZ(), 4, 0.25, 0.25, 0.25, 0.02);
            if (s.visualItem() == Material.FIRE_CHARGE) {
                world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, cur, 2, 0.2, 0.2, 0.2, 0.01);
            }
            tick[0]++;
        };
        registry.addSpellEffect(holder[0]);
    }

    /** 万箭齐发高空斜射箭雨尾迹。 */
    private void spawnArrowVolleyVisual(TeamSide team, SpellSpec s, Location target, long flightTicks) {
        World world = target.getWorld();
        if (world == null) return;
        double backZ = team == TeamSide.RED ? -6.0 : 6.0;
        long pre = Math.max(1L, flightTicks - 6L);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!hooks.isMatchActive()) return;
            var rnd = ThreadLocalRandom.current();
            for (int i = 0; i < 18; i++) {
                double ang = rnd.nextDouble() * Math.PI * 2;
                double rad = rnd.nextDouble() * s.radius();
                Location end = target.clone().add(Math.cos(ang) * rad, 0.3, Math.sin(ang) * rad);
                Location start = end.clone().add(0, 12.0, backZ);
                for (int step = 0; step <= 6; step++) {
                    double k = step / 6.0;
                    world.spawnParticle(Particle.CRIT,
                            start.getX() + (end.getX() - start.getX()) * k,
                            start.getY() + (end.getY() - start.getY()) * k,
                            start.getZ() + (end.getZ() - start.getZ()) * k,
                            1, 0, 0, 0, 0);
                }
            }
        }, pre);
    }

    private void spawnArrowRainImpact(World world, Location target, double radius) {
        var rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 14; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            double rad = rnd.nextDouble() * radius;
            world.spawnParticle(Particle.CLOUD,
                    target.getX() + Math.cos(ang) * rad,
                    target.getY() + 0.3,
                    target.getZ() + Math.sin(ang) * rad,
                    1, 0, 0.1, 0, 0.02);
        }
    }

    private void applyCircleWave(UUID ownerUuid, TeamSide team, SpellSpec s, Location center,
                                 double unitDmg, double towerDmg) {
        World world = center.getWorld();
        if (world == null) return;
        spawnRingParticles(world, center, s.radius(), s.particle());
        world.playSound(center, s.sound(), 1.0f, 1.0f);

        int stunTicks = (int) Math.round(s.stunSeconds() * 20);
        int freezeTicks = (int) Math.round(s.freezeSeconds() * 20);
        if (freezeTicks > 0 && virtualProjectiles != null) {
            virtualProjectiles.spawnIceCrystalCluster(center, s.radius(), s.freezeSeconds(), world.getPlayers());
        }
        for (ClashUnit u : registry.unitsInRadius(center.getX(), center.getZ(), s.radius(), team.opposite())) {
            if (s.groundOnly() && u.isAir()) continue;
            if (unitDmg > 0 && u.damage(unitDmg, null, null)) {
                hooks.onUnitKilled(u);
                registry.removeUnit(u);
                continue;
            }
            if (stunTicks > 0) u.applyStun(stunTicks);
            if (freezeTicks > 0) u.applyFreeze(freezeTicks);
            if (s.slowSeconds() > 0 && s.slowRatio() > 0) u.applySlow(s.slowSeconds(), s.slowRatio());
            if (s.knockback() > 0) {
                u.applyKnockback(center, s.knockback(), 0.25);
                registry.updateUnitPosition(u);
            }
            if (s.pullStrength() > 0) {
                Vector pull = center.toVector().subtract(u.location().toVector()).setY(0);
                double dist = pull.length();
                if (dist > 0.25) {
                    double step = Math.min(dist - 0.15, Math.min(2.2, s.pullStrength() * 1.1));
                    pull.normalize().multiply(Math.max(0.0, step));
                    u.teleportTo(u.location().clone().add(pull));
                    registry.updateUnitPosition(u);
                }
            }
        }

        double buildingDmg = unitDmg * s.buildingMultiplier();
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive() || b.team() == team) continue;
            if (b.distanceTo(center) <= s.radius()) {
                if (buildingDmg > 0 && b.damage(buildingDmg)) {
                    hooks.onBuildingDestroyed(b);
                    registry.removeBuilding(b);
                    continue;
                }
                if (stunTicks > 0) b.applyStun(stunTicks);
                if (freezeTicks > 0) b.applyFreeze(freezeTicks);
            }
        }

        for (ClashTower t : hooks.towers()) {
            if (t.isDestroyed() || t.team() == team) continue;
            if (t.distanceTo(center) <= s.radius()) {
                boolean dead = towerDmg > 0 && t.damage(towerDmg);
                if (towerDmg > 0) hooks.onTowerDamaged(ownerUuid, t, dead);
                if (stunTicks > 0) t.applyStun(stunTicks);
                if (freezeTicks > 0) t.applyFreeze(freezeTicks);
            }
        }
    }

    /** 直线滚动原木：横置 BlockDisplay 沿前进方向滚动推进，终点销毁。 */
    private void launchLineRoll(UUID ownerUuid, TeamSide team, SpellSpec s, Location target) {
        Vector dir = new Vector(0, 0, team == TeamSide.RED ? 1 : -1);
        double halfWidth = s.width() * 0.5;
        double length = s.length();
        double speedPerTick = Math.max(0.2, s.speed() / 20.0);
        int totalTicks = (int) Math.ceil(length / speedPerTick);
        Set<UUID> hit = new HashSet<>();

        // 默认兜底使用 OAK_LOG，即使旧 cards.yml 未配置 roll-block 也能看到横置原木滚动
        Material rollMat = s.rollBlock() != null ? s.rollBlock() : Material.OAK_LOG;
        BlockDisplay logDisplay = null;
        if (target.getWorld() != null) {
            float w = (float) Math.max(1.5, s.width());
            var blockData = rollMat.createBlockData();
            if (blockData instanceof org.bukkit.block.data.Orientable orientable) {
                orientable.setAxis(org.bukkit.Axis.X);
            }
            Location spawnLoc = target.clone().add(0, 0.55, 0);
            logDisplay = target.getWorld().spawn(spawnLoc, BlockDisplay.class, d -> {
                d.setBlock(blockData);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTransformation(new Transformation(
                        new Vector3f(-w * 0.5f, -0.45f, -0.45f),
                        new AxisAngle4f(0.0f, 1, 0, 0),
                        new Vector3f(w, 0.9f, 0.9f),
                        new AxisAngle4f()
                ));
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(2);
                d.setTeleportDuration(2);
                d.setPersistent(false);
                d.setInvulnerable(true);
            });
            registry.trackEntity(logDisplay);
        }
        final BlockDisplay activeLog = logDisplay;
        final float logWidth = (float) Math.max(1.5, s.width());
        final double pushTotal = Math.max(2.8, s.knockback());

        int[] tick = {0};
        Runnable[] holder = new Runnable[1];
        holder[0] = () -> {
            if (tick[0] >= totalTicks) {
                if (activeLog != null && activeLog.isValid()) {
                    target.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, activeLog.getLocation(), 10, 0.8, 0.3, 0.3, 0.03);
                    activeLog.remove();
                    registry.untrackEntity(activeLog);
                }
                registry.removeSpellEffect(holder[0]);
                return;
            }
            Location pos = target.clone().add(dir.clone().multiply(tick[0] * speedPerTick));
            if (activeLog != null && activeLog.isValid()) {
                activeLog.teleport(pos.clone().add(0, 0.55, 0));
                float rollAngle = tick[0] * 0.45f * (team == TeamSide.RED ? 1f : -1f);
                activeLog.setInterpolationDelay(0);
                activeLog.setInterpolationDuration(2);
                activeLog.setTransformation(new Transformation(
                        new Vector3f(-logWidth * 0.5f, -0.45f, -0.45f),
                        new AxisAngle4f(rollAngle, 1, 0, 0),
                        new Vector3f(logWidth, 0.9f, 0.9f),
                        new AxisAngle4f()
                ));
            }
            target.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE,
                    pos.clone().add(0, 0.4, 0), 6, halfWidth * 0.6, 0.2, 0.2, 0.02);
            if (tick[0] == 0) target.getWorld().playSound(pos, s.sound(), 1.0f, 0.9f);
            for (ClashUnit u : registry.unitsInRadius(pos.getX(), pos.getZ(), halfWidth + 0.8, team.opposite())) {
                if (s.groundOnly() && u.isAir()) continue;
                if (!hit.add(u.id())) continue;
                if (u.damage(s.damage(), null, null)) {
                    hooks.onUnitKilled(u);
                    registry.removeUnit(u);
                } else {
                    launchDirectionalSlide(u, dir, pushTotal, 6);
                }
            }
            for (ClashTower t : hooks.towers()) {
                if (!t.isDestroyed() && t.team() != team && hit.add(UUID.nameUUIDFromBytes(t.id().getBytes()))
                        && t.distanceTo(pos) <= halfWidth + 0.6) {
                    boolean dead = t.damage(s.towerDamage());
                    hooks.onTowerDamaged(ownerUuid, t, dead);
                }
            }
            tick[0]++;
        };
        registry.addSpellEffect(holder[0]);
    }

    /** 滚木专用强力直线击退滑行（带短暂眩晕、抛起弧线与烟尘拖尾）。 */
    private void launchDirectionalSlide(ClashUnit unit, Vector dir, double totalBlocks, int durationTicks) {
        Vector flatDir = dir.clone().setY(0);
        if (flatDir.lengthSquared() < 1e-4) return;
        flatDir.normalize();
        double stepDist = totalBlocks / Math.max(1, durationTicks);
        unit.applyStun(durationTicks + 4);
        double baseY = unit.location().getY();
        int[] step = {0};
        Runnable[] slide = new Runnable[1];
        slide[0] = () -> {
            if (!unit.isAlive() || step[0] >= durationTicks) {
                if (unit.isAlive()) {
                    Location land = unit.location();
                    land.setY(baseY);
                    unit.teleportTo(land);
                    registry.updateUnitPosition(unit);
                }
                registry.removeSpellEffect(slide[0]);
                return;
            }
            double arc = Math.sin(((step[0] + 1.0) / durationTicks) * Math.PI) * 0.55;
            Location next = unit.location().clone().add(flatDir.getX() * stepDist, 0.0, flatDir.getZ() * stepDist);
            next.setY(baseY + arc);
            unit.teleportTo(next);
            unit.world().spawnParticle(Particle.CLOUD, next.clone().add(0, 0.2, 0), 2, 0.15, 0.08, 0.15, 0.01);
            registry.updateUnitPosition(unit);
            step[0]++;
        };
        registry.addSpellEffect(slide[0]);
    }

    private boolean isInsideStructure(double x, double z, double pad) {
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive()) continue;
            if (Math.hypot(x - b.location().getX(), z - b.location().getZ()) < b.radius() + pad) return true;
        }
        for (ClashTower t : hooks.towers()) {
            if (t.isDestroyed()) continue;
            var hb = t.worldHitbox();
            if (x > hb.getMinX() - pad && x < hb.getMaxX() + pad
                    && z > hb.getMinZ() - pad && z < hb.getMaxZ() + pad) return true;
        }
        return false;
    }

    /** 将法术召唤落点（村民飞桶/墓园）安全推出主塔与部署建筑外缘，并贴合周围地面高度。 */
    private Location safeSummonLocation(Location raw, double fallbackY) {
        World world = raw.getWorld();
        double x = raw.getX();
        double z = raw.getZ();
        double pad = 0.55;
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive()) continue;
            double bx = b.location().getX();
            double bz = b.location().getZ();
            double minR = b.radius() + pad;
            double ox = x - bx, oz = z - bz;
            double dist = Math.hypot(ox, oz);
            if (dist < minR) {
                if (dist < 1e-4) {
                    double ang = ThreadLocalRandom.current().nextDouble() * Math.PI * 2;
                    x = bx + Math.cos(ang) * minR;
                    z = bz + Math.sin(ang) * minR;
                } else {
                    x = bx + (ox / dist) * minR;
                    z = bz + (oz / dist) * minR;
                }
            }
        }
        for (ClashTower t : hooks.towers()) {
            if (t.isDestroyed()) continue;
            var hb = t.worldHitbox();
            double minX = hb.getMinX() - pad, maxX = hb.getMaxX() + pad;
            double minZ = hb.getMinZ() - pad, maxZ = hb.getMaxZ() + pad;
            if (x > minX && x < maxX && z > minZ && z < maxZ) {
                double dL = x - minX, dR = maxX - x, dB = z - minZ, dF = maxZ - z;
                double m = Math.min(Math.min(dL, dR), Math.min(dB, dF));
                if (m == dL) x = minX;
                else if (m == dR) x = maxX;
                else if (m == dB) z = minZ;
                else z = maxZ;
            }
        }
        double y = fallbackY;
        if (world != null) {
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            int startY = (int) Math.floor(fallbackY + 0.75);
            for (int dy = 0; dy <= 16; dy++) {
                var block = world.getBlockAt(bx, startY - dy, bz);
                var type = block.getType();
                if (type.isAir() || block.isPassable() || type == Material.POINTED_DRIPSTONE) continue;
                var box = block.getBoundingBox();
                y = box.getHeight() > 0.05 ? box.getMaxY() : block.getY() + 1.0;
                break;
            }
        }
        return new Location(world, x, y, z);
    }

    /** 持续法术区（含伤害/减速/牵引/狂暴光环 + 骷髅墓园法术破土召唤）。 */
    private void launchZoneDot(UUID ownerUuid, TeamSide team, SpellSpec s, Location center) {
        int totalTicks = Math.max(1, (int) Math.round(s.durationSeconds() * 20.0));
        int pulseCount = Math.max(1, s.ticks());
        int pulseInterval = Math.max(1, totalTicks / pulseCount);
        double dmgPerPulse = s.damage() / pulseCount;
        double towerPerPulse = s.towerDamage() / pulseCount;

        boolean isSummonSpell = s.summonCount() > 0 && s.summonUnitId() != null && !s.summonUnitId().isBlank();
        int summonInterval = isSummonSpell ? Math.max(2, totalTicks / s.summonCount()) : Integer.MAX_VALUE;
        int[] summoned = {0};

        // 持续法术（墓园 / 狂暴龙息 / 滞留剧毒）添加纯发包地面光环，大幅增强战场辨识度
        if (virtualProjectiles != null && center.getWorld() != null) {
            if (isSummonSpell) {
                virtualProjectiles.spawnPotionGroundRing(center, s.radius(),
                        com.github.retrooper.packetevents.protocol.world.states.type.StateTypes.CYAN_STAINED_GLASS,
                        s.durationSeconds(), center.getWorld().getPlayers());
            } else if (s.allyRageBoost() > 0) {
                virtualProjectiles.spawnPotionGroundRing(center, s.radius(),
                        com.github.retrooper.packetevents.protocol.world.states.type.StateTypes.MAGENTA_STAINED_GLASS,
                        s.durationSeconds(), center.getWorld().getPlayers());
            } else if (s.particle() == Particle.WITCH) {
                virtualProjectiles.spawnPotionGroundRing(center, s.radius(),
                        com.github.retrooper.packetevents.protocol.world.states.type.StateTypes.LIME_STAINED_GLASS,
                        s.durationSeconds(), center.getWorld().getPlayers());
            }
        }

        int[] elapsed = {0};
        Runnable[] holder = new Runnable[1];
        holder[0] = () -> {
            if (elapsed[0] >= totalTicks) {
                registry.removeSpellEffect(holder[0]);
                return;
            }
            // 骷髅海法术：旋转灵魂法阵 + 破土钻出小骷髅
            if (isSummonSpell) {
                if (elapsed[0] % 4 == 0) {
                    double angle = elapsed[0] * 0.35;
                    for (int i = 0; i < 4; i++) {
                        double a = angle + i * Math.PI * 0.5;
                        spawnSafeParticle(center.getWorld(), s.particle(),
                                center.getX() + Math.cos(a) * s.radius(),
                                center.getY() + 0.2,
                                center.getZ() + Math.sin(a) * s.radius(),
                                1, 0, 0.05, 0, 0.01);
                    }
                }
                if (summoned[0] < s.summonCount() && elapsed[0] % summonInterval == 0) {
                    UnitSpec unitSpec = cardRegistry.internalUnit(s.summonUnitId());
                    if (unitSpec != null) {
                        var rnd = ThreadLocalRandom.current();
                        Location spawnLoc = null;
                        // 优先采样塔/建筑之外的合法地面点，最多尝试 6 次；全部重叠时强制推至最近外缘
                        for (int attempt = 0; attempt < 6; attempt++) {
                            double ang = rnd.nextDouble() * Math.PI * 2;
                            double rad = Math.sqrt(rnd.nextDouble()) * Math.max(0.5, s.radius() - 0.5);
                            Location candidate = center.clone().add(Math.cos(ang) * rad, 0.0, Math.sin(ang) * rad);
                            if (!isInsideStructure(candidate.getX(), candidate.getZ(), 0.45)) {
                                spawnLoc = safeSummonLocation(candidate, center.getY());
                                break;
                            }
                        }
                        if (spawnLoc == null) {
                            double ang = rnd.nextDouble() * Math.PI * 2;
                            double rad = Math.sqrt(rnd.nextDouble()) * Math.max(0.5, s.radius() - 0.5);
                            spawnLoc = safeSummonLocation(
                                    center.clone().add(Math.cos(ang) * rad, 0.0, Math.sin(ang) * rad), center.getY());
                        }
                        center.getWorld().spawnParticle(Particle.SOUL, spawnLoc.clone().add(0, 0.4, 0), 6, 0.2, 0.3, 0.2, 0.02);
                        center.getWorld().playSound(spawnLoc, s.sound(), 0.5f, 1.0f + rnd.nextFloat() * 0.2f);
                        hooks.spawnUnitFromSpec(ownerUuid, team, s.summonUnitId(), unitSpec, spawnLoc, 0);
                    }
                    summoned[0]++;
                }
                elapsed[0]++;
                return;
            }

            // 友军狂暴光环 + 紫红龙息升腾特效
            if (s.allyRageBoost() > 0) {
                if (elapsed[0] % 4 == 0) {
                    var rnd = ThreadLocalRandom.current();
                    double ang = rnd.nextDouble() * Math.PI * 2;
                    double rad = Math.sqrt(rnd.nextDouble()) * s.radius();
                    spawnSafeParticle(center.getWorld(), Particle.DRAGON_BREATH,
                            center.getX() + Math.cos(ang) * rad, center.getY() + 0.4,
                            center.getZ() + Math.sin(ang) * rad, 3, 0.25, 0.5, 0.25, 0.03);
                    center.getWorld().spawnParticle(Particle.PORTAL,
                            center.getX() + Math.cos(ang) * rad, center.getY() + 0.8,
                            center.getZ() + Math.sin(ang) * rad, 2, 0.2, 0.4, 0.2, 0.05);
                }
                for (ClashUnit ally : registry.unitsInRadius(center.getX(), center.getZ(), s.radius(), team)) {
                    ally.applyRage(15, s.allyRageBoost());
                }
                for (ClashTower t : hooks.towers()) {
                    if (!t.isDestroyed() && t.team() == team && t.distanceTo(center) <= s.radius()) {
                        t.applyRage(15, s.allyRageBoost());
                    }
                }
                for (BuildingInstance b : registry.allBuildings()) {
                    if (b.isAlive() && b.team() == team && b.distanceTo(center) <= s.radius()) {
                        b.applyRage(15, s.allyRageBoost());
                    }
                }
            }
            // 滞留剧毒冒泡云雾特效
            if (s.particle() == Particle.WITCH && elapsed[0] % 4 == 0) {
                var rnd = ThreadLocalRandom.current();
                for (int i = 0; i < 3; i++) {
                    double ang = rnd.nextDouble() * Math.PI * 2;
                    double rad = Math.sqrt(rnd.nextDouble()) * s.radius();
                    center.getWorld().spawnParticle(Particle.HAPPY_VILLAGER,
                            center.getX() + Math.cos(ang) * rad, center.getY() + 0.35,
                            center.getZ() + Math.sin(ang) * rad, 2, 0.25, 0.25, 0.25, 0.02);
                    center.getWorld().spawnParticle(Particle.WITCH,
                            center.getX() + Math.cos(ang) * rad, center.getY() + 0.65,
                            center.getZ() + Math.sin(ang) * rad, 2, 0.2, 0.3, 0.2, 0.03);
                }
            }
            // 风弹旋涡：持续强力向中心牵引敌军（每 2 tick 拉扯一次，不会来回过冲）+ 螺旋风涡粒子
            if (s.pullStrength() > 0) {
                if (elapsed[0] % 2 == 0) {
                    double perPull = Math.max(0.28, Math.min(0.6, s.pullStrength() * 0.32));
                    for (ClashUnit u : registry.unitsInRadius(center.getX(), center.getZ(), s.radius(), team.opposite())) {
                        if (s.groundOnly() && u.isAir()) continue;
                        Vector pull = center.toVector().subtract(u.location().toVector()).setY(0);
                        double dist = pull.length();
                        if (dist > 0.35) {
                            double step = Math.min(dist - 0.2, perPull);
                            pull.normalize().multiply(step);
                            u.teleportTo(u.location().clone().add(pull));
                            registry.updateUnitPosition(u);
                        }
                    }
                }
                if (elapsed[0] % 3 == 0) {
                    double spiral = elapsed[0] * 0.5;
                    double rad = s.radius() * (1.0 - (elapsed[0] % 15) / 15.0);
                    for (int i = 0; i < 3; i++) {
                        double a = spiral + i * (Math.PI * 2 / 3);
                        center.getWorld().spawnParticle(Particle.CLOUD,
                                center.getX() + Math.cos(a) * rad,
                                center.getY() + 0.5,
                                center.getZ() + Math.sin(a) * rad,
                                1, 0, 0.02, 0, 0.01);
                    }
                }
            }
            if (elapsed[0] % pulseInterval == 0) {
                applyCircleWave(ownerUuid, team, s, center, dmgPerPulse, towerPerPulse);
            } else if (elapsed[0] % 6 == 0) {
                spawnRingParticles(center.getWorld(), center, s.radius(), s.particle());
            }
            elapsed[0]++;
        };
        registry.addSpellEffect(holder[0]);
    }

    private void castHighestHpStrike(UUID ownerUuid, TeamSide team, SpellSpec s, Location center) {
        record Target(double hp, Runnable hit) {}
        List<Target> candidates = new ArrayList<>();
        int stunTicks = (int) Math.round(s.stunSeconds() * 20);

        for (ClashUnit u : registry.unitsInRadius(center.getX(), center.getZ(), s.radius(), team.opposite())) {
            candidates.add(new Target(u.effectiveHp(), () -> {
                center.getWorld().strikeLightningEffect(u.location());
                if (u.damage(s.damage(), null, null)) {
                    hooks.onUnitKilled(u);
                    registry.removeUnit(u);
                } else if (stunTicks > 0) u.applyStun(stunTicks);
            }));
        }
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive() || b.team() == team || b.distanceTo(center) > s.radius()) continue;
            candidates.add(new Target(b.hp(), () -> {
                center.getWorld().strikeLightningEffect(b.location());
                if (b.damage(s.damage())) {
                    hooks.onBuildingDestroyed(b);
                    registry.removeBuilding(b);
                } else if (stunTicks > 0) b.applyStun(stunTicks);
            }));
        }
        for (ClashTower t : hooks.towers()) {
            if (t.isDestroyed() || t.team() == team || t.distanceTo(center) > s.radius()) continue;
            candidates.add(new Target(t.hp(), () -> {
                center.getWorld().strikeLightningEffect(t.centerLocation());
                boolean dead = t.damage(s.towerDamage());
                hooks.onTowerDamaged(ownerUuid, t, dead);
                if (stunTicks > 0) t.applyStun(stunTicks);
            }));
        }
        candidates.sort(Comparator.comparingDouble(Target::hp).reversed());
        int strikes = Math.min(s.targets(), candidates.size());
        for (int i = 0; i < strikes; i++) candidates.get(i).hit().run();
        center.getWorld().playSound(center, s.sound(), 1.2f, 1.0f);
    }

    private static void spawnRingParticles(World world, Location center, double radius, Particle particle) {
        int points = Math.max(8, (int) Math.round(radius * 6));
        for (int i = 0; i < points; i++) {
            double angle = (2.0 * Math.PI * i) / points;
            spawnSafeParticle(world, particle,
                    center.getX() + Math.cos(angle) * radius,
                    center.getY() + 0.3,
                    center.getZ() + Math.sin(angle) * radius,
                    1, 0, 0, 0, 0);
        }
    }

    /** 兼容 Paper 26.3 带必需数据参数的粒子（如 DRAGON_BREATH 需要 Float、BLOCK 需要 BlockData 等）。 */
    private static void spawnSafeParticle(World world, Particle particle,
                                          double x, double y, double z,
                                          int count, double ox, double oy, double oz, double extra) {
        Class<?> dataType = particle.getDataType();
        if (dataType == Void.class) {
            world.spawnParticle(particle, x, y, z, count, ox, oy, oz, extra);
        } else if (dataType == Float.class) {
            world.spawnParticle(particle, x, y, z, count, ox, oy, oz, extra, 1.0f);
        } else if (dataType == org.bukkit.block.data.BlockData.class) {
            world.spawnParticle(particle, x, y, z, count, ox, oy, oz, extra, Material.OAK_LOG.createBlockData());
        } else if (dataType == org.bukkit.Particle.DustOptions.class) {
            world.spawnParticle(particle, x, y, z, count, ox, oy, oz, extra,
                    new org.bukkit.Particle.DustOptions(org.bukkit.Color.FUCHSIA, 1.2f));
        } else if (dataType == org.bukkit.Color.class) {
            world.spawnParticle(particle, x, y, z, count, ox, oy, oz, extra, org.bukkit.Color.FUCHSIA);
        } else {
            world.spawnParticle(Particle.WITCH, x, y, z, count, ox, oy, oz, extra);
        }
    }
}
