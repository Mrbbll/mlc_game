package com.mlc.mlcgames.clash.unit;

import com.mlc.mlcgames.clash.card.CardDefinition.TraitSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.UnitSpec;
import com.mlc.mlcgames.clash.state.TeamSide;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.UUID;

/**
 * 战斗单位逻辑主体（含骑乘复合体）。
 * 骑乘单位以坐骑为唯一血条与逻辑主体，乘客 invulnerable 且同步销毁。
 */
public final class ClashUnit {
    private final UUID id = UUID.randomUUID();
    private final UUID ownerUuid;
    private final TeamSide team;
    private final String cardId;
    private final UnitSpec spec;
    private final LivingEntity mount;
    private final LivingEntity passenger; // 可为 null
    private final org.bukkit.entity.TextDisplay hpDisplay;
    private final int aiBucket;

    private double hp;
    private final double maxHp;
    private double shield;
    private final double maxShield;
    private boolean alive = true;
    private int lifetimeTicks; // <=0 表示永久

    private int attackCooldownTicks;
    private int blinkCooldownTicks;
    private int healCooldownTicks;
    private int spawnerTimerTicks;
    private int roarCooldownTicks;
    private int sonicCooldownTicks;
    private int burstRemainingShots;
    private int burstGapTicks;
    private double suicideFuseTicks = -1;
    private boolean suicideTriggered = false;
    private int chargeTicks = 0;
    private boolean charging = false;

    // 状态效果
    private int poisonTicks;
    private double poisonDps;
    private int witherTicks;
    private double witherDps;
    private int slowTicks;
    private double slowRatio;
    private int stunTicks;
    private int freezeTicks;
    private int rageTicks;
    private double rageBoost;
    private int statusTickCounter;

    // 当前 AI 缓存目标
    private ClashUnit targetUnit;
    private BuildingInstance targetBuilding;
    private com.mlc.mlcgames.clash.tower.ClashTower targetTower;
    private Location lastMoveTarget;

    private static int nextBucket = 0;

    public ClashUnit(UUID ownerUuid, TeamSide team, String cardId, UnitSpec spec,
                     LivingEntity mount, LivingEntity passenger, int lifetimeTicks) {
        this.ownerUuid = ownerUuid;
        this.team = team;
        this.cardId = cardId;
        this.spec = spec;
        this.mount = mount;
        this.passenger = passenger;
        this.aiBucket = (nextBucket++) & 0xFF;
        this.maxHp = spec.hp();
        this.hp = maxHp;
        this.maxShield = spec.shieldHp();
        this.shield = maxShield;
        this.lifetimeTicks = lifetimeTicks;

        // 初始化特技冷却
        for (TraitSpec t : spec.traits()) {
            switch (t.type().toUpperCase()) {
                case "SPAWNER" -> spawnerTimerTicks = (int) Math.round(t.dbl("interval", 8.0) * 20.0);
                case "SONIC_BOOM" -> sonicCooldownTicks = 40;
                case "MELEE_ROAR" -> roarCooldownTicks = 20;
                default -> {}
            }
        }
        // 将 TextDisplay 血条直接作为坐骑 mount 的 1 级乘客（有骑手时抬高 yOffset 越过骑手头盔），
        // 避免 HOGLIN -> PIGLIN -> TextDisplay 二级嵌套骑乘导致血条在客户端不显示
        this.hpDisplay = UnitVisualConfigurator.spawnHealthDisplay(mount, passenger);
        UnitVisualConfigurator.updateHealthBar(this.hpDisplay, team, hp, maxHp, shield, maxShield);
    }

    public UUID id() { return id; }
    public UUID ownerUuid() { return ownerUuid; }
    public TeamSide team() { return team; }
    public String cardId() { return cardId; }
    public UnitSpec spec() { return spec; }
    public LivingEntity mount() { return mount; }
    public LivingEntity passenger() { return passenger; }
    public int aiBucket() { return aiBucket; }
    public boolean isAlive() { return alive && mount != null && mount.isValid(); }
    public boolean isAir() { return spec.layer() == com.mlc.mlcgames.clash.card.CardEnums.MoveLayer.AIR; }
    public double hp() { return hp; }
    public double maxHp() { return maxHp; }
    public double shield() { return shield; }
    public double effectiveHp() { return hp + shield; }

    public Location location() { return mount.getLocation(); }
    public Location attackOrigin() {
        return (passenger != null && passenger.isValid())
                ? passenger.getEyeLocation()
                : mount.getEyeLocation();
    }

    public void setTarget(ClashUnit u, BuildingInstance b, com.mlc.mlcgames.clash.tower.ClashTower t) {
        this.targetUnit = u;
        this.targetBuilding = b;
        this.targetTower = t;
    }

    public ClashUnit targetUnit() { return targetUnit; }
    public BuildingInstance targetBuilding() { return targetBuilding; }
    public com.mlc.mlcgames.clash.tower.ClashTower targetTower() { return targetTower; }
    public Location lastMoveTarget() { return lastMoveTarget; }
    public void setLastMoveTarget(Location loc) { this.lastMoveTarget = loc; }

    public int attackCooldownTicks() { return attackCooldownTicks; }
    public void setAttackCooldownTicks(int v) { this.attackCooldownTicks = Math.max(0, v); }
    public int blinkCooldownTicks() { return blinkCooldownTicks; }
    public void setBlinkCooldownTicks(int v) { this.blinkCooldownTicks = Math.max(0, v); }
    public int healCooldownTicks() { return healCooldownTicks; }
    public void setHealCooldownTicks(int v) { this.healCooldownTicks = Math.max(0, v); }
    public int spawnerTimerTicks() { return spawnerTimerTicks; }
    public void setSpawnerTimerTicks(int v) { this.spawnerTimerTicks = Math.max(0, v); }
    public int roarCooldownTicks() { return roarCooldownTicks; }
    public void setRoarCooldownTicks(int v) { this.roarCooldownTicks = Math.max(0, v); }
    public int sonicCooldownTicks() { return sonicCooldownTicks; }
    public void setSonicCooldownTicks(int v) { this.sonicCooldownTicks = Math.max(0, v); }
    public int burstRemainingShots() { return burstRemainingShots; }
    public void setBurstRemainingShots(int v) { this.burstRemainingShots = Math.max(0, v); }
    public int burstGapTicks() { return burstGapTicks; }
    public void setBurstGapTicks(int v) { this.burstGapTicks = Math.max(0, v); }
    public double suicideFuseTicks() { return suicideFuseTicks; }
    public void setSuicideFuseTicks(double v) { this.suicideFuseTicks = v; }
    public boolean suicideTriggered() { return suicideTriggered; }
    public void setSuicideTriggered(boolean v) { this.suicideTriggered = v; }
    public int chargeTicks() { return chargeTicks; }
    public void setChargeTicks(int v) { this.chargeTicks = Math.max(0, v); }
    public boolean isCharging() { return charging; }
    public void setCharging(boolean v) { this.charging = v; }
    public void resetCharge() { this.chargeTicks = 0; this.charging = false; }

    public boolean isStunnedOrFrozen() { return stunTicks > 0 || freezeTicks > 0; }
    public double currentSpeedMultiplier() {
        double mult = 1.0;
        if (slowTicks > 0) mult *= (1.0 - Math.clamp(slowRatio, 0.0, 0.85));
        if (rageTicks > 0) mult *= (1.0 + rageBoost);
        return mult;
    }

    public double currentAttackSpeedMultiplier() {
        return rageTicks > 0 ? (1.0 + rageBoost) : 1.0;
    }

    public void applyPoison(double durationSec, double totalDmg) {
        int ticks = Math.max(20, (int) Math.round(durationSec * 20));
        poisonTicks = Math.max(poisonTicks, ticks);
        poisonDps = Math.max(poisonDps, totalDmg / Math.max(0.5, durationSec));
    }

    public void applyWither(double durationSec, double totalDmg) {
        int ticks = Math.max(20, (int) Math.round(durationSec * 20));
        witherTicks = Math.max(witherTicks, ticks);
        witherDps = Math.max(witherDps, totalDmg / Math.max(0.5, durationSec));
    }

    public void applySlow(double durationSec, double ratio) {
        int ticks = Math.max(10, (int) Math.round(durationSec * 20));
        slowTicks = Math.max(slowTicks, ticks);
        slowRatio = Math.max(slowRatio, ratio);
    }

    public void applyStun(int ticks) { stunTicks = Math.max(stunTicks, ticks); resetCharge(); }
    public void applyFreeze(int ticks) { freezeTicks = Math.max(freezeTicks, ticks); resetCharge(); }
    public void applyRage(int ticks, double boost) {
        rageTicks = Math.max(rageTicks, ticks);
        rageBoost = Math.max(rageBoost, boost);
    }

    public void applyKnockback(Location source, double strength, double upward) {
        if (!isAlive() || strength <= 0.01) return;
        Vector dir = mount.getLocation().toVector().subtract(source.toVector()).setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, team == TeamSide.RED ? -1 : 1);
        dir.normalize().multiply(Math.min(4.5, strength * 0.85));
        dir.setY(Math.min(1.0, upward));
        Location next = mount.getLocation().clone().add(dir.getX(), Math.max(0.0, dir.getY() * 0.35), dir.getZ());
        teleportTo(next);
    }

    /** 保留乘客（骑手与头顶 TextDisplay 血条）的安全传送；若血条意外脱落则自动重新挂载。 */
    @SuppressWarnings("removal") // Paper 26.3 尚无替代标志，保留 RETAIN_PASSENGERS 以防骑手/血条脱落
    public void teleportTo(Location next) {
        if (mount == null || !mount.isValid()) return;
        mount.teleport(next, io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS);
        if (hpDisplay != null && hpDisplay.isValid() && !mount.getPassengers().contains(hpDisplay)) {
            mount.addPassenger(hpDisplay);
        }
    }

    public void heal(double amount) {
        if (!isAlive() || amount <= 0) return;
        hp = Math.min(maxHp, hp + amount);
        UnitVisualConfigurator.updateHealthBar(hpDisplay, team, hp, maxHp, shield, maxShield);
        mount.getWorld().spawnParticle(Particle.HEART, mount.getLocation().add(0, 1.5, 0), 4, 0.3, 0.3, 0.3, 0);
    }

    /** 受到伤害，返回是否刚刚死亡。 */
    public boolean damage(double amount, ClashUnit attacker, Runnable onBlinkRequest) {
        if (!isAlive() || amount <= 0) return false;
        double remaining = amount;
        if (shield > 0) {
            double absorbed = Math.min(shield, remaining);
            shield -= absorbed;
            remaining -= absorbed;
            if (shield <= 0.01) {
                mount.getWorld().spawnParticle(Particle.ITEM_SNOWBALL, mount.getLocation().add(0, 1.1, 0), 8, 0.3, 0.3, 0.3, 0.05);
            }
        }
        hp = Math.max(0.0, hp - remaining);
        if (hp <= 0.0) {
            alive = false;
            return true;
        }
        // 末影人受远程伤害触发瞬移钩子
        if (onBlinkRequest != null && attacker != null && attacker.spec().range() > 2.5 && blinkCooldownTicks == 0) {
            onBlinkRequest.run();
        }
        // 事件驱动刷新血条
        UnitVisualConfigurator.updateHealthBar(hpDisplay, team, hp, maxHp, shield, maxShield);
        mount.playHurtAnimation(0.0f);
        return false;
    }

    /** 推进每 tick 冷却、状态效果与生命周期衰减，返回 true 表示该单位自然过期/毒死。 */
    public boolean tickTimers() {
        if (!isAlive()) return true;
        if (attackCooldownTicks > 0) attackCooldownTicks--;
        if (blinkCooldownTicks > 0) blinkCooldownTicks--;
        if (healCooldownTicks > 0) healCooldownTicks--;
        if (spawnerTimerTicks > 0) spawnerTimerTicks--;
        if (roarCooldownTicks > 0) roarCooldownTicks--;
        if (sonicCooldownTicks > 0) sonicCooldownTicks--;
        if (slowTicks > 0) slowTicks--;
        if (stunTicks > 0) stunTicks--;
        if (freezeTicks > 0) freezeTicks--;
        if (rageTicks > 0) {
            rageTicks--;
            if (rageTicks == 0) rageBoost = 0.0;
        }
        if (poisonTicks > 0 || witherTicks > 0) {
            statusTickCounter++;
            if (statusTickCounter >= 10) {
                statusTickCounter = 0;
                double dot = 0;
                if (poisonTicks > 0) {
                    poisonTicks -= 10;
                    dot += poisonDps * 0.5;
                    mount.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, mount.getLocation().add(0, 1.0, 0), 2, 0.25, 0.25, 0.25, 0);
                }
                if (witherTicks > 0) {
                    witherTicks -= 10;
                    dot += witherDps * 0.5;
                    mount.getWorld().spawnParticle(Particle.SMOKE, mount.getLocation().add(0, 1.0, 0), 2, 0.25, 0.25, 0.25, 0);
                }
                if (dot > 0 && damage(dot, null, null)) {
                    return true;
                }
            }
        }
        if (lifetimeTicks > 0) {
            lifetimeTicks--;
            if (lifetimeTicks == 0) {
                alive = false;
                return true;
            }
        }
        return false;
    }

    public void removeEntities() {
        alive = false;
        if (hpDisplay != null && hpDisplay.isValid()) hpDisplay.remove();
        if (passenger != null && passenger.isValid()) passenger.remove();
        if (mount != null && mount.isValid()) mount.remove();
    }

    public boolean ownsEntity(Entity entity) {
        return entity != null && (entity.equals(mount) || entity.equals(passenger));
    }

    public World world() {
        return mount.getWorld();
    }
}
