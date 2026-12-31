package com.mlc.mlcgames.clash.tower;

import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.scaling.DynamicScalingPolicy;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.unit.ClashUnit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 运行时主防御塔实例（支持动态人数血量/攻速/齐射目标、包围盒受击、休眠唤醒、狂暴/冰冻/眩晕）。 */
public final class ClashTower {
    private final TowerSpec spec;
    private final TeamSide team;
    private final World world;
    private final RelPos origin;
    private final BoundingBox worldHitbox;
    private final Location shootOrigin;
    private final TowerVisualService visual = new TowerVisualService();
    private final TowerGarrison garrison = new TowerGarrison();

    private double maxHp;
    private double hp;
    private double damage;
    private double range;
    private double rangeOverride = -1.0;
    private double damageOverride = -1.0;
    private int baseIntervalOverride = -1;
    private double baseHpOverride = -1.0;
    private int attackIntervalTicks;
    private int volleyTargets;
    private int cooldownTicks;
    private boolean awake;
    private boolean destroyed;

    private int stunTicks;
    private int freezeTicks;
    private int rageTicks;
    private double rageBoost;
    private final Set<UUID> recentAttackers = new HashSet<>();

    public ClashTower(TowerSpec spec, TeamSide team, World world, RelPos origin, int maxTeamSize) {
        this.spec = spec;
        this.team = team;
        this.world = world;
        this.origin = origin;
        this.worldHitbox = spec.hitbox().toWorldBoundingBox(origin);
        this.shootOrigin = spec.shootOrigin().toWorld(world, origin);
        this.awake = (spec.role() == TowerRole.PRINCESS);
        this.destroyed = false;
        applyScaling(maxTeamSize, true);
    }

    public void initVisuals() {
        visual.spawnHpDisplay(world, origin, spec.hpDisplay(), team, spec.role(), hp, maxHp, awake);
        float defaultYaw = team == TeamSide.RED ? 0.0f : 180.0f;
        garrison.spawn(world, shootOrigin, team, spec.role(), defaultYaw);
    }

    public void setRangeOverride(double range) {
        this.rangeOverride = range;
        if (range > 0) this.range = range;
    }

    public void setStatOverrides(double range, double damage, int baseIntervalTicks, int maxTeamSize) {
        setStatOverrides(range, damage, baseIntervalTicks, -1.0, maxTeamSize);
    }

    public void setStatOverrides(double range, double damage, int baseIntervalTicks, double baseHp, int maxTeamSize) {
        this.rangeOverride = range;
        this.damageOverride = damage;
        this.baseIntervalOverride = baseIntervalTicks;
        this.baseHpOverride = baseHp;
        applyScaling(maxTeamSize, false);
    }

    public void applyScaling(int maxTeamSize, boolean resetHp) {
        double baseHp = baseHpOverride > 0
                ? baseHpOverride
                : (spec.role() == TowerRole.KING ? DynamicScalingPolicy.KING_BASE_HP : DynamicScalingPolicy.PRINCESS_BASE_HP);
        double newMax = Math.round(baseHp * DynamicScalingPolicy.towerHpMultiplier(maxTeamSize));
        if (resetHp) {
            this.maxHp = newMax;
            this.hp = newMax;
        } else {
            double ratio = maxHp > 0 ? hp / maxHp : 1.0;
            this.maxHp = newMax;
            this.hp = Math.min(newMax, newMax * ratio);
        }
        this.damage = damageOverride > 0 ? damageOverride : DynamicScalingPolicy.towerDamage(spec.role());
        this.range = rangeOverride > 0 ? rangeOverride : DynamicScalingPolicy.towerRange(spec.role());
        if (baseIntervalOverride > 0) {
            int min = spec.role() == TowerRole.KING ? DynamicScalingPolicy.KING_MIN_INTERVAL : DynamicScalingPolicy.PRINCESS_MIN_INTERVAL;
            int n = Math.max(1, maxTeamSize);
            this.attackIntervalTicks = Math.max(Math.min(min, baseIntervalOverride),
                    (int) Math.round(baseIntervalOverride / (1.0 + 0.18 * (n - 1))));
        } else {
            this.attackIntervalTicks = DynamicScalingPolicy.towerAttackIntervalTicks(spec.role(), maxTeamSize);
        }
        this.volleyTargets = DynamicScalingPolicy.towerVolleyTargets(maxTeamSize);
        visual.updateHpDisplay(team, spec.role(), hp, maxHp, awake, destroyed);
    }

    public String id() { return spec.id(); }
    public TowerSpec spec() { return spec; }
    public TowerRole role() { return spec.role(); }
    public TeamSide team() { return team; }
    public BoundingBox worldHitbox() { return worldHitbox; }
    public Location shootOrigin() { return shootOrigin; }
    public Location centerLocation() { return spec.hitbox().center().toWorld(world, origin); }
    public double hp() { return hp; }
    public double maxHp() { return maxHp; }
    public double range() { return range; }
    public boolean ownsGarrison(org.bukkit.entity.Entity e) {
        return e != null && e.equals(garrison.entity());
    }
    public double hpRatio() { return maxHp > 0 ? Math.clamp(hp / maxHp, 0.0, 1.0) : 0.0; }
    public boolean isAwake() { return awake; }
    public boolean isDestroyed() { return destroyed; }

    public void recordAttacker(UUID unitId) {
        if (unitId != null) recentAttackers.add(unitId);
    }

    private String statusBadge() {
        if (freezeTicks > 0) return "<aqua>[冰冻中]</aqua>";
        if (stunTicks > 0) return "<yellow>[眩晕中]</yellow>";
        if (rageTicks > 0) return "<light_purple>[狂暴]</light_purple>";
        return "";
    }

    private void refreshHpDisplay() {
        visual.updateHpDisplay(team, spec.role(), hp, maxHp, awake, destroyed, statusBadge());
    }

    public void applyStun(int ticks) {
        boolean was = stunTicks > 0;
        if (ticks > stunTicks) stunTicks = ticks;
        if (!was && stunTicks > 0) refreshHpDisplay();
    }

    public void applyFreeze(int ticks) {
        boolean was = freezeTicks > 0;
        if (ticks > freezeTicks) freezeTicks = ticks;
        if (!was && freezeTicks > 0) refreshHpDisplay();
    }

    public void applyRage(int ticks, double boost) {
        boolean was = rageTicks > 0;
        if (ticks > rageTicks) rageTicks = ticks;
        if (boost > rageBoost) rageBoost = boost;
        if (!was && rageTicks > 0) refreshHpDisplay();
    }

    public void wakeUp() {
        if (awake || destroyed) return;
        awake = true;
        garrison.onKingWakeUp();
        refreshHpDisplay();
    }

    /** 受到伤害，返回是否刚刚被摧毁。 */
    public boolean damage(double amount) {
        if (destroyed || amount <= 0) return false;
        if (spec.role() == TowerRole.KING && !awake) {
            wakeUp();
        }
        hp = Math.max(0.0, hp - amount);
        if (hp <= 0.0) {
            destroyed = true;
            garrison.remove();
            visual.collapseToRuins(world, origin, spec.structureBounds(), spec.id().hashCode() * 31L + 17L);
            return true;
        }
        refreshHpDisplay();
        return false;
    }

    /** 返回本 tick 距离目标最近且在包围盒上的点。 */
    public double distanceTo(Location loc) {
        double cx = Math.clamp(loc.getX(), worldHitbox.getMinX(), worldHitbox.getMaxX());
        double cz = Math.clamp(loc.getZ(), worldHitbox.getMinZ(), worldHitbox.getMaxZ());
        return Math.hypot(loc.getX() - cx, loc.getZ() - cz);
    }

    public void tick(List<ClashUnit> enemyUnits) {
        tick(enemyUnits, null, java.util.List.of(), null);
    }

    public void tick(List<ClashUnit> enemyUnits,
                     com.mlc.mlcgames.clash.packet.VirtualProjectileService projectiles,
                     java.util.Collection<org.bukkit.entity.Player> viewers,
                     java.util.function.Consumer<ClashUnit> onUnitKilled) {
        if (destroyed) return;
        boolean stateChanged = false;
        if (stunTicks > 0) {
            stunTicks--;
            if (stunTicks == 0) stateChanged = true;
        }
        if (freezeTicks > 0) {
            freezeTicks--;
            if (freezeTicks == 0) stateChanged = true;
            if (stateChanged) refreshHpDisplay();
            return;
        }
        if (rageTicks > 0) {
            rageTicks--;
            if (rageTicks == 0) {
                rageBoost = 0.0;
                stateChanged = true;
            }
        }
        if (stateChanged) refreshHpDisplay();
        if (!awake || stunTicks > 0) return;

        cooldownTicks -= (rageTicks > 0) ? (int) Math.round(1.0 + rageBoost) : 1;
        if (cooldownTicks > 0) return;

        List<ClashUnit> candidates = new ArrayList<>();
        for (ClashUnit u : enemyUnits) {
            if (!u.isAlive() || u.team() == team) continue;
            if (distanceTo(u.location()) <= range + 0.5) {
                candidates.add(u);
            }
        }
        if (candidates.isEmpty()) {
            cooldownTicks = 2;
            return;
        }

        // 优先锁定正在攻击本塔的目标，其次按距离升序，不对同一单位叠箭
        candidates.sort(Comparator.<ClashUnit>comparingInt(u -> recentAttackers.contains(u.id()) ? 0 : 1)
                .thenComparingDouble(u -> distanceTo(u.location())));
        recentAttackers.removeIf(id -> candidates.stream().noneMatch(u -> u.id().equals(id)));

        int shots = Math.min(volleyTargets, candidates.size());
        boolean kingShot = spec.role() == TowerRole.KING;
        Location muzzle = shootOrigin.clone().add(0, kingShot ? 1.15 : 0.95, 0);
        for (int i = 0; i < shots; i++) {
            ClashUnit target = candidates.get(i);
            Location impactLoc = target.location().clone().add(0, 0.85, 0);
            if (i == 0) garrison.aimAndSwing(impactLoc);
            if (projectiles != null && viewers != null && !viewers.isEmpty()) {
                double hitDmg = damage;
                projectiles.launchFireball(muzzle, impactLoc, kingShot, viewers, () -> {
                    if (target.isAlive() && target.damage(hitDmg, null, null) && onUnitKilled != null) {
                        onUnitKilled.accept(target);
                    }
                });
            } else {
                spawnBeam(muzzle, impactLoc);
                if (target.damage(damage, null, null) && onUnitKilled != null) {
                    onUnitKilled.accept(target);
                }
            }
        }
        if (projectiles == null || viewers == null || viewers.isEmpty()) {
            world.playSound(muzzle, Sound.ENTITY_ARROW_SHOOT, 0.7f, 1.1f);
        }
        cooldownTicks = rageTicks > 0
                ? Math.max(4, (int) Math.round(attackIntervalTicks / (1.0 + rageBoost)))
                : attackIntervalTicks;
    }

    private void spawnBeam(Location from, Location to) {
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        int steps = Math.max(3, (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) * 1.5));
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            world.spawnParticle(Particle.CRIT, from.getX() + dx * t, from.getY() + dy * t, from.getZ() + dz * t, 1, 0, 0, 0, 0);
        }
    }

    public void cleanup() {
        garrison.remove();
        visual.restore(world);
    }
}
