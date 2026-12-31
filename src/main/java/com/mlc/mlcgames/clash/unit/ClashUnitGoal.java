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
        default boolean isMatchActive() { return true; }
        default void onUnitKilled(ClashUnit unit) {}
        default void onBuildingDestroyed(BuildingInstance building) {}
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
        boolean mustUseBridge = unit.spec().layer() == MoveLayer.GROUND
                || (unit.spec().layer() == MoveLayer.GROUND_JUMP_RIVER && !map.modifiers().allowRiverJump());
        RelPos myRel = RelPos.fromWorld(myLoc, map.origin());

        // 非 BUILDINGS_ONLY 才索敌敌方单位
        if (filter != TargetFilter.BUILDINGS_ONLY) {
            for (ClashUnit other : registry.unitsInRadius(myLoc.getX(), myLoc.getZ(), aggroRadius, unit.team().opposite())) {
                if (filter == TargetFilter.GROUND_ONLY && other.isAir()) continue;
                // 地面近战单位不隔河强行锁定对岸敌军（除非自身已在桥面上），避免被拉着无视河流斜穿
                if (mustUseBridge && unit.spec().range() < 3.5) {
                    RelPos otherRel = RelPos.fromWorld(other.location(), map.origin());
                    if (zones.crossesRiver(myRel, otherRel) && !isOnAnyBridge(myRel, 2.0)) continue;
                }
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

        boolean mustUseBridge = (layer == MoveLayer.GROUND) || (layer == MoveLayer.GROUND_JUMP_RIVER && !canJumpRiver);
        boolean wasInRiver = false;
        if (mustUseBridge) {
            RelPos fromRel = RelPos.fromWorld(cur, map.origin());
            RelPos toRel = RelPos.fromWorld(dest, map.origin());
            boolean crosses = zones.crossesRiver(fromRel, toRel);
            boolean inRiver = zones.isInRiver(fromRel.x(), fromRel.z());
            wasInRiver = inRiver;
            if (crosses || inRiver) {
                BridgeSpec bridge = zones.bestBridge(fromRel, toRel);
                if (bridge != null) {
                    // 按几何距离自动判定“近端桥口 / 远端桥口”，避免红蓝半场朝向相反或距离阈值振荡导致原地打转
                    boolean redIsCloser = fromRel.distanceXZ(bridge.redEntry()) <= fromRel.distanceXZ(bridge.blueEntry());
                    RelPos nearEntry = redIsCloser ? bridge.redEntry() : bridge.blueEntry();
                    RelPos farEntry = redIsCloser ? bridge.blueEntry() : bridge.redEntry();

                    // 计算当前位置偏离桥面中轴线的横向距离
                    boolean axisZ = map.river().axis() == com.mlc.mlcgames.clash.map.MapGeometry.Axis.Z;
                    double perpDist = axisZ
                            ? Math.abs(fromRel.x() - bridge.center().x())
                            : Math.abs(fromRel.z() - bridge.center().z());

                    if (crosses) {
                        // 未对齐桥通道前先走向近端桥口；一旦对齐或在河道内，单调直奔远端桥口，绝不回头或打转
                        if ((inRiver && perpDist <= 2.0) || perpDist <= 1.2 || fromRel.distanceXZ(nearEntry) <= 0.6) {
                            waypoint = farEntry.toWorld(cur.getWorld(), map.origin());
                        } else {
                            waypoint = nearEntry.toWorld(cur.getWorld(), map.origin());
                        }
                    } else if (inRiver && perpDist > 2.0) {
                        // 若被击退/意外落在非桥面的河道内，先向最近桥口靠拢走出河道，不直接涉水横穿
                        waypoint = nearEntry.toWorld(cur.getWorld(), map.origin());
                    } else if (inRiver) {
                        // 正在河道内的桥面上，若目标在河对岸方向则先离开河面再拐弯，避免斜穿半砖护栏/滴水石锥
                        double cFrom = map.river().coord(fromRel.x(), fromRel.z());
                        double cTo = map.river().coord(toRel.x(), toRel.z());
                        double cCenter = map.river().center();
                        if ((cTo - cCenter) * (cFrom - cCenter) <= 0) {
                            double cRed = map.river().coord(bridge.redEntry().x(), bridge.redEntry().z());
                            double cBlue = map.river().coord(bridge.blueEntry().x(), bridge.blueEntry().z());
                            RelPos exit = (Math.signum(cTo - cCenter) == Math.signum(cRed - cCenter))
                                    ? bridge.redEntry() : bridge.blueEntry();
                            waypoint = exit.toWorld(cur.getWorld(), map.origin());
                        }
                    }
                }
            }
        }

        double chargeBoost = 1.0;
        TraitSpec charge = findTrait(unit.spec().traits(), "CHARGE_DASH");
        if (charge != null) {
            int needTicks = Math.max(10, (int) Math.round(charge.dbl("charge-seconds", 1.8) * 20.0));
            unit.setChargeTicks(unit.chargeTicks() + 1);
            if (!unit.isCharging() && unit.chargeTicks() >= needTicks) {
                unit.setCharging(true);
                unit.world().playSound(cur, Sound.ENTITY_HORSE_GALLOP, 0.85f, 1.15f);
            }
            if (unit.isCharging()) {
                chargeBoost = charge.dbl("speed-multiplier", 1.85);
                if (unit.chargeTicks() % 2 == 0) {
                    unit.world().spawnParticle(Particle.CRIT, cur.clone().add(0, 0.9, 0), 3, 0.25, 0.2, 0.25, 0.04);
                    unit.world().spawnParticle(Particle.FLAME, cur.clone().add(0, 0.35, 0), 2, 0.2, 0.1, 0.2, 0.01);
                }
            }
        }

        double speedPerTick = (unit.spec().moveSpeed() * unit.currentSpeedMultiplier() * chargeBoost) / 20.0;
        Vector delta = waypoint.toVector().subtract(cur.toVector());
        delta.setY(0);
        double len = delta.length();
        if (len < 0.05) return;
        delta.multiply(Math.min(len, speedPerTick) / len);

        double nextX = cur.getX() + delta.getX();
        double nextZ = cur.getZ() + delta.getZ();

        // 地面单位轻量级建筑/主塔 XZ 避让推开与切向绕行（防止穿模与卡死，不影响空中单位和攻击距离）
        if (!unit.isAir()) {
            double[] adjusted = avoidStructuresXZ(unit, nextX, nextZ, delta.getX(), delta.getZ(), waypoint);
            nextX = adjusted[0];
            nextZ = adjusted[1];
        }

        // 硬性河岸防涉水钳制：不可跳河的地面单位在陆地上时，绝不允许在桥通道之外跨入河道
        if (mustUseBridge && !wasInRiver) {
            double relNextX = nextX - map.origin().x();
            double relNextZ = nextZ - map.origin().z();
            double cNext = map.river().coord(relNextX, relNextZ);
            double rCenter = map.river().center();
            double rHalf = map.river().halfWidth();
            if (Math.abs(cNext - rCenter) < rHalf - 0.05 && !isOnAnyBridge(new RelPos(relNextX, 0, relNextZ), 1.8)) {
                double relCurC = map.river().coord(cur.getX() - map.origin().x(), cur.getZ() - map.origin().z());
                double side = relCurC >= rCenter ? 1.0 : -1.0;
                double clampedWorldC = (map.river().axis() == com.mlc.mlcgames.clash.map.MapGeometry.Axis.Z
                        ? map.origin().z() : map.origin().x()) + rCenter + side * (rHalf + 0.05);
                if (map.river().axis() == com.mlc.mlcgames.clash.map.MapGeometry.Axis.Z) {
                    nextZ = clampedWorldC;
                } else {
                    nextX = clampedWorldC;
                }
            }
        }

        double groundY = resolveGroundY(cur.getWorld(), nextX, nextZ, cur.getY());
        double targetY = unit.isAir() ? groundY + 3.2 : groundY;
        double nextY;
        if (unit.isAir()) {
            nextY = cur.getY() + (targetY - cur.getY()) * 0.25;
        } else {
            // 地面单位经过半砖高低差时做平滑限速升降，避免半格硬跳与抖动
            double dy = targetY - cur.getY();
            double maxStepY = 0.25;
            nextY = cur.getY() + Math.clamp(dy, -maxStepY, maxStepY);
        }
        Location next = new Location(cur.getWorld(), nextX, nextY, nextZ);
        faceLocation(next, waypoint);
        unit.teleportTo(next);
        registry.updateUnitPosition(unit);
    }

    private boolean isOnAnyBridge(RelPos rel, double maxPerpDist) {
        boolean axisZ = map.river().axis() == com.mlc.mlcgames.clash.map.MapGeometry.Axis.Z;
        for (BridgeSpec br : map.bridges()) {
            double perp = axisZ
                    ? Math.abs(rel.x() - br.center().x())
                    : Math.abs(rel.z() - br.center().z());
            if (perp <= maxPerpDist) return true;
        }
        return false;
    }

    /** 地面单位绕开部署建筑圆形底座与主防御塔包围盒，若在内部（如法术落点偏心）则平滑推向最近外缘。 */
    private double[] avoidStructuresXZ(ClashUnit unit, double px, double pz, double dx, double dz, Location waypoint) {
        double pad = 0.25;
        double speed = Math.hypot(dx, dz);
        double hashSide = (unit.id().hashCode() & 1) == 0 ? 1.0 : -1.0;

        // 1. 部署建筑圆形避让
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive()) continue;
            double bx = b.location().getX();
            double bz = b.location().getZ();
            double minR = b.radius() + pad;
            double ox = px - bx;
            double oz = pz - bz;
            double dist = Math.hypot(ox, oz);
            if (dist < minR) {
                double nx, nz;
                if (dist < 1e-4) {
                    double ang = (unit.id().hashCode() & 0xFF) * (Math.PI * 2.0 / 256.0);
                    nx = Math.cos(ang);
                    nz = Math.sin(ang);
                } else {
                    nx = ox / dist;
                    nz = oz / dist;
                }
                px = bx + nx * minR;
                pz = bz + nz * minR;

                // 若目标不是该建筑且移动方向顶着中心，使用稳定不变的切向方向绕行（避免在正后方左右振荡卡死）
                if (unit.targetBuilding() != b && speed > 1e-4) {
                    double dot = (dx * nx + dz * nz) / speed;
                    if (dot < -0.15) {
                        double tx = -nz, tz = nx;
                        double wToCenterX = waypoint.getX() - bx;
                        double wToCenterZ = waypoint.getZ() - bz;
                        double align = wToCenterX * tx + wToCenterZ * tz;
                        double sign;
                        if (Math.abs(align) > 0.8) {
                            sign = align > 0 ? 1.0 : -1.0;
                        } else {
                            // 单位与目标几乎共线穿过圆心：用单位自身哈希固定一侧，绝不来回翻面
                            sign = hashSide;
                        }
                        px += tx * sign * speed * 1.15;
                        pz += tz * sign * speed * 1.15;
                    }
                }
            }
        }

        // 2. 存活主防御塔包围盒避让
        for (ClashTower t : hooks.towers()) {
            if (t.isDestroyed()) continue;
            var hb = t.worldHitbox();
            double minX = hb.getMinX() - pad;
            double maxX = hb.getMaxX() + pad;
            double minZ = hb.getMinZ() - pad;
            double maxZ = hb.getMaxZ() + pad;
            if (px > minX && px < maxX && pz > minZ && pz < maxZ) {
                double dLeft = px - minX;
                double dRight = maxX - px;
                double dBack = pz - minZ;
                double dFront = maxZ - pz;
                double minEdge = Math.min(Math.min(dLeft, dRight), Math.min(dBack, dFront));
                boolean slideX;
                if (minEdge == dLeft) { px = minX; slideX = false; }
                else if (minEdge == dRight) { px = maxX; slideX = false; }
                else if (minEdge == dBack) { pz = minZ; slideX = true; }
                else { pz = maxZ; slideX = true; }

                // 若目标不是该塔，基于固定的塔中心坐标/单位哈希选定唯一绕行侧，彻底消除主塔正后方左右卡死
                if (unit.targetTower() != t && speed > 1e-4) {
                    double cx = (minX + maxX) * 0.5;
                    double cz = (minZ + maxZ) * 0.5;
                    if (slideX) {
                        double dirX;
                        if (Math.abs(waypoint.getX() - cx) > 1.0) {
                            dirX = waypoint.getX() > cx ? 1.0 : -1.0;
                        } else if (Math.abs(px - cx) > 0.25) {
                            dirX = px > cx ? 1.0 : -1.0;
                        } else {
                            dirX = hashSide;
                        }
                        px += dirX * speed * 1.15;
                    } else {
                        double dirZ;
                        if (Math.abs(waypoint.getZ() - cz) > 1.0) {
                            dirZ = waypoint.getZ() > cz ? 1.0 : -1.0;
                        } else if (Math.abs(pz - cz) > 0.25) {
                            dirZ = pz > cz ? 1.0 : -1.0;
                        } else {
                            dirZ = hashSide;
                        }
                        pz += dirZ * speed * 1.15;
                    }
                }
            }
        }
        return new double[]{px, pz};
    }

    /** 探测目标 XZ 下方真实可站立顶面高度（跳过滴水石锥等装饰方块，收紧上探阈值避免吸附桥栏杆半砖）。 */
    private double resolveGroundY(World world, double x, double z, double curY) {
        if (world != null) {
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            int startY = (int) Math.floor(curY + 0.75);
            for (int dy = 0; dy <= 4; dy++) {
                var block = world.getBlockAt(bx, startY - dy, bz);
                var type = block.getType();
                if (type.isAir() || block.isPassable() || type == org.bukkit.Material.POINTED_DRIPSTONE) continue;
                var box = block.getBoundingBox();
                if (box.getHeight() > 0.05) {
                    return box.getMaxY();
                }
                return block.getY() + 1.0;
            }
        }
        return map.surfaceWorldYAt(x - map.origin().x(), z - map.origin().z());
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

        double attackDmg = spec.damage();
        TraitSpec charge = findTrait(spec.traits(), "CHARGE_DASH");
        boolean chargedHit = false;
        if (charge != null) {
            if (unit.isCharging()) {
                chargedHit = true;
                attackDmg *= charge.dbl("damage-multiplier", 2.0);
                unit.world().spawnParticle(Particle.TOTEM_OF_UNDYING, unit.location().add(0, 1.2, 0), 14, 0.4, 0.4, 0.4, 0.08);
                unit.world().playSound(unit.location(), Sound.ITEM_TRIDENT_THUNDER, 0.55f, 1.6f);
            }
            unit.resetCharge();
        }

        if (spec.projectile() != null) {
            Location from = unit.attackOrigin();
            Location to = targetPoint(unit);
            if (to != null) {
                launchProjectile(unit, from, to.clone().add(0, 0.8, 0), spec.projectile(), attackDmg, spec.splashRadius());
            }
        } else {
            dealSingleOrSplashHit(unit, attackDmg, spec.splashRadius());
            if (chargedHit && unit.targetUnit() != null && unit.targetUnit().isAlive()) {
                unit.targetUnit().applyKnockback(unit.location(), charge.dbl("knockback", 1.8), 0.25);
                registry.updateUnitPosition(unit.targetUnit());
            }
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
            String proj = unit.spec().projectile() != null ? unit.spec().projectile() : "SMALL_FIREBALL";
            launchProjectile(unit, unit.attackOrigin(), to.clone().add(0, 0.8, 0), proj,
                    unit.spec().damage(), unit.spec().splashRadius());
        }
    }

    /** 数据驱动投射物飞行动画（恶魂火球/烈焰小火球/风弹/毒药/三叉戟等），命中后再结算伤害并零残留销毁。 */
    private void launchProjectile(ClashUnit attacker, Location from, Location to, String projectileType,
                                  double dmg, double splash) {
        World world = from.getWorld();
        if (world == null) return;
        String type = projectileType.trim().toUpperCase();

        org.bukkit.Material itemMat = switch (type) {
            case "FIREBALL", "SMALL_FIREBALL" -> org.bukkit.Material.FIRE_CHARGE;
            case "FIRE_ARROW" -> org.bukkit.Material.SPECTRAL_ARROW;
            case "MORTAR_SHELL" -> org.bukkit.Material.COAL_BLOCK;
            case "WIND_CHARGE" -> org.bukkit.Material.WIND_CHARGE;
            case "SPLASH_POTION" -> org.bukkit.Material.SPLASH_POTION;
            case "TRIDENT" -> org.bukkit.Material.TRIDENT;
            default -> null;
        };

        if (itemMat == null) {
            // 普通箭矢 / 连弩速射箭矢：先画轨迹与音效，再结算伤害（避免打死目标后特效丢失）
            drawProjectileTrail(from, to, "RAPID_ARROW".equals(type) ? Particle.ENCHANTED_HIT : Particle.CRIT);
            world.playSound(from, Sound.ENTITY_ARROW_SHOOT, "RAPID_ARROW".equals(type) ? 0.35f : 0.55f,
                    "RAPID_ARROW".equals(type) ? 1.45f : 1.15f);
            dealSingleOrSplashHit(attacker, dmg, splash);
            return;
        }

        double dist = Math.max(1.0, from.distance(to));
        float scale = switch (type) {
            case "FIREBALL" -> 1.45f;
            case "MORTAR_SHELL" -> 1.15f;
            case "SMALL_FIREBALL" -> 0.7f;
            case "FIRE_ARROW" -> 0.95f;
            case "WIND_CHARGE" -> 0.9f;
            default -> 0.85f;
        };
        double speedBlocksPerTick = switch (type) {
            case "FIREBALL" -> 0.75;
            case "MORTAR_SHELL" -> 0.6;
            case "SMALL_FIREBALL" -> 0.95;
            case "FIRE_ARROW" -> 1.2;
            case "WIND_CHARGE" -> 1.05;
            case "SPLASH_POTION" -> 0.8;
            default -> 1.15;
        };
        int flightTicks = Math.max(3, Math.min(40, (int) Math.ceil(dist / speedBlocksPerTick)));
        Particle trail = switch (type) {
            case "FIREBALL", "SMALL_FIREBALL", "FIRE_ARROW" -> Particle.FLAME;
            case "MORTAR_SHELL" -> Particle.CAMPFIRE_COSY_SMOKE;
            case "WIND_CHARGE" -> Particle.CLOUD;
            case "SPLASH_POTION" -> Particle.WITCH;
            default -> Particle.CRIT;
        };
        Sound shootSound = switch (type) {
            case "FIREBALL" -> Sound.ENTITY_GHAST_SHOOT;
            case "MORTAR_SHELL" -> Sound.ENTITY_GENERIC_EXPLODE;
            case "SMALL_FIREBALL" -> Sound.ENTITY_BLAZE_SHOOT;
            case "FIRE_ARROW" -> Sound.ENTITY_ARROW_SHOOT;
            case "WIND_CHARGE" -> Sound.ENTITY_WIND_CHARGE_THROW;
            case "SPLASH_POTION" -> Sound.ENTITY_WITCH_THROW;
            case "TRIDENT" -> Sound.ITEM_TRIDENT_THROW;
            default -> Sound.ENTITY_ARROW_SHOOT;
        };
        world.playSound(from, shootSound, "FIREBALL".equals(type) ? 1.1f : 0.65f,
                "FIRE_ARROW".equals(type) ? 1.25f : ("MORTAR_SHELL".equals(type) ? 0.55f : 1.0f));

        var display = world.spawn(from, org.bukkit.entity.ItemDisplay.class, d -> {
            d.setItemStack(new org.bukkit.inventory.ItemStack(itemMat));
            d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
            d.setTransformation(new org.bukkit.util.Transformation(
                    new org.joml.Vector3f(), new org.joml.AxisAngle4f(),
                    new org.joml.Vector3f(scale, scale, scale), new org.joml.AxisAngle4f()
            ));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.setInvulnerable(true);
        });
        registry.trackEntity(display);

        int[] tick = {0};
        Runnable[] holder = new Runnable[1];
        holder[0] = () -> {
            if (!display.isValid() || tick[0] >= flightTicks) {
                if (display.isValid()) display.remove();
                registry.untrackEntity(display);
                registry.removeSpellEffect(holder[0]);
                // 命中视觉特效与音效
                if ("FIREBALL".equals(type) || "MORTAR_SHELL".equals(type)) {
                    world.spawnParticle(Particle.EXPLOSION_EMITTER, to, 1, 0.25, 0.25, 0.25, 0);
                    world.playSound(to, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.95f);
                } else if ("SMALL_FIREBALL".equals(type) || "FIRE_ARROW".equals(type)) {
                    world.spawnParticle(Particle.FLAME, to, "FIRE_ARROW".equals(type) ? 14 : 8, 0.45, 0.35, 0.45, 0.04);
                } else if ("WIND_CHARGE".equals(type)) {
                    world.spawnParticle(Particle.GUST_EMITTER_SMALL, to, 1, 0.3, 0.2, 0.3, 0);
                    world.playSound(to, Sound.ENTITY_WIND_CHARGE_WIND_BURST, 0.7f, 1.0f);
                } else if ("SPLASH_POTION".equals(type)) {
                    world.spawnParticle(Particle.WITCH, to, 16, 0.6, 0.35, 0.6, 0.05);
                    world.spawnParticle(Particle.HAPPY_VILLAGER, to, 10, 0.55, 0.3, 0.55, 0.03);
                    world.playSound(to, Sound.ENTITY_SPLASH_POTION_BREAK, 0.8f, 1.0f);
                }
                dealSplashAt(attacker, to, dmg, splash);
                return;
            }
            double t = (double) tick[0] / flightTicks;
            double arcY = switch (type) {
                case "SPLASH_POTION" -> Math.sin(t * Math.PI) * 1.6;
                case "FIRE_ARROW" -> Math.sin(t * Math.PI) * 1.2;
                case "MORTAR_SHELL" -> Math.sin(t * Math.PI) * 5.2;
                default -> 0.0;
            };
            Location cur = new Location(world,
                    from.getX() + (to.getX() - from.getX()) * t,
                    from.getY() + (to.getY() - from.getY()) * t + arcY,
                    from.getZ() + (to.getZ() - from.getZ()) * t);
            display.teleport(cur);
            world.spawnParticle(trail, cur, "FIREBALL".equals(type) ? 3 : 1, 0.12, 0.12, 0.12, 0.01);
            if ("FIREBALL".equals(type)) {
                world.spawnParticle(Particle.SMOKE, cur, 2, 0.15, 0.15, 0.15, 0.01);
            }
            tick[0]++;
        };
        registry.addSpellEffect(holder[0]);
    }

    private void dealSplashAt(ClashUnit attacker, Location center, double dmg, double splash) {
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
            dealSingleOrSplashHit(attacker, dmg, 0.0);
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
                case "KNOCKBACK" -> {
                    victim.applyKnockback(attacker.location(), t.dbl("strength", 1.0), 0.15);
                    registry.updateUnitPosition(victim);
                }
                case "KNOCKUP" -> {
                    victim.applyKnockback(attacker.location(), 0.25, t.dbl("strength", 0.7));
                    registry.updateUnitPosition(victim);
                }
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
                    else {
                        e.applyKnockback(unit.location(), roar.dbl("knockback", 1.35), 0.2);
                        registry.updateUnitPosition(e);
                    }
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
        Vector dir = to.toVector().subtract(start.toVector()).setY(0);
        if (dir.lengthSquared() < 1e-4) {
            dir = new Vector(0, 0, caster.team() == TeamSide.RED ? 1 : -1);
        } else {
            dir.normalize();
        }
        caster.mount().swingMainHand();
        caster.world().playSound(start, Sound.ENTITY_EVOKER_PREPARE_ATTACK, 0.9f, 1.05f);
        int steps = Math.max(1, (int) Math.ceil(length));
        Vector finalDir = dir.clone();
        int[] fangIdx = {1};
        int[] tick = {0};
        Runnable[] waveHolder = new Runnable[1];
        waveHolder[0] = () -> {
            if (fangIdx[0] > steps) {
                registry.removeSpellEffect(waveHolder[0]);
                return;
            }
            if (tick[0] % 2 == 0) {
                double fx = start.getX() + finalDir.getX() * fangIdx[0];
                double fz = start.getZ() + finalDir.getZ() * fangIdx[0];
                double fy = resolveGroundY(caster.world(), fx, fz, start.getY());
                Location p = new Location(caster.world(), fx, fy, fz);
                EvokerFangs fang = caster.world().spawn(p, EvokerFangs.class);
                registry.trackEntity(fang);
                fangIdx[0]++;
            }
            tick[0]++;
        };
        registry.addSpellEffect(waveHolder[0]);
        caster.world().playSound(start, Sound.ENTITY_EVOKER_FANGS_ATTACK, 0.85f, 1.0f);
        hitLineEnemies(caster, start, dir, length, width * 0.5, caster.spec().damage(), 1.0, 0.0, true);
    }

    private void castSonicBoom(ClashUnit caster, Location to, TraitSpec spec) {
        double length = spec.dbl("length", 7.0);
        double width = spec.dbl("width", 1.6);
        double dmg = spec.dbl("damage", 260);
        double towerRatio = spec.dbl("tower-ratio", 0.5);
        double kb = spec.dbl("knockback", 1.2);
        Location start = caster.location().clone().add(0, 1.3, 0);
        Vector dir = to.toVector().subtract(start.toVector()).setY(0);
        if (dir.lengthSquared() < 1e-4) {
            dir = new Vector(0, 0, caster.team() == TeamSide.RED ? 1 : -1);
        } else {
            dir.normalize();
        }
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
                else if (kb > 0) {
                    u.applyKnockback(start, kb, 0.2);
                    registry.updateUnitPosition(u);
                }
            }
        }
        for (BuildingInstance b : registry.allBuildings()) {
            if (!b.isAlive() || b.team() == caster.team()) continue;
            Vector rel = b.location().toVector().subtract(start.toVector()).setY(0);
            double along = rel.dot(dir);
            if (along < 0 || along > length + b.radius()) continue;
            double perp = rel.clone().subtract(dir.clone().multiply(along)).length();
            if (perp <= halfWidth + b.radius() + 0.3) {
                if (b.damage(dmg)) {
                    handleBuildingDeath(b);
                    registry.removeBuilding(b);
                }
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
        dest.setY(resolveGroundY(ender.world(), dest.getX(), dest.getZ(), target.location().getY()));
        ender.world().spawnParticle(Particle.PORTAL, ender.location().add(0, 1.0, 0), 16, 0.4, 0.6, 0.4, 0.1);
        ender.teleportTo(dest);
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
        TraitSpec minRangeTrait = b.spec().findTrait("MIN_RANGE");
        double minRange = minRangeTrait != null ? minRangeTrait.dbl("min", 0.0) : 0.0;

        ClashUnit bestUnit = null;
        ClashTower bestTower = null;
        double bestDist = Double.MAX_VALUE;
        for (ClashUnit u : registry.unitsInRadius(b.location().getX(), b.location().getZ(), range + b.radius(), b.team().opposite())) {
            if (b.spec().target() == TargetFilter.GROUND_ONLY && u.isAir()) continue;
            double d = b.distanceTo(u.location());
            if (d >= minRange && d <= range && d < bestDist) {
                bestDist = d;
                bestUnit = u;
            }
        }
        // 超远攻城建筑（连弩高塔/迫击炮）在射程内无敌军时可直接跨河打击敌方防御塔
        if (bestUnit == null) {
            for (ClashTower t : hooks.towers()) {
                if (t.isDestroyed() || t.team() == b.team()) continue;
                double d = t.distanceTo(b.location()) - b.radius();
                if (d >= minRange && d <= range && d < bestDist) {
                    bestDist = d;
                    bestTower = t;
                }
            }
        }
        if (bestUnit == null && bestTower == null) {
            b.resetBeam();
            b.setAttackCooldownTicks(2);
            return;
        }
        Location targetLoc = bestUnit != null ? bestUnit.location() : bestTower.centerLocation();
        if (b.coreEntity() != null) face(b.coreEntity(), targetLoc);

        double dmg = b.spec().damage();
        Location muzzle = b.location().clone().add(0, b.spec().coreOffsetY() + 0.5, 0);
        Location impact = targetLoc.clone().add(0, 0.8, 0);
        TraitSpec ramp = b.spec().findTrait("RAMP_UP_BEAM");
        String proj = b.spec().projectile();
        if (ramp != null) {
            UUID tid = bestUnit != null ? bestUnit.id() : UUID.nameUUIDFromBytes(bestTower.id().getBytes());
            int stepTicks = (int) Math.round(b.spec().attackIntervalSec() * 20);
            b.advanceBeam(tid, stepTicks);
            double sec = b.beamDurationTicks() / 20.0;
            double stepSec = ramp.dbl("step-seconds", 2.0);
            dmg = sec >= stepSec * 2 ? ramp.dbl("tier3", 340) : (sec >= stepSec ? ramp.dbl("tier2", 110) : ramp.dbl("tier1", 35));
            drawProjectileTrail(muzzle, impact, Particle.FLAME);
        } else if ("MORTAR_SHELL".equalsIgnoreCase(proj)) {
            launchBuildingShell(b, muzzle, impact, dmg, b.spec().splashRadius());
            int baseCd = Math.max(2, (int) Math.round(b.spec().attackIntervalSec() * 20.0));
            b.setAttackCooldownTicks(Math.max(2, (int) Math.round(baseCd / b.currentAttackSpeedMultiplier())));
            return;
        } else if ("RAPID_ARROW".equalsIgnoreCase(proj)) {
            drawProjectileTrail(muzzle, impact, Particle.ENCHANTED_HIT);
            b.location().getWorld().playSound(muzzle, Sound.ENTITY_ARROW_SHOOT, 0.32f, 1.55f);
        } else {
            drawProjectileTrail(muzzle, impact, Particle.CRIT);
        }

        double splash = b.spec().splashRadius();
        if (splash > 0.05) {
            for (ClashUnit e : registry.unitsInRadius(targetLoc.getX(), targetLoc.getZ(), splash, b.team().opposite())) {
                if (b.spec().target() == TargetFilter.GROUND_ONLY && e.isAir()) continue;
                if (e.damage(dmg, null, null)) { handleUnitDeath(e); registry.removeUnit(e); }
            }
            for (ClashTower t : hooks.towers()) {
                if (!t.isDestroyed() && t.team() != b.team() && t.distanceTo(targetLoc) <= splash) {
                    boolean dead = t.damage(dmg);
                    hooks.onTowerDamaged(b.ownerUuid(), t, dead);
                }
            }
        } else if (bestUnit != null) {
            if (bestUnit.damage(dmg, null, null)) { handleUnitDeath(bestUnit); registry.removeUnit(bestUnit); }
        } else if (bestTower != null) {
            boolean dead = bestTower.damage(dmg);
            hooks.onTowerDamaged(b.ownerUuid(), bestTower, dead);
        }
        int baseCd = Math.max(2, (int) Math.round(b.spec().attackIntervalSec() * 20.0));
        b.setAttackCooldownTicks(Math.max(2, (int) Math.round(baseCd / b.currentAttackSpeedMultiplier())));
    }

    /** 迫击炮高抛炮弹飞行动画（BlockDisplay 弧线坠落 + 命中爆炸范围结算）。 */
    private void launchBuildingShell(BuildingInstance b, Location from, Location to, double dmg, double splash) {
        World world = from.getWorld();
        if (world == null) return;
        world.playSound(from, Sound.ENTITY_GENERIC_EXPLODE, 0.65f, 0.55f);
        double dist = Math.max(1.0, from.distance(to));
        int flightTicks = Math.max(10, Math.min(64, (int) Math.ceil(dist / 0.5)));
        var display = world.spawn(from, org.bukkit.entity.ItemDisplay.class, d -> {
            d.setItemStack(new org.bukkit.inventory.ItemStack(org.bukkit.Material.COAL_BLOCK));
            d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            d.setTransformation(new org.bukkit.util.Transformation(
                    new org.joml.Vector3f(), new org.joml.AxisAngle4f(),
                    new org.joml.Vector3f(1.1f, 1.1f, 1.1f), new org.joml.AxisAngle4f()
            ));
            d.setTeleportDuration(2);
            d.setPersistent(false);
            d.setInvulnerable(true);
        });
        registry.trackEntity(display);
        int[] tick = {0};
        Runnable[] holder = new Runnable[1];
        holder[0] = () -> {
            if (!display.isValid() || tick[0] >= flightTicks) {
                if (display.isValid()) display.remove();
                registry.untrackEntity(display);
                registry.removeSpellEffect(holder[0]);
                world.spawnParticle(Particle.EXPLOSION_EMITTER, to, 1, 0.3, 0.3, 0.3, 0);
                world.playSound(to, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.85f);
                for (ClashUnit e : registry.unitsInRadius(to.getX(), to.getZ(), splash, b.team().opposite())) {
                    if (b.spec().target() == TargetFilter.GROUND_ONLY && e.isAir()) continue;
                    if (e.damage(dmg, null, null)) { handleUnitDeath(e); registry.removeUnit(e); }
                }
                for (ClashTower t : hooks.towers()) {
                    if (!t.isDestroyed() && t.team() != b.team() && t.distanceTo(to) <= splash) {
                        boolean dead = t.damage(dmg);
                        hooks.onTowerDamaged(b.ownerUuid(), t, dead);
                    }
                }
                return;
            }
            double t = (double) tick[0] / flightTicks;
            double arcY = Math.sin(t * Math.PI) * 5.8;
            Location cur = new Location(world,
                    from.getX() + (to.getX() - from.getX()) * t,
                    from.getY() + (to.getY() - from.getY()) * t + arcY,
                    from.getZ() + (to.getZ() - from.getZ()) * t);
            display.teleport(cur);
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, cur, 2, 0.1, 0.1, 0.1, 0.01);
            tick[0]++;
        };
        registry.addSpellEffect(holder[0]);
    }

    public void handleUnitDeath(ClashUnit unit) {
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

    public void handleBuildingDeath(BuildingInstance b) {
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
                if (!hooks.isMatchActive()) return;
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
