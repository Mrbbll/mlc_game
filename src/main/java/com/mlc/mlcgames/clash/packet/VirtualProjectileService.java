package com.mlc.mlcgames.clash.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.world.states.type.StateType;
import com.github.retrooper.packetevents.protocol.world.states.type.StateTypes;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 纯发包虚拟投射物与法术展示实体服务（零服务端实体、零地形破坏、局末零残留）：
 * 1) 防御塔飞行火球（FIRE_CHARGE ItemDisplay）
 * 2) 冰冻法术拉长冰柱群（BLUE_ICE / PACKED_ICE BlockDisplay，破土升起 + 到期碎裂）
 * 3) 药水法术范围晶体光环（紫红/酸绿染色玻璃 BlockDisplay，强化狂暴/剧毒辨识度）
 */
public final class VirtualProjectileService {
    private static final int IDX_INTERP_DELAY = 8;
    private static final int IDX_INTERP_DURATION = 9;
    private static final int IDX_POS_ROT_INTERP = 10;
    private static final int IDX_TRANSLATION = 11;
    private static final int IDX_SCALE = 12;
    private static final int IDX_LEFT_ROTATION = 13;
    private static final int IDX_BILLBOARD = 15;
    private static final int IDX_BRIGHTNESS = 16;
    private static final int IDX_VIEW_RANGE = 17;
    private static final int IDX_DISPLAYED_ITEM = 23;
    private static final int IDX_DISPLAY_TYPE = 24;
    private static final int IDX_DISPLAYED_BLOCK = 23;
    private static final byte BILLBOARD_FIXED = 0;
    private static final byte BILLBOARD_CENTER = 3;
    private static final byte DISPLAY_NONE = 0;

    private static final AtomicInteger NEXT_ID = new AtomicInteger(Integer.MAX_VALUE - 2_000_000);
    private static final ItemStack FIRE_CHARGE_ITEM = ItemStack.builder().type(ItemTypes.FIRE_CHARGE).amount(1).build();
    private static final Quaternion4f IDENTITY = new Quaternion4f(0.0f, 0.0f, 0.0f, 1.0f);

    private static final class ActiveProjectile {
        final int entityId;
        final UUID uuid = UUID.randomUUID();
        final World world;
        final Location from;
        final Location to;
        final int flightTicks;
        final boolean kingShot;
        final Set<UUID> viewers = ConcurrentHashMap.newKeySet();
        final Runnable onImpact;
        int tick = 0;

        ActiveProjectile(int entityId, World world, Location from, Location to,
                         int flightTicks, boolean kingShot, Collection<Player> viewerList, Runnable onImpact) {
            this.entityId = entityId;
            this.world = world;
            this.from = from.clone();
            this.to = to.clone();
            this.flightTicks = flightTicks;
            this.kingShot = kingShot;
            this.onImpact = onImpact;
            for (Player p : viewerList) {
                if (p != null && p.isOnline()) viewers.add(p.getUniqueId());
            }
        }
    }

    private static final class TimedVirtualBlock {
        final int entityId;
        final World world;
        final Location pos;
        final Set<UUID> viewers = ConcurrentHashMap.newKeySet();
        final boolean shatterOnEnd;
        int remainingTicks;

        TimedVirtualBlock(int entityId, World world, Location pos, int durationTicks,
                          boolean shatterOnEnd, Collection<Player> viewerList) {
            this.entityId = entityId;
            this.world = world;
            this.pos = pos.clone();
            this.remainingTicks = Math.max(1, durationTicks);
            this.shatterOnEnd = shatterOnEnd;
            for (Player p : viewerList) {
                if (p != null && p.isOnline()) viewers.add(p.getUniqueId());
            }
        }
    }

    private final Map<Integer, ActiveProjectile> active = new ConcurrentHashMap<>();
    private final Map<Integer, TimedVirtualBlock> timedBlocks = new ConcurrentHashMap<>();

    public void launchFireball(Location from, Location to, boolean kingShot,
                               Collection<Player> viewers, Runnable onImpact) {
        World world = from.getWorld();
        if (world == null) {
            if (onImpact != null) onImpact.run();
            return;
        }
        double dist = Math.max(1.0, from.distance(to));
        int flightTicks = Math.max(4, Math.min(14, (int) Math.ceil(dist / 0.85)));
        float scale = kingShot ? 1.05f : 0.72f;
        int id = NEXT_ID.getAndDecrement();
        ActiveProjectile proj = new ActiveProjectile(id, world, from, to, flightTicks, kingShot, viewers, onImpact);
        active.put(id, proj);

        world.playSound(from, kingShot ? Sound.ENTITY_GHAST_SHOOT : Sound.ENTITY_BLAZE_SHOOT,
                kingShot ? 0.9f : 0.65f, kingShot ? 0.95f : 1.1f);

        WrapperPlayServerSpawnEntity spawn = new WrapperPlayServerSpawnEntity(
                proj.entityId,
                Optional.of(proj.uuid),
                EntityTypes.ITEM_DISPLAY,
                new Vector3d(from.getX(), from.getY(), from.getZ()),
                0.0f, 0.0f, 0.0f, 0,
                Optional.of(Vector3d.zero())
        );
        WrapperPlayServerEntityMetadata meta = new WrapperPlayServerEntityMetadata(
                proj.entityId, List.of(
                new EntityData<>(IDX_INTERP_DELAY, EntityDataTypes.INT, 0),
                new EntityData<>(IDX_INTERP_DURATION, EntityDataTypes.INT, 2),
                new EntityData<>(IDX_POS_ROT_INTERP, EntityDataTypes.INT, 2),
                new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, new Vector3f(0f, 0f, 0f)),
                new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, new Vector3f(scale, scale, scale)),
                new EntityData<>(IDX_LEFT_ROTATION, EntityDataTypes.QUATERNION, IDENTITY),
                new EntityData<>(IDX_BILLBOARD, EntityDataTypes.BYTE, BILLBOARD_CENTER),
                new EntityData<>(IDX_BRIGHTNESS, EntityDataTypes.INT, (15 << 4) | (15 << 20)),
                new EntityData<>(IDX_VIEW_RANGE, EntityDataTypes.FLOAT, 2.5f),
                new EntityData<>(IDX_DISPLAYED_ITEM, EntityDataTypes.ITEMSTACK, FIRE_CHARGE_ITEM),
                new EntityData<>(IDX_DISPLAY_TYPE, EntityDataTypes.BYTE, DISPLAY_NONE)
        ));
        sendToViewers(proj.viewers, spawn, meta);
    }

    /** 细雪冻结法术专用：发包生成一圈拉长的蓝冰/浮冰晶体柱，到期碎裂销毁。 */
    public void spawnIceCrystalCluster(Location center, double radius, double durationSeconds,
                                       Collection<Player> viewers) {
        World world = center.getWorld();
        if (world == null || viewers == null || viewers.isEmpty()) return;
        int ticks = Math.max(20, (int) Math.round(durationSeconds * 20.0));
        // 中心 1 根超高蓝冰巨柱
        spawnVirtualBlock(world, center, StateTypes.BLUE_ICE, 0.72f, 3.6f, 0.72f,
                -0.36f, -0.1f, -0.36f, 0.0f, ticks, true, viewers);
        // 外圈 8 根拉长冰晶（略向外倾斜）
        int spikes = 8;
        double r = Math.max(1.2, radius * 0.72);
        for (int i = 0; i < spikes; i++) {
            double ang = (2.0 * Math.PI * i) / spikes;
            Location pos = center.clone().add(Math.cos(ang) * r, 0.0, Math.sin(ang) * r);
            StateType st = (i % 2 == 0) ? StateTypes.PACKED_ICE : StateTypes.BLUE_ICE;
            float h = (i % 2 == 0) ? 2.8f : 2.1f;
            float w = (i % 2 == 0) ? 0.5f : 0.42f;
            spawnVirtualBlock(world, pos, st, w, h, w, -w * 0.5f, -0.15f, -w * 0.5f,
                    (float) (ang + Math.PI * 0.5), ticks, i % 2 == 0, viewers);
        }
        world.playSound(center, Sound.BLOCK_GLASS_PLACE, 1.0f, 1.45f);
        world.spawnParticle(Particle.SNOWFLAKE, center.clone().add(0, 1.0, 0), 28,
                radius * 0.6, 1.2, radius * 0.6, 0.05);
    }

    /** 药水法术（狂暴/滞留剧毒）专用：发包生成贴地半透明染色玻璃光环方块阵列。 */
    public void spawnPotionGroundRing(Location center, double radius, StateType glassType,
                                      double durationSeconds, Collection<Player> viewers) {
        World world = center.getWorld();
        if (world == null || viewers == null || viewers.isEmpty()) return;
        int ticks = Math.max(20, (int) Math.round(durationSeconds * 20.0));
        int count = 8;
        double r = Math.max(1.0, radius * 0.85);
        for (int i = 0; i < count; i++) {
            double ang = (2.0 * Math.PI * i) / count;
            Location pos = center.clone().add(Math.cos(ang) * r, 0.05, Math.sin(ang) * r);
            spawnVirtualBlock(world, pos, glassType, 0.65f, 0.22f, 0.65f,
                    -0.325f, 0.0f, -0.325f, (float) ang, ticks, false, viewers);
        }
        // 中心薄片
        float disc = (float) Math.max(1.2, radius * 0.85);
        spawnVirtualBlock(world, center.clone().add(0, 0.03, 0), glassType, disc, 0.08f, disc,
                -disc * 0.5f, 0.0f, -disc * 0.5f, 0.0f, ticks, false, viewers);
    }

    private void spawnVirtualBlock(World world, Location pos, StateType stateType,
                                   float sx, float sy, float sz,
                                   float tx, float ty, float tz, float yawRad,
                                   int durationTicks, boolean shatterOnEnd, Collection<Player> viewers) {
        int id = NEXT_ID.getAndDecrement();
        UUID uuid = UUID.randomUUID();
        TimedVirtualBlock vb = new TimedVirtualBlock(id, world, pos, durationTicks, shatterOnEnd, viewers);
        timedBlocks.put(id, vb);

        int globalStateId = stateType.createBlockState().getGlobalId();
        Quaternion4f rot = new Quaternion4f(0.0f, (float) Math.sin(yawRad * 0.5), 0.0f, (float) Math.cos(yawRad * 0.5));
        WrapperPlayServerSpawnEntity spawn = new WrapperPlayServerSpawnEntity(
                id,
                Optional.of(uuid),
                EntityTypes.BLOCK_DISPLAY,
                new Vector3d(pos.getX(), pos.getY(), pos.getZ()),
                0.0f, 0.0f, 0.0f, 0,
                Optional.of(Vector3d.zero())
        );
        WrapperPlayServerEntityMetadata meta = new WrapperPlayServerEntityMetadata(
                id, List.of(
                new EntityData<>(IDX_INTERP_DELAY, EntityDataTypes.INT, 0),
                new EntityData<>(IDX_INTERP_DURATION, EntityDataTypes.INT, 4),
                new EntityData<>(IDX_POS_ROT_INTERP, EntityDataTypes.INT, 2),
                new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, new Vector3f(tx, ty, tz)),
                new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, new Vector3f(sx, sy, sz)),
                new EntityData<>(IDX_LEFT_ROTATION, EntityDataTypes.QUATERNION, rot),
                new EntityData<>(IDX_BILLBOARD, EntityDataTypes.BYTE, BILLBOARD_FIXED),
                new EntityData<>(IDX_BRIGHTNESS, EntityDataTypes.INT, (14 << 4) | (15 << 20)),
                new EntityData<>(IDX_VIEW_RANGE, EntityDataTypes.FLOAT, 2.5f),
                new EntityData<>(IDX_DISPLAYED_BLOCK, EntityDataTypes.BLOCK_STATE, globalStateId)
        ));
        sendToViewers(vb.viewers, spawn, meta);
    }

    public void tick() {
        if (!active.isEmpty()) {
            List<ActiveProjectile> list = new ArrayList<>(active.values());
            for (ActiveProjectile proj : list) {
                proj.tick++;
                if (proj.tick >= proj.flightTicks) {
                    active.remove(proj.entityId);
                    destroyForViewers(proj.entityId, proj.viewers);
                    proj.world.spawnParticle(proj.kingShot ? Particle.EXPLOSION_EMITTER : Particle.EXPLOSION,
                            proj.to, 1, 0.15, 0.15, 0.15, 0);
                    proj.world.spawnParticle(Particle.FLAME, proj.to, proj.kingShot ? 14 : 8, 0.3, 0.3, 0.3, 0.05);
                    proj.world.spawnParticle(Particle.LAVA, proj.to, proj.kingShot ? 6 : 3, 0.25, 0.2, 0.25, 0.02);
                    proj.world.playSound(proj.to, proj.kingShot ? Sound.ENTITY_GENERIC_EXPLODE : Sound.ITEM_FIRECHARGE_USE,
                            proj.kingShot ? 0.65f : 0.45f, proj.kingShot ? 1.1f : 1.25f);
                    if (proj.onImpact != null) {
                        try {
                            proj.onImpact.run();
                        } catch (Throwable ignored) {
                        }
                    }
                    continue;
                }
                double t = (double) proj.tick / proj.flightTicks;
                double x = proj.from.getX() + (proj.to.getX() - proj.from.getX()) * t;
                double y = proj.from.getY() + (proj.to.getY() - proj.from.getY()) * t;
                double z = proj.from.getZ() + (proj.to.getZ() - proj.from.getZ()) * t;
                WrapperPlayServerEntityTeleport tp = new WrapperPlayServerEntityTeleport(
                        proj.entityId, new Vector3d(x, y, z), 0.0f, 0.0f, false);
                for (UUID uid : proj.viewers) {
                    Player p = Bukkit.getPlayer(uid);
                    if (p != null && p.isOnline()) send(p, tp);
                }
                proj.world.spawnParticle(Particle.FLAME, x, y, z, proj.kingShot ? 3 : 2, 0.08, 0.08, 0.08, 0.01);
                proj.world.spawnParticle(Particle.SMOKE, x, y, z, 1, 0.08, 0.08, 0.08, 0.005);
            }
        }

        if (!timedBlocks.isEmpty()) {
            List<TimedVirtualBlock> blocks = new ArrayList<>(timedBlocks.values());
            for (TimedVirtualBlock vb : blocks) {
                vb.remainingTicks--;
                if (vb.shatterOnEnd && vb.remainingTicks % 10 == 0 && vb.remainingTicks > 0) {
                    vb.world.spawnParticle(Particle.SNOWFLAKE, vb.pos.clone().add(0, 1.2, 0), 2, 0.25, 0.6, 0.25, 0.02);
                }
                if (vb.remainingTicks <= 0) {
                    timedBlocks.remove(vb.entityId);
                    destroyForViewers(vb.entityId, vb.viewers);
                    if (vb.shatterOnEnd) {
                        vb.world.spawnParticle(Particle.BLOCK, vb.pos.clone().add(0, 1.0, 0),
                                8, 0.25, 0.6, 0.25, 0.08, Material.PACKED_ICE.createBlockData());
                        vb.world.playSound(vb.pos, Sound.BLOCK_GLASS_BREAK, 0.55f, 1.35f);
                    }
                }
            }
        }
    }

    public void clearAll() {
        List<ActiveProjectile> list = new ArrayList<>(active.values());
        active.clear();
        for (ActiveProjectile proj : list) {
            destroyForViewers(proj.entityId, proj.viewers);
        }
        List<TimedVirtualBlock> blocks = new ArrayList<>(timedBlocks.values());
        timedBlocks.clear();
        for (TimedVirtualBlock vb : blocks) {
            destroyForViewers(vb.entityId, vb.viewers);
        }
    }

    private static void sendToViewers(Set<UUID> viewers, PacketWrapper<?> p1, PacketWrapper<?> p2) {
        for (UUID uid : viewers) {
            Player p = Bukkit.getPlayer(uid);
            if (p != null && p.isOnline()) {
                send(p, p1);
                send(p, p2);
            }
        }
    }

    private static void destroyForViewers(int entityId, Set<UUID> viewers) {
        WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(entityId);
        for (UUID uid : viewers) {
            Player p = Bukkit.getPlayer(uid);
            if (p != null && p.isOnline()) send(p, destroy);
        }
    }

    private static void send(Player viewer, PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
    }
}
