package com.mlc.mlcgames.clash.unit;

import com.mlc.mlcgames.clash.card.CardDefinition.SpellSpec;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.ClashTower;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 全数据驱动 5 种法术原语执行器（覆盖全部 12 张法术牌）。 */
public final class SpellExecutor {
    private final JavaPlugin plugin;
    private final UnitRegistry registry;
    private final ClashUnitGoal.MatchHooks hooks;

    public SpellExecutor(JavaPlugin plugin, UnitRegistry registry, ClashUnitGoal.MatchHooks hooks) {
        this.plugin = plugin;
        this.registry = registry;
        this.hooks = hooks;
    }

    public void cast(UUID ownerUuid, TeamSide team, SpellSpec s, Location target) {
        World world = target.getWorld();
        if (world == null) return;
        switch (s.kind()) {
            case INSTANT_CIRCLE -> applyCircleWave(ownerUuid, team, s, target, s.damage(), s.towerDamage());
            case PROJECTILE_CIRCLE -> {
                long delay = Math.max(1L, Math.round(s.flightSeconds() * 20.0));
                int waves = s.waves();
                double unitDmgPerWave = s.damage() / waves;
                double towerDmgPerWave = s.towerDamage() / waves;
                for (int w = 0; w < waves; w++) {
                    long t = delay + (long) w * s.waveGapTicks();
                    plugin.getServer().getScheduler().runTaskLater(plugin,
                            () -> applyCircleWave(ownerUuid, team, s, target, unitDmgPerWave, towerDmgPerWave), t);
                }
            }
            case LINE_ROLL -> launchLineRoll(ownerUuid, team, s, target);
            case ZONE_DOT -> launchZoneDot(ownerUuid, team, s, target);
            case HIGHEST_HP_STRIKE -> castHighestHpStrike(ownerUuid, team, s, target);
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
        for (ClashUnit u : registry.unitsInRadius(center.getX(), center.getZ(), s.radius(), team.opposite())) {
            if (s.groundOnly() && u.isAir()) continue;
            if (unitDmg > 0 && u.damage(unitDmg, null, null)) {
                registry.removeUnit(u);
                continue;
            }
            if (stunTicks > 0) u.applyStun(stunTicks);
            if (freezeTicks > 0) u.applyFreeze(freezeTicks);
            if (s.slowSeconds() > 0 && s.slowRatio() > 0) u.applySlow(s.slowSeconds(), s.slowRatio());
            if (s.knockback() > 0) u.applyKnockback(center, s.knockback(), 0.25);
            if (s.pullStrength() > 0) {
                Vector pull = center.toVector().subtract(u.location().toVector()).setY(0);
                if (pull.lengthSquared() > 0.04) {
                    pull.normalize().multiply(Math.min(0.65, s.pullStrength() * 0.45));
                    u.mount().teleport(u.location().clone().add(pull));
                    registry.updateUnitPosition(u);
                }
            }
        }

        double buildingDmg = unitDmg * s.buildingMultiplier();
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive() || b.team() == team) continue;
            if (b.distanceTo(center) <= s.radius()) {
                if (buildingDmg > 0 && b.damage(buildingDmg)) {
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

    private void launchLineRoll(UUID ownerUuid, TeamSide team, SpellSpec s, Location target) {
        Vector dir = new Vector(0, 0, team == TeamSide.RED ? 1 : -1);
        double halfWidth = s.width() * 0.5;
        double length = s.length();
        double speedPerTick = Math.max(0.2, s.speed() / 20.0);
        int totalTicks = (int) Math.ceil(length / speedPerTick);
        Set<UUID> hit = new HashSet<>();

        int[] tick = {0};
        Runnable[] holder = new Runnable[1];
        holder[0] = () -> {
            if (tick[0] >= totalTicks) {
                registry.removeSpellEffect(holder[0]);
                return;
            }
            Location pos = target.clone().add(dir.clone().multiply(tick[0] * speedPerTick));
            target.getWorld().spawnParticle(s.particle() == Particle.BLOCK ? Particle.CAMPFIRE_COSY_SMOKE : s.particle(),
                    pos.clone().add(0, 0.4, 0), 6, halfWidth * 0.6, 0.2, 0.2, 0.02);
            if (tick[0] == 0) target.getWorld().playSound(pos, s.sound(), 1.0f, 0.9f);
            for (ClashUnit u : registry.unitsInRadius(pos.getX(), pos.getZ(), halfWidth + 0.8, team.opposite())) {
                if (s.groundOnly() && u.isAir()) continue;
                if (!hit.add(u.id())) continue;
                if (u.damage(s.damage(), null, null)) registry.removeUnit(u);
                else u.applyKnockback(pos.clone().subtract(dir), s.knockback(), 0.2);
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

    private void launchZoneDot(UUID ownerUuid, TeamSide team, SpellSpec s, Location center) {
        int totalTicks = Math.max(1, (int) Math.round(s.durationSeconds() * 20.0));
        int pulseCount = Math.max(1, s.ticks());
        int pulseInterval = Math.max(1, totalTicks / pulseCount);
        double dmgPerPulse = s.damage() / pulseCount;
        double towerPerPulse = s.towerDamage() / pulseCount;

        int[] elapsed = {0};
        Runnable[] holder = new Runnable[1];
        holder[0] = () -> {
            if (elapsed[0] >= totalTicks) {
                registry.removeSpellEffect(holder[0]);
                return;
            }
            // 友军狂暴光环
            if (s.allyRageBoost() > 0) {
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
                if (u.damage(s.damage(), null, null)) registry.removeUnit(u);
                else if (stunTicks > 0) u.applyStun(stunTicks);
            }));
        }
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive() || b.team() == team || b.distanceTo(center) > s.radius()) continue;
            candidates.add(new Target(b.hp(), () -> {
                center.getWorld().strikeLightningEffect(b.location());
                if (b.damage(s.damage())) registry.removeBuilding(b);
                else if (stunTicks > 0) b.applyStun(stunTicks);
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
            world.spawnParticle(particle,
                    center.getX() + Math.cos(angle) * radius,
                    center.getY() + 0.3,
                    center.getZ() + Math.sin(angle) * radius,
                    1, 0, 0, 0, 0);
        }
    }
}
