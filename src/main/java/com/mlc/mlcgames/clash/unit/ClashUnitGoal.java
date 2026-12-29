package com.mlc.mlcgames.clash.unit;

import com.mlc.mlcgames.clash.card.CardDefinition.TraitSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.UnitSpec;
import com.mlc.mlcgames.clash.card.CardEnums.MoveLayer;
import com.mlc.mlcgames.clash.card.CardEnums.TargetFilter;
import com.mlc.mlcgames.clash.card.CardRegistry;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapTemplate;
import com.mlc.mlcgames.clash.map.MapTemplate.BridgeSpec;
import com.mlc.mlcgames.clash.map.ZoneEvaluator;
import com.mlc.mlcgames.clash.player.ClashPlayer;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.ClashTower;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * 单位/建筑统一分帧 AI 与 Trait 原语执行器。
 * - GROUND 跨河自动选择总路程最短的一座桥（支持任意多桥地图）
 * - GROUND_JUMP_RIVER 允许跳河（地图禁止时自动降级为走桥）
 * - AIR 无视地形直飞
 * - 严禁硬编码单卡 if/else，全部通过 TraitSpec 原语驱动
 */
public final class ClashUnitGoal {
    public interface MatchHooks {
        ClashPlayer findPlayer(UUID uuid);
        void onTowerDamaged(UUID attackerOwner, ClashTower tower, boolean destroyed);
        void spawnUnitFromSpec(UUID ownerUuid, TeamSide team, String cardId, UnitSpec spec, Location loc, int lifetimeTicks);
        Collection<ClashTower> towers();
        boolean isPlayerActive(UUID uuid);
    }

    private final JavaPlugin plugin;
    private final MapTemplate map;
    private final ZoneEvaluator zones;
    private final UnitRegistry registry;
    private final CardRegistry cardRegistry;
    private final MatchHooks hooks;
    private final int evalInterval;

    public ClashUnitGoal(JavaPlugin plugin, MapTemplate map, ZoneEvaluator zones,
                         UnitRegistry registry, CardRegistry cardRegistry, MatchHooks hooks, int evalInterval) {
        this.plugin = plugin;
        this.map = map;
        this.zones = zones;
        this.registry = registry;
        this.cardRegistry = cardRegistry;
        this.hooks = hooks;
        this.evalInterval = Math.max(1, evalInterval);
    }

    public void tickAll(int globalTick) {
        // 1. 单位 AI（分帧错峰评估 + 顺滑移动）
        for (ClashUnit unit : registry.allUnits()) {
            if (!unit.isAlive()) {
                registry.removeUnit(unit);
                continue;
            }
            if (unit.tickTimers()) {
                handleUnitDeath(unit);
                registry.removeUnit(unit);
                continue;
            }
            if (unit.isStunnedOrFrozen()) continue;

            // 烈焰人三连火球连射队列
            if (unit.burstRemainingShots() > 0) {
                if (unit.burstGapTicks() > 0) {
                    unit.setBurstGapTicks(unit.burstGapTicks() - 1);
                } else {
                    fireBurstShot(unit);
                }
            }

            // 苦力怕自爆引信
            if (unit.suicideFuseTicks() > 0 && !unit.suicideTriggered()) {
                unit.setSuicideFuseTicks(unit.suicideFuseTicks() - 1);
                unit.world().spawnParticle(Particle.SMOKE, unit.location().add(0, 1.0, 0), 2, 0.2, 0.2, 0.2, 0.01);
                if (unit.suicideFuseTicks() <= 0) {
                    detonateSuicide(unit);
                    registry.removeUnit(unit);
                }
                continue;
            }

            // 分帧索敌
            if ((globalTick + unit.aiBucket()) % evalInterval == 0 || !hasValidTarget(unit)) {
                acquireTarget(unit);
            }

            // 特技：自愈、召唤、近战咆哮、循声震波
            tickUnitTraits(unit);

            Location targetLoc = targetPoint(unit);
            if (targetLoc == null) continue;
            double dist = targetDistance(unit, targetLoc);

            // 末影人近距触发瞬移
            if (unit.blinkCooldownTicks() == 0 && unit.targetUnit() != null) {
                TraitSpec blink = findTrait(unit.spec().traits(), "BLINK_STRIKE");
                if (blink != null && dist <= blink.dbl("trigger-range", 6.0) && dist > 2.2) {
                    performBlinkStrike(unit, unit.targetUnit(), blink);
                    continue;
                }
            }

            if (dist <= unit.spec().range()) {
                face(unit.mount(), targetLoc);
                if (unit.attackCooldownTicks() == 0) {
                    performAttack(unit);
                }
            } else {
                stepMove(unit, targetLoc);
            }
        }

        // 2. 部署建筑 AI（生命周期衰减 + 攻击 + 产兵 + 个人圣水回复）
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive()) {
                handleBuildingDeath(b);
                registry.removeBuilding(b);
                continue;
            }
            if (b.tickDecay()) {
                handleBuildingDeath(b);
                registry.removeBuilding(b);
                continue;
            }
            tickBuildingTraits(b);
            if (b.isStunnedOrFrozen()) continue;
            if (b.spec().range() > 0 && b.spec().attackIntervalSec() > 0) {
                tickBuildingAttack(b);
            }
        }
    }

    private void acquireTarget(ClashUnit unit) {
        Location myLoc = unit.location();
        TargetFilter filter = unit.spec().target();
        ClashUnit bestUnit = null;
        BuildingInstance bestBuilding = null;
        ClashTower bestTower = null;
        double bestDist = Double.MAX_VALUE;
        double aggroRadius = Math.max(8.0, unit.spec().range() + 3.0);

        // 非 BUILDINGS_ONLY 才索敌敌方单位
        if (filter != TargetFilter.BUILDINGS_ONLY) {
            for (ClashUnit other : registry.unitsInRadius(myLoc.getX(), myLoc.getZ(), aggroRadius, unit.team().opposite())) {
                if (filter == TargetFilter.GROUND_ONLY && other.isAir()) continue;
                double d = myLoc.distance(other.location());
                if (d < bestDist) {
                    bestDist = d;
                    bestUnit = other;
                }
            }
        }

        // 敌方部署建筑（在索敌范围内优先）
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive() || b.team() == unit.team()) continue;
            double d = b.distanceTo(myLoc);
            double maxCheck = (filter == TargetFilter.BUILDINGS_ONLY) ? Double.MAX_VALUE : aggroRadius;
            if (d <= maxCheck && d < bestDist) {
                bestDist = d;
                bestUnit = null;
                bestBuilding = b;
            }
        }

        // 最近存活敌方主防御塔（终极目标）
        if (bestUnit == null && bestBuilding == null || filter == TargetFilter.BUILDINGS_ONLY) {
            for (ClashTower t : hooks.towers()) {
                if (t.isDestroyed() || t.team() == unit.team()) continue;
                double d = t.distanceTo(myLoc);
                if (d < bestDist) {
                    bestDist = d;
                    bestUnit = null;
                    bestBuilding = null;
                    bestTower = t;
                }
            }
        }

        unit.setTarget(bestUnit, bestBuilding, bestTower);
    }

    private boolean hasValidTarget(ClashUnit u) {
        if (u.targetUnit() != null) return u.targetUnit().isAlive();
        if (u.targetBuilding() != null) return u.targetBuilding().isAlive();
        if (u.targetTower() != null) return !u.targetTower().isDestroyed();
        return false;
    }

    private Location targetPoint(ClashUnit u) {
        if (u.targetUnit() != null && u.targetUnit().isAlive()) return u.targetUnit().location();
        if (u.targetBuilding() != null && u.targetBuilding().isAlive()) return u.targetBuilding().location();
        if (u.targetTower() != null && !u.targetTower().isDestroyed()) return u.targetTower().centerLocation();
        return null;
    }

    private double targetDistance(ClashUnit u, Location targetLoc) {
        if (u.targetTower() != null && !u.targetTower().isDestroyed()) {
            return u.targetTower().distanceTo(u.location());
        }
        if (u.targetBuilding() != null && u.targetBuilding().isAlive()) {
            return u.targetBuilding().distanceTo(u.location());
        }
        return Math.hypot(u.location().getX() - targetLoc.getX(), u.location().getZ() - targetLoc.getZ());
    }

    private void stepMove(ClashUnit unit, Location dest) {
        Location cur = unit.location();
        Location waypoint = dest;
        MoveLayer layer = unit.spec().layer();
        boolean canJumpRiver = (layer == MoveLayer.GROUND_JUMP_RIVER) && map.modifiers().allowRiverJump();

        if (layer == MoveLayer.GROUND || (layer == MoveLayer.GROUND_JUMP_RIVER && !canJumpRiver)) {
            RelPos fromRel = RelPos.fromWorld(cur, map.origin());
            RelPos toRel = RelPos.fromWorld(dest, map.origin());
            if (zones.crossesRiver(fromRel, toRel) && !zones.isInRiver(fromRel.x(), fromRel.z())) {
                BridgeSpec bridge = zones.bestBridge(fromRel, toRel);
                if (bridge != null) {
                    RelPos entry = unit.team() == TeamSide.RED ? bridge.redEntry() : bridge.blueEntry();
                    waypoint = (fromRel.distanceXZ(entry) > 1.8)
                            ? entry.toWorld(cur.getWorld(), map.origin())
                            : bridge.center().toWorld(cur.getWorld(), map.origin());
                }
            }
        }

        double speedPerTick = (unit.spec().moveSpeed() * unit.currentSpeedMultiplier()) / 20.0;
        Vector delta = waypoint.toVector().subtract(cur.toVector());
        delta.setY(0);
        double len = delta.length();
        if (len < 0.05) return;
        delta.multiply(Math.min(len, speedPerTick) / len);

        double targetY = unit.isAir() ? map.origin().y() + 3.2 : map.origin().y() + 0.05;
        double nextY = cur.getY() + (targetY - cur.getY()) * 0.2;
        Location next = new Location(cur.getWorld(), cur.getX() + delta.getX(), nextY, cur.getZ() + delta.getZ());
        faceLocation(next, waypoint);
        unit.mount().teleport(next);
        registry.updateUnitPosition(unit);
    }

    private void performAttack(ClashUnit unit) {
        UnitSpec spec = unit.spec();
        TraitSpec suicide = findTrait(spec.traits(), "SUICIDE_AOE");
        if (suicide != null) {
            if (unit.suicideFuseTicks() < 0) {
                unit.setSuicideFuseTicks(Math.max(4, suicide.dbl("fuse", 0.6) * 20.0));
                unit.world().playSound(unit.location(), Sound.ENTITY_CREEPER_PRIMED, 1.0f, 1.0f);
            }
            return;
        }

        TraitSpec fangs = findTrait(spec.traits(), "LINE_FANGS");
        if (fangs != null) {
            castLineFangs(unit, fangs);
            resetCooldown(unit);
            return;
        }

        TraitSpec burst = findTrait(spec.traits(), "BURST_FIRE");
        if (burst != null) {
            unit.setBurstRemainingShots(burst.integer("shots", 3));
            unit.setBurstGapTicks(0);
            resetCooldown(unit);
            return;
        }

        dealSingleOrSplashHit(unit, spec.damage(), spec.splashRadius());
        if (spec.projectile() != null) {
            Location to = targetPoint(unit);
            if (to != null) drawProjectileTrail(unit.attackOrigin(), to.clone().add(0, 0.8, 0), Particle.CRIT);
        }
        unit.mount().swingMainHand();
        resetCooldown(unit);
    }

    private void fireBurstShot(ClashUnit unit) {
        unit.setBurstRemainingShots(unit.burstRemainingShots() - 1);
        TraitSpec burst = findTrait(unit.spec().traits(), "BURST_FIRE");
        unit.setBurstGapTicks(burst != null ? burst.integer("gap-ticks", 4) : 4);
        if (!hasValidTarget(unit)) acquireTarget(unit);
        Location to = targetPoint(unit);
        if (to != null) {
            drawProjectileTrail(unit.attackOrigin(), to.clone().add(0, 0.8, 0), Particle.FLAME);
            unit.world().playSound(unit.attackOrigin(), Sound.ENTITY_BLAZE_SHOOT, 0.6f, 1.2f);
            dealSingleOrSplashHit(unit, unit.spec().damage(), unit.spec().splashRadius());
        }
    }

    private void dealSingleOrSplashHit(ClashUnit attacker, double dmg, double splash) {
        Location center = targetPoint(attacker);
        if (center == null) return;

        if (splash > 0.05) {
            for (ClashUnit enemy : registry.unitsInRadius(center.getX(), center.getZ(), splash, attacker.team().opposite())) {
                if (attacker.spec().target() == TargetFilter.GROUND_ONLY && enemy.isAir()) continue;
                applyDamageAndOnHit(attacker, enemy, dmg);
            }
            for (BuildingInstance b : registry.allBuildings()) {
                if (!b.isAlive() || b.team() == attacker.team()) continue;
                if (b.distanceTo(center) <= splash) {
                    if (b.damage(dmg)) {
                        handleBuildingDeath(b);
                        registry.removeBuilding(b);
                    }
                }
            }
            for (ClashTower t : hooks.towers()) {
                if (t.isDestroyed() || t.team() == attacker.team()) continue;
                if (t.distanceTo(center) <= splash) {
                    t.recordAttacker(attacker.id());
                    boolean dead = t.damage(dmg);
                    hooks.onTowerDamaged(attacker.ownerUuid(), t, dead);
                }
            }
        } else {
            if (attacker.targetUnit() != null && attacker.targetUnit().isAlive()) {
                applyDamageAndOnHit(attacker, attacker.targetUnit(), dmg);
            } else if (attacker.targetBuilding() != null && attacker.targetBuilding().isAlive()) {
                if (attacker.targetBuilding().damage(dmg)) {
                    handleBuildingDeath(attacker.targetBuilding());
                    registry.removeBuilding(attacker.targetBuilding());
                }
            } else if (attacker.targetTower() != null && !attacker.targetTower().isDestroyed()) {
                ClashTower t = attacker.targetTower();
                t.recordAttacker(attacker.id());
                boolean dead = t.damage(dmg);
                hooks.onTowerDamaged(attacker.ownerUuid(), t, dead);
            }
        }
    }

    private void applyDamageAndOnHit(ClashUnit attacker, ClashUnit victim, double dmg) {
        TraitSpec blink = findTrait(victim.spec().traits(), "BLINK_STRIKE");
        Runnable blinkCb = blink != null ? () -> performBlinkStrike(victim, attacker, blink) : null;
        boolean dead = victim.damage(dmg, attacker, blinkCb);
        if (dead) {
            handleUnitDeath(victim);
            registry.removeUnit(victim);
            return;
        }
        for (TraitSpec t : attacker.spec().traits()) {
            if (!"STATUS_ON_HIT".equalsIgnoreCase(t.type())) continue;
            switch (t.str("status", "").toUpperCase()) {
                case "POISON" -> victim.applyPoison(t.dbl("duration", 2.0), t.dbl("total-damage", 30.0));
                case "WITHER" -> victim.applyWither(t.dbl("duration", 3.0), t.dbl("total-damage", 90.0));
                case "SLOW" -> victim.applySlow(t.dbl("duration", 2.0), t.dbl("ratio", 0.35));
                case "KNOCKBACK" -> victim.applyKnockback(attacker.location(), t.dbl("strength", 1.0), 0.15);
                case "KNOCKUP" -> victim.applyKnockback(attacker.location(), 0.25, t.dbl("strength", 0.7));
                default -> {}
            }
        }
    }

    private void tickUnitTraits(ClashUnit unit) {
        // SELF_HEAL (女巫)
        TraitSpec heal = findTrait(unit.spec().traits(), "SELF_HEAL");
        if (heal != null && unit.healCooldownTicks() == 0 && unit.hp() < unit.maxHp() * heal.dbl("hp-ratio", 0.5)) {
            unit.heal(heal.dbl("amount", 300));
            unit.setHealCooldownTicks((int) Math.round(heal.dbl("cooldown", 12.0) * 20));
            unit.world().playSound(unit.location(), Sound.ENTITY_WITCH_DRINK, 0.8f, 1.0f);
        }

        // SPAWNER (唤魔者召唤恼鬼)
        TraitSpec spawner = findTrait(unit.spec().traits(), "SPAWNER");
        if (spawner != null && unit.spawnerTimerTicks() == 0) {
            spawnDerivedUnits(unit.ownerUuid(), unit.team(), spawner, unit.location().clone().add(0, 1.5, 0));
            unit.setSpawnerTimerTicks((int) Math.round(spawner.dbl("interval", 8.0) * 20));
        }

        // MELEE_ROAR (重炮劫掠骑兵咆哮)
        TraitSpec roar = findTrait(unit.spec().traits(), "MELEE_ROAR");
        if (roar != null && unit.roarCooldownTicks() == 0) {
            double r = roar.dbl("range", 2.5);
            List<ClashUnit> near = registry.unitsInRadius(unit.location().getX(), unit.location().getZ(), r, unit.team().opposite());
            if (!near.isEmpty()) {
                unit.world().spawnParticle(Particle.CLOUD, unit.location().add(0, 1.0, 0), 16, 1.2, 0.3, 1.2, 0.08);
                unit.world().playSound(unit.location(), Sound.ENTITY_RAVAGER_ROAR, 1.0f, 1.0f);
                for (ClashUnit e : near) {
                    boolean d = e.damage(roar.dbl("damage", 80), unit, null);
                    if (d) { handleUnitDeath(e); registry.removeUnit(e); }
                    else e.applyKnockback(unit.location(), roar.dbl("knockback", 1.35), 0.2);
                }
                unit.setRoarCooldownTicks((int) Math.round(roar.dbl("cooldown", 4.5) * 20));
            }
        }

        // SONIC_BOOM (循声守卫震波，无黑暗光环)
        TraitSpec sonic = findTrait(unit.spec().traits(), "SONIC_BOOM");
        if (sonic != null && unit.sonicCooldownTicks() == 0) {
            Location to = targetPoint(unit);
            if (to != null && targetDistance(unit, to) <= sonic.dbl("length", 7.0)) {
                castSonicBoom(unit, to, sonic);
                unit.setSonicCooldownTicks((int) Math.round(sonic.dbl("cooldown", 5.0) * 20));
            }
        }
    }

    private void castLineFangs(ClashUnit caster, TraitSpec spec) {
        Location to = targetPoint(caster);
        if (to == null) return;
        double length = spec.dbl("length", 6.0);
        double width = spec.dbl("width", 1.5);
        Location start = caster.location();
        Vector dir = to.toVector().subtract(start.toVector()).setY(0).normalize();
        for (int i = 1; i <= (int) Math.ceil(length); i++) {
            Location p = start.clone().add(dir.clone().multiply(i));
            caster.world().spawn(p, EvokerFangs.class, f -> f.setOwner(caster.mount()));
        }
        hitLineEnemies(caster, start, dir, length, width * 0.5, caster.spec().damage(), 1.0, 0.0, true);
    }

    private void castSonicBoom(ClashUnit caster, Location to, TraitSpec spec) {
        double length = spec.dbl("length", 7.0);
        double width = spec.dbl("width", 1.6);
        double dmg = spec.dbl("damage", 260);
        double towerRatio = spec.dbl("tower-ratio", 0.5);
        double kb = spec.dbl("knockback", 1.2);
        Location start = caster.location().clone().add(0, 1.3, 0);
        Vector dir = to.toVector().subtract(start.toVector()).setY(0).normalize();
        for (int i = 1; i <= (int) Math.ceil(length); i++) {
            caster.world().spawnParticle(Particle.SONIC_BOOM, start.clone().add(dir.clone().multiply(i)), 1, 0, 0, 0, 0);
        }
        caster.world().playSound(start, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.2f, 1.0f);
        hitLineEnemies(caster, caster.location(), dir, length, width * 0.5, dmg, towerRatio, kb, false);
    }

    private void hitLineEnemies(ClashUnit caster, Location start, Vector dir, double length, double halfWidth,
                                double dmg, double towerRatio, double kb, boolean groundOnly) {
        for (ClashUnit u : registry.allUnits()) {
            if (!u.isAlive() || u.team() == caster.team()) continue;
            if (groundOnly && u.isAir()) continue;
            Vector rel = u.location().toVector().subtract(start.toVector()).setY(0);
            double along = rel.dot(dir);
            if (along < 0 || along > length) continue;
            double perp = rel.clone().subtract(dir.clone().multiply(along)).length();
            if (perp <= halfWidth + 0.4) {
                boolean dead = u.damage(dmg, caster, null);
                if (dead) { handleUnitDeath(u); registry.removeUnit(u); }
                else if (kb > 0) u.applyKnockback(start, kb, 0.2);
            }
        }
        for (ClashTower t : hooks.towers()) {
            if (t.isDestroyed() || t.team() == caster.team()) continue;
            Vector rel = t.centerLocation().toVector().subtract(start.toVector()).setY(0);
            double along = rel.dot(dir);
            if (along < 0 || along > length + 1.5) continue;
            double perp = rel.clone().subtract(dir.clone().multiply(along)).length();
            if (perp <= halfWidth + 1.8) {
                t.recordAttacker(caster.id());
                boolean dead = t.damage(dmg * towerRatio);
                hooks.onTowerDamaged(caster.ownerUuid(), t, dead);
            }
        }
    }

    private void performBlinkStrike(ClashUnit ender, ClashUnit target, TraitSpec blink) {
        if (target == null || !target.isAlive()) return;
        Vector back = target.location().getDirection().setY(0);
        if (back.lengthSquared() < 1e-4) back = new Vector(0, 0, target.team() == TeamSide.RED ? 1 : -1);
        back.normalize().multiply(-1.3);
        Location dest = target.location().clone().add(back);
        ender.world().spawnParticle(Particle.PORTAL, ender.location().add(0, 1.0, 0), 16, 0.4, 0.6, 0.4, 0.1);
        ender.mount().teleport(dest);
        ender.world().spawnParticle(Particle.PORTAL, dest.clone().add(0, 1.0, 0), 16, 0.4, 0.6, 0.4, 0.1);
        ender.world().playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.0f);
        ender.setBlinkCooldownTicks((int) Math.round(blink.dbl("cooldown", 6.0) * 20));
        registry.updateUnitPosition(ender);
    }

    private void detonateSuicide(ClashUnit unit) {
        unit.setSuicideTriggered(true);
        TraitSpec s = findTrait(unit.spec().traits(), "SUICIDE_AOE");
        double r = s != null ? s.dbl("radius", 2.8) : 2.8;
        double dmg = s != null ? s.dbl("damage", 420) : unit.spec().damage();
        Location c = unit.location();
        c.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, c.clone().add(0, 0.8, 0), 1, 0.2, 0.2, 0.2, 0);
        c.getWorld().playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 1.1f, 1.0f);
        for (ClashUnit e : registry.unitsInRadius(c.getX(), c.getZ(), r, unit.team().opposite())) {
            if (e.damage(dmg, unit, null)) { handleUnitDeath(e); registry.removeUnit(e); }
        }
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive() || b.team() == unit.team()) continue;
            if (b.distanceTo(c) <= r && b.damage(dmg)) { handleBuildingDeath(b); registry.removeBuilding(b); }
        }
        for (ClashTower t : hooks.towers()) {
            if (!t.isDestroyed() && t.team() != unit.team() && t.distanceTo(c) <= r) {
                boolean dead = t.damage(dmg);
                hooks.onTowerDamaged(unit.ownerUuid(), t, dead);
            }
        }
    }

    private void tickBuildingTraits(BuildingInstance b) {
        TraitSpec spawner = b.spec().findTrait("SPAWNER");
        if (spawner != null && b.spawnerCooldownTicks() == 0) {
            spawnDerivedUnits(b.ownerUuid(), b.team(), spawner, b.location().clone().add(0, 0.2, b.team() == TeamSide.RED ? 1.6 : -1.6));
            b.setSpawnerCooldownTicks((int) Math.round(spawner.dbl("interval", 3.5) * 20));
        }

        // ELIXIR_GENERATOR：严格仅对建造者本人生效！
        TraitSpec gen = b.spec().findTrait("ELIXIR_GENERATOR");
        if (gen != null && b.elixirRemainingTicks() > 0 && b.elixirCooldownTicks() == 0) {
            boolean ownerOnly = gen.bool("owner-only", true);
            if (!ownerOnly || hooks.isPlayerActive(b.ownerUuid())) {
                ClashPlayer owner = hooks.findPlayer(b.ownerUuid());
                if (owner != null) {
                    int amt = gen.integer("amount", 1);
                    owner.elixir().add(amt);
                    b.decElixirRemaining();
                    var p = owner.bukkit();
                    if (p != null && p.isOnline()) {
                        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.45f, 1.4f);
                        p.sendActionBar(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                                .deserialize("<light_purple>圣水炼药塔</light_purple> <aqua>+" + amt + " 费</aqua>"));
                    }
                    b.location().getWorld().spawnParticle(Particle.WITCH, b.location().clone().add(0, 2.0, 0), 8, 0.3, 0.3, 0.3, 0.02);
                }
            }
            b.setElixirCooldownTicks((int) Math.round(gen.dbl("interval", 8.5) * 20));
        }
    }

    private void tickBuildingAttack(BuildingInstance b) {
        if (b.attackCooldownTicks() > 0) return;
        double range = b.spec().range();
        ClashUnit best = null;
        double bestDist = Double.MAX_VALUE;
        for (ClashUnit u : registry.unitsInRadius(b.location().getX(), b.location().getZ(), range + b.radius(), b.team().opposite())) {
            if (b.spec().target() == TargetFilter.GROUND_ONLY && u.isAir()) continue;
            double d = b.distanceTo(u.location());
            if (d <= range && d < bestDist) {
                bestDist = d;
                best = u;
            }
        }
        if (best == null) {
            b.resetBeam();
            b.setAttackCooldownTicks(2);
            return;
        }
        if (b.coreEntity() != null) face(b.coreEntity(), best.location());

        double dmg = b.spec().damage();
        TraitSpec ramp = b.spec().findTrait("RAMP_UP_BEAM");
        if (ramp != null) {
            int stepTicks = (int) Math.round(b.spec().attackIntervalSec() * 20);
            b.advanceBeam(best.id(), stepTicks);
            double sec = b.beamDurationTicks() / 20.0;
            double stepSec = ramp.dbl("step-seconds", 2.0);
            dmg = sec >= stepSec * 2 ? ramp.dbl("tier3", 340) : (sec >= stepSec ? ramp.dbl("tier2", 110) : ramp.dbl("tier1", 35));
            drawProjectileTrail(b.location().clone().add(0, b.spec().coreOffsetY() + 0.5, 0),
                    best.location().clone().add(0, 0.8, 0), Particle.FLAME);
        } else {
            drawProjectileTrail(b.location().clone().add(0, b.spec().coreOffsetY() + 0.5, 0),
                    best.location().clone().add(0, 0.8, 0), Particle.CRIT);
        }

        double splash = b.spec().splashRadius();
        if (splash > 0.05) {
            for (ClashUnit e : registry.unitsInRadius(best.location().getX(), best.location().getZ(), splash, b.team().opposite())) {
                if (b.spec().target() == TargetFilter.GROUND_ONLY && e.isAir()) continue;
                if (e.damage(dmg, null, null)) { handleUnitDeath(e); registry.removeUnit(e); }
            }
        } else {
            if (best.damage(dmg, null, null)) { handleUnitDeath(best); registry.removeUnit(best); }
        }
        int baseCd = Math.max(2, (int) Math.round(b.spec().attackIntervalSec() * 20.0));
        b.setAttackCooldownTicks(Math.max(2, (int) Math.round(baseCd / b.currentAttackSpeedMultiplier())));
    }

    private void handleUnitDeath(ClashUnit unit) {
        TraitSpec split = findTrait(unit.spec().traits(), "RECURSIVE_SPLIT");
        if (split != null) {
            String childId = split.str("child-id", null);
            int count = split.integer("count", 2);
            UnitSpec childSpec = cardRegistry.internalUnit(childId);
            if (childSpec != null) {
                for (int i = 0; i < count; i++) {
                    double offset = (i - (count - 1) * 0.5) * 0.9;
                    Location spawnLoc = unit.location().clone().add(offset, 0.2, 0);
                    hooks.spawnUnitFromSpec(unit.ownerUuid(), unit.team(), childId, childSpec, spawnLoc, 0);
                }
            }
        }
    }

    private void handleBuildingDeath(BuildingInstance b) {
        TraitSpec gen = b.spec().findTrait("ELIXIR_GENERATOR");
        if (gen != null && hooks.isPlayerActive(b.ownerUuid())) {
            ClashPlayer owner = hooks.findPlayer(b.ownerUuid());
            if (owner != null) owner.elixir().add(gen.integer("death-bonus", 1));
        }
        TraitSpec death = b.spec().findTrait("DEATH_EFFECT");
        if (death == null) return;
        String uid = death.str("unit-id", null);
        if (uid != null && !uid.isBlank()) {
            spawnDerivedUnits(b.ownerUuid(), b.team(), death, b.location().clone().add(0, 0.2, 0));
            return;
        }
        double delaySec = death.dbl("delay", 0);
        double radius = death.dbl("radius", 2.6);
        double dmg = death.dbl("damage", 220);
        Location center = b.location().clone();
        TeamSide team = b.team();
        if (delaySec > 0) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                World w = center.getWorld();
                if (w == null) return;
                w.spawnParticle(Particle.EXPLOSION_EMITTER, center.clone().add(0, 0.6, 0), 1, 0.2, 0.2, 0.2, 0);
                w.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.1f, 1.0f);
                for (ClashUnit e : registry.unitsInRadius(center.getX(), center.getZ(), radius, team.opposite())) {
                    if (e.damage(dmg, null, null)) { handleUnitDeath(e); registry.removeUnit(e); }
                }
            }, Math.max(1L, Math.round(delaySec * 20)));
        }
    }

    private void spawnDerivedUnits(UUID owner, TeamSide team, TraitSpec spec, Location loc) {
        String uid = spec.str("unit-id", null);
        int count = spec.integer("count", 1);
        int lifetime = (int) Math.round(spec.dbl("lifetime", 0) * 20);
        UnitSpec unitSpec = cardRegistry.internalUnit(uid);
        if (unitSpec == null) return;
        for (int i = 0; i < count; i++) {
            double ox = (i - (count - 1) * 0.5) * 0.7;
            hooks.spawnUnitFromSpec(owner, team, uid, unitSpec, loc.clone().add(ox, 0, 0), lifetime);
        }
    }

    private static void resetCooldown(ClashUnit u) {
        int base = Math.max(4, (int) Math.round(u.spec().attackIntervalSec() * 20.0));
        u.setAttackCooldownTicks(Math.max(3, (int) Math.round(base / u.currentAttackSpeedMultiplier())));
    }

    private static void face(Entity entity, Location target) {
        Location from = entity.getLocation();
        double dx = target.getX() - from.getX();
        double dz = target.getZ() - from.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        entity.setRotation(yaw, 0.0f);
    }

    private static void faceLocation(Location from, Location target) {
        double dx = target.getX() - from.getX();
        double dz = target.getZ() - from.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        from.setYaw(yaw);
        from.setPitch(0.0f);
    }

    private static void drawProjectileTrail(Location from, Location to, Particle particle) {
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        int steps = Math.max(3, (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) * 1.4));
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            from.getWorld().spawnParticle(particle, from.getX() + dx * t, from.getY() + dy * t, from.getZ() + dz * t, 1, 0, 0, 0, 0);
        }
    }

    private static TraitSpec findTrait(List<TraitSpec> traits, String name) {
        for (TraitSpec t : traits) {
            if (t.type().equalsIgnoreCase(name)) return t;
        }
        return null;
    }
}
