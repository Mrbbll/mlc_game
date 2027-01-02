package com.mlc.mlcgames.bank.utils;

import com.mlc.mlcgames.Teammanager;
import io.papermc.paper.entity.TeleportFlag;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Wolf;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Team;

import java.util.Collection;
import java.util.UUID;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

/**
 * 银行游戏倒地会话（无潜匿贝 / 无碰撞箱方案）：
 * - 使用 Paper 原生固定姿态 player.setPose(Pose.SWIMMING, true) 让服务器与所有其他玩家看到倒地平躺，
 *   完全不生成 Shulker / ItemDisplay，不产生任何挡路碰撞箱；
 * - 仅向倒地玩家本人发送头顶假屏障包 (sendBlockChange)，让其自身客户端镜头也保持低姿匍匐，
 *   其他玩家既看不到也不会撞到。
 */
public class Setplayerlaydown {
    private static final BlockData FAKE_BARRIER_DATA = Material.BARRIER.createBlockData();

    public static NamespacedKey getNoJumpKey() {
        return new NamespacedKey(instance, "bank_downed_no_jump");
    }

    public static void applyNoJump(Player player) {
        if (player == null) {
            return;
        }
        AttributeInstance attr = player.getAttribute(Attribute.JUMP_STRENGTH);
        if (attr == null) {
            return;
        }
        NamespacedKey key = getNoJumpKey();
        attr.removeModifier(key);
        // 使用 addTransientModifier，绝不写入玩家 playerdata 存档，即使强杀/崩服也不会永久锁跳跃
        attr.addTransientModifier(new AttributeModifier(key, -1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    public static void removeNoJump(Player player) {
        if (player == null) {
            return;
        }
        AttributeInstance attr = player.getAttribute(Attribute.JUMP_STRENGTH);
        if (attr != null) {
            attr.removeModifier(getNoJumpKey());
        }
    }

    public BukkitTask tp;
    public BukkitTask savetask;
    private BukkitTask carrySyncTask;
    public Location location;
    public boolean issaved;
    public int savetime;
    private final UUID playerUuid;
    private UUID carrierUuid;
    private boolean resyncingPose = false;
    private boolean carryStateSaved = false;
    private boolean prevAllowFlight = false;
    private boolean prevFlying = false;
    private boolean prevGravity = true;
    private boolean prevCollidable = true;

    private Location fakeBarrierLoc;
    private BlockData originalBlockData;

    public Setplayerlaydown(Player player) {
        this.playerUuid = player.getUniqueId();
        this.savetime = Math.max(1, bankgame.savetimeConfig);
        this.issaved = false;
        this.location = player.getLocation().clone();

        bankgame.downedPlayers.add(playerUuid);
        bankgame.laydownSessions.put(playerUuid, this);

        // 倒地瞬间立刻清除所有已锁定该玩家的狗/生物仇恨
        for (Entity entity : player.getWorld().getEntities()) {
            if (entity instanceof Mob mob && player.equals(mob.getTarget())) {
                mob.setTarget(null);
                if (mob instanceof Wolf wolf) {
                    wolf.setAngry(false);
                }
            }
        }

        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 9999 * 20, 255, true, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 9999 * 20, 255, true, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 9999 * 20, 255, true, false));
        // 保留 LUCK 作为兼容标记，实际逻辑优先以 bankgame.isDowned(player) 为准
        player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 9999 * 20, 1, true, false));
        applyNoJump(player);

        // 零碰撞箱固定倒地姿态（对服务器 hitbox 和所有其他玩家生效）
        player.setPose(Pose.SWIMMING, true);
        updateSelfFakeBarrier(player);

        tp = new BukkitRunnable() {
            private int ticks = 0;

            @Override
            public void run() {
                if (issaved || !bankgame.isStart || !player.isOnline()) {
                    restoreVisuals(player);
                    this.cancel();
                    return;
                }
                // 确保固定姿态未被其他插件覆盖（放下后重同步期间不抢先覆盖）
                if (!resyncingPose && (player.getPose() != Pose.SWIMMING || !player.hasFixedPose())) {
                    player.setPose(Pose.SWIMMING, true);
                }
                if (carrierUuid == null) {
                    updateSelfFakeBarrier(player);
                } else {
                    clearSelfFakeBarrier(player);
                }

                if (ticks % 10 == 0) {
                    if (carrierUuid != null) {
                        Player carrier = Bukkit.getPlayer(carrierUuid);
                        String cname = carrier != null ? carrier.getName() : "玩家";
                        Team myTeam = Teammanager.getPlayerTeam(player);
                        Team carrierTeam = carrier != null ? Teammanager.getPlayerTeam(carrier) : null;
                        boolean sameTeam = myTeam != null && myTeam.equals(carrierTeam);
                        if (sameTeam) {
                            player.sendActionBar(miniMessage.deserialize("<b><green>你已被队友 " + cname + " 举起"));
                        } else {
                            String role = Teammanager.bankgame_policeteam.equals(carrierTeam) ? "警察"
                                    : (Teammanager.bankgame_thiefteam.equals(carrierTeam) ? "小偷" : "玩家");
                            player.sendActionBar(miniMessage.deserialize("<b><aqua>你已被" + role + " " + cname + " 举起，无法挣脱"));
                        }
                    } else {
                        player.sendActionBar(miniMessage.deserialize("<b><red>你已被击倒，等待队友救援"));
                    }
                }
                ticks++;
            }
        }.runTaskTimer(instance, 0, 2);

        savetask = new BukkitRunnable() {
            @Override
            public void run() {
                if (issaved || !bankgame.isStart || !player.isOnline()) {
                    restoreVisuals(player);
                    this.cancel();
                    return;
                }
                Team targetTeam = Teammanager.getPlayerTeam(player);
                if (targetTeam == null) {
                    restoreVisuals(player);
                    this.cancel();
                    return;
                }
                // 被搬运期间禁止救援，并重置救援进度
                if (carrierUuid != null) {
                    savetime = Math.max(1, bankgame.savetimeConfig);
                    return;
                }
                boolean hasfriend = false;
                location = player.getLocation();
                double r = Math.max(1.2, bankgame.interactRadius);
                double h = Math.max(1.2, bankgame.interactHeight);
                Collection<Entity> ent = location.getNearbyEntities(r, h, r);
                for (Entity entity : ent) {
                    if (entity instanceof Player rescuer) {
                        Team rescuerTeam = Teammanager.getPlayerTeam(rescuer);
                        if (!rescuer.equals(player)
                                && rescuerTeam != null
                                && rescuerTeam.equals(targetTeam)
                                && !bankgame.isDowned(rescuer)) {
                            hasfriend = true;
                            savetime -= 1;
                            rescuer.sendActionBar(miniMessage.deserialize("<#0dff0d><b>正在救援 " + player.getName() + " 剩余 " + Math.max(0, savetime) + "s"));
                            player.sendActionBar(miniMessage.deserialize("<#0dff0d><b>" + rescuer.getName() + " 正在救援你 (" + Math.max(0, savetime) + "s)"));
                            player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 2);
                            rescuer.playSound(rescuer, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 2);
                            if (savetime <= 0) {
                                instance.getServer().broadcast(miniMessage.deserialize("<head:" + rescuer.getName() + "> <b>SAVE<green> ✔ -> <reset><head:" + player.getName() + ">"));
                                saveplayer(player);
                                player.playSound(player, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1, 1);
                            }
                            break;
                        }
                    }
                }
                if (!hasfriend) {
                    savetime = Math.max(1, bankgame.savetimeConfig);
                }
            }
        }.runTaskTimer(instance, 0, 20);
    }

    public UUID getCarrierUuid() {
        return carrierUuid;
    }

    public void setCarried(UUID carrierUuid, Player downed) {
        this.carrierUuid = carrierUuid;
        this.resyncingPose = false;
        if (downed != null && downed.isOnline()) {
            clearSelfFakeBarrier(downed);
            if (!carryStateSaved) {
                prevAllowFlight = downed.getAllowFlight();
                prevFlying = downed.isFlying();
                prevGravity = downed.hasGravity();
                prevCollidable = downed.isCollidable();
                carryStateSaved = true;
            }
            // 不使用 addPassenger（原版客户端骑乘时强制渲染成坐姿），
            // 改为关闭实体碰撞 + 无重力 + 1 tick 头顶跟随 + 固定 Pose.SWIMMING，维持平躺趴姿。
            downed.setCollidable(false);
            downed.setGravity(false);
            downed.setAllowFlight(true);
            downed.setFallDistance(0f);
            downed.setPose(Pose.SWIMMING, true);
            startCarrySyncTask(downed);
        }
    }

    private void startCarrySyncTask(Player downed) {
        stopCarrySyncTask();
        carrySyncTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (issaved || !bankgame.isStart || carrierUuid == null || !downed.isOnline()) {
                    this.cancel();
                    carrySyncTask = null;
                    return;
                }
                Player carrier = Bukkit.getPlayer(carrierUuid);
                if (carrier == null || !carrier.isOnline() || !bankgame.isCarrying(carrier)) {
                    this.cancel();
                    carrySyncTask = null;
                    return;
                }
                Location cLoc = carrier.getLocation();
                if (cLoc.getWorld() == null) {
                    return;
                }
                // 略微抬高并避开搬运者头部/视线高度（站立头顶 1.80、眼高 1.62；潜行头顶 1.50、眼高 1.27）
                double yOffset = carrier.isSneaking() ? 1.65 : 2.00;
                Location carryLoc = new Location(cLoc.getWorld(), cLoc.getX(), cLoc.getY() + yOffset, cLoc.getZ(), 0f, 0f);
                downed.setFallDistance(0f);
                downed.teleport(carryLoc, PlayerTeleportEvent.TeleportCause.PLUGIN,
                        TeleportFlag.Relative.YAW, TeleportFlag.Relative.PITCH);
                if (downed.getPose() != Pose.SWIMMING || !downed.hasFixedPose()) {
                    downed.setPose(Pose.SWIMMING, true);
                }
            }
        }.runTaskTimer(instance, 0, 1);
    }

    private void stopCarrySyncTask() {
        if (carrySyncTask != null && !carrySyncTask.isCancelled()) {
            carrySyncTask.cancel();
        }
        carrySyncTask = null;
    }

    private void restoreCarryPhysics(Player downed) {
        stopCarrySyncTask();
        if (carryStateSaved) {
            carryStateSaved = false;
            if (downed != null && downed.isOnline()) {
                downed.setCollidable(prevCollidable);
                downed.setGravity(prevGravity);
                downed.setFlying(prevFlying);
                downed.setAllowFlight(prevAllowFlight);
                downed.setFallDistance(0f);
            }
        } else if (downed != null && downed.isOnline()) {
            downed.setCollidable(true);
            downed.setGravity(true);
            downed.setFallDistance(0f);
        }
    }

    public void setReleased(Player downed) {
        this.carrierUuid = null;
        restoreCarryPhysics(downed);
        if (downed != null && downed.isOnline() && !issaved) {
            updateSelfFakeBarrier(downed);
            // 先切回 STANDING 再于下一 tick 切回固定 SWIMMING，强制服务端重发 ENTITY_METADATA(POSE=SWIMMING)，
            // 解决放下/传送同 tick 时警察/其他玩家客户端仍显示站立姿态的问题。
            resyncingPose = true;
            downed.setPose(Pose.STANDING, false);
            Bukkit.getScheduler().runTaskLater(instance, () -> {
                resyncingPose = false;
                if (!issaved && bankgame.isStart && carrierUuid == null && downed.isOnline()) {
                    downed.setPose(Pose.SWIMMING, true);
                    updateSelfFakeBarrier(downed);
                }
            }, 1L);
        }
    }

    private void saveplayer(Player player) {
        issaved = true;
        resyncingPose = false;
        detachFromCarrier(player);
        bankgame.downedPlayers.remove(playerUuid);
        bankgame.laydownSessions.remove(playerUuid);

        player.removePotionEffect(PotionEffectType.REGENERATION);
        player.removePotionEffect(PotionEffectType.WEAKNESS);
        player.removePotionEffect(PotionEffectType.SLOWNESS);
        player.removePotionEffect(PotionEffectType.LUCK);
        removeNoJump(player);
        // 起身给 2 秒抗性提升防止瞬间被守尸秒杀
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 40, 2, true, false));
        restoreVisuals(player);
        cancelTasks();
    }

    public void forceCancel(Player player) {
        issaved = true;
        resyncingPose = false;
        detachFromCarrier(player);
        bankgame.downedPlayers.remove(playerUuid);
        bankgame.laydownSessions.remove(playerUuid);
        if (player != null && player.isOnline()) {
            player.removePotionEffect(PotionEffectType.REGENERATION);
            player.removePotionEffect(PotionEffectType.WEAKNESS);
            player.removePotionEffect(PotionEffectType.SLOWNESS);
            player.removePotionEffect(PotionEffectType.LUCK);
            removeNoJump(player);
        }
        restoreVisuals(player);
        cancelTasks();
    }

    private void detachFromCarrier(Player downed) {
        restoreCarryPhysics(downed);
        if (carrierUuid == null) {
            return;
        }
        UUID oldCarrierId = carrierUuid;
        carrierUuid = null;
        bankgame.carryingPlayers.remove(oldCarrierId);
        bankgame.carryStartTimeMs.remove(oldCarrierId);
        Player carrier = Bukkit.getPlayer(oldCarrierId);
        if (carrier != null) {
            if (downed != null && carrier.getPassengers().contains(downed)) {
                carrier.removePassenger(downed);
            }
            if (carrier.isOnline() && !bankgame.isDowned(carrier)) {
                carrier.removePotionEffect(PotionEffectType.SLOWNESS);
            }
        }
    }

    /** 仅向倒地玩家本人发送头顶假屏障，使其自身镜头保持匍匐高度而不影响其他任何实体。 */
    private void updateSelfFakeBarrier(Player player) {
        if (!player.isOnline()) return;
        Block aboveHead = player.getLocation().getBlock().getRelative(0, 1, 0);
        Location newLoc = aboveHead.getLocation();

        if (fakeBarrierLoc != null && fakeBarrierLoc.equals(newLoc)) {
            return;
        }
        clearSelfFakeBarrier(player);
        if (aboveHead.isPassable()) {
            fakeBarrierLoc = newLoc;
            originalBlockData = aboveHead.getBlockData();
            player.sendBlockChange(fakeBarrierLoc, FAKE_BARRIER_DATA);
        }
    }

    private void clearSelfFakeBarrier(Player player) {
        if (fakeBarrierLoc != null && originalBlockData != null) {
            if (player != null && player.isOnline()
                    && fakeBarrierLoc.getWorld() != null
                    && fakeBarrierLoc.getWorld().equals(player.getWorld())) {
                player.sendBlockChange(fakeBarrierLoc, originalBlockData);
            }
            fakeBarrierLoc = null;
            originalBlockData = null;
        }
    }

    private void restoreVisuals(Player player) {
        if (player != null && player.isOnline()) {
            clearSelfFakeBarrier(player);
            player.setPose(Pose.STANDING, false);
        }
    }

    private void cancelTasks() {
        stopCarrySyncTask();
        if (tp != null && !tp.isCancelled()) {
            tp.cancel();
        }
        if (savetask != null && !savetask.isCancelled()) {
            savetask.cancel();
        }
    }
}
