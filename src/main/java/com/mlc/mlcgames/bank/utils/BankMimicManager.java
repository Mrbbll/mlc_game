package com.mlc.mlcgames.bank.utils;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityAnimation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityPositionSync;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.mlc.mlcgames.bank.listener.Bankgamelistener;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

/**
 * 小偷「模仿画布」管理器：
 * - Shift+右键绑定目标方块（每局仅限锁定一次）
 * - 普通右键对齐网格并伪装成该方块（1 秒冷却，一移动即退出）
 * - 协议层发送真实方块包 (sendBlockChange) 并销毁玩家实体 (DestroyEntities + 拦截实体包)，
 *   在保留 Tab 列表的同时彻底杜绝 F3+B 碰撞箱作弊。
 */
public final class BankMimicManager extends PacketListenerAbstract {

    private static final BankMimicManager INSTANCE = new BankMimicManager();
    private static volatile boolean registered = false;
    private static final long RIGHT_CLICK_COOLDOWN_MS = 1000L;
    private static final long TELEPORT_GRACE_MS = 180L;

    public static NamespacedKey getCanvasKey() {
        return new NamespacedKey(instance, "bank_mimic_canvas");
    }

    private record BlockKey(String world, int x, int y, int z) {}

    private static final class DisguiseSession {
        final UUID playerUuid;
        final int entityId;
        final Location blockLocation;
        final BlockData blockData;
        final double originX;
        final double originY;
        final double originZ;
        final long startMs;

        DisguiseSession(UUID playerUuid, int entityId, Location blockLocation, BlockData blockData,
                        double originX, double originY, double originZ, long startMs) {
            this.playerUuid = playerUuid;
            this.entityId = entityId;
            this.blockLocation = blockLocation;
            this.blockData = blockData;
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
            this.startMs = startMs;
        }
    }

    // 每局每个小偷锁定的方块（只能锁定一次）
    private final Map<UUID, BlockData> lockedBlockData = new ConcurrentHashMap<>();
    // 右键 1 秒冷却
    private final Map<UUID, Long> cooldownUntilMs = new ConcurrentHashMap<>();
    // 当前正在伪装的玩家会话
    private final Map<UUID, DisguiseSession> activeDisguises = new ConcurrentHashMap<>();
    // 供 Netty 线程零锁读取：entityId -> playerUuid
    private final Map<Integer, UUID> hiddenEntityToUuid = new ConcurrentHashMap<>();
    // 供 Netty 线程快速定位被敲击的假方块：BlockKey -> playerUuid
    private final Map<BlockKey, UUID> fakeBlockToUuid = new ConcurrentHashMap<>();

    private BukkitTask syncTask;

    private BankMimicManager() {
        super(PacketListenerPriority.NORMAL);
    }

    public static BankMimicManager getInstance() {
        return INSTANCE;
    }

    public static void register() {
        if (!registered) {
            PacketEvents.getAPI().getEventManager().registerListener(INSTANCE);
            registered = true;
        }
    }

    public boolean isMimicCanvas(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(getCanvasKey(), PersistentDataType.BYTE);
    }

    public boolean isDisguised(Player player) {
        return player != null && activeDisguises.containsKey(player.getUniqueId());
    }

    public boolean hasActiveDisguises() {
        return !activeDisguises.isEmpty();
    }

    /**
     * 冒险模式左键识破检测：冒险模式下客户端左键假方块不会发挖掘包，
     * 通过玩家准星射线与假方块包围盒求交（并校验无真实方块遮挡）实现精准识破。
     */
    public boolean handleLeftClickExpose(Player clicker) {
        if (clicker == null || !clicker.isOnline() || activeDisguises.isEmpty()) {
            return false;
        }
        Location eye = clicker.getEyeLocation();
        World world = eye.getWorld();
        if (world == null) {
            return false;
        }
        Vector origin = eye.toVector();
        Vector direction = eye.getDirection().normalize();
        double maxReach = 4.5;

        // 计算视线碰到的第一个真实非空气方块的遮挡距离
        RayTraceResult realHit = world.rayTraceBlocks(eye, direction, maxReach, org.bukkit.FluidCollisionMode.NEVER, true);
        double maxAllowedDist = maxReach;
        if (realHit != null && realHit.getHitPosition() != null) {
            maxAllowedDist = realHit.getHitPosition().distance(origin) + 0.05;
        }

        DisguiseSession bestSession = null;
        double bestDist = Double.MAX_VALUE;
        for (DisguiseSession session : activeDisguises.values()) {
            if (session.playerUuid.equals(clicker.getUniqueId())) {
                continue;
            }
            if (!world.equals(session.blockLocation.getWorld())) {
                continue;
            }
            double bx = session.blockLocation.getBlockX();
            double by = session.blockLocation.getBlockY();
            double bz = session.blockLocation.getBlockZ();
            // 显式构建 1x1x1 完整方块包围盒，避免空气方块 BoundingBox.of(block) 异常
            BoundingBox box = new BoundingBox(bx, by, bz, bx + 1.0, by + 1.0, bz + 1.0);
            RayTraceResult hit = box.rayTrace(origin, direction, maxAllowedDist);
            if (hit != null) {
                double dist = hit.getHitPosition().distance(origin);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestSession = session;
                }
            }
        }

        if (bestSession == null) {
            return false;
        }
        Player disguised = Bukkit.getPlayer(bestSession.playerUuid);
        if (disguised != null && isDisguised(disguised)) {
            exposeDisguised(clicker, disguised);
            return true;
        }
        return false;
    }

    private void exposeDisguised(Player clicker, Player disguised) {
        undisguise(disguised, "你的伪装被 " + clicker.getName() + " 识破了！");
        clicker.sendActionBar(miniMessage.deserialize("<red><b>❗ 你识破了 " + disguised.getName() + " 的方块伪装！"));
        clicker.playSound(clicker, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 0.8f);
    }

    /**
     * Shift+右键：锁定模仿方块（每局仅限确定一次）。
     */
    public void handleSelectBlock(Player player, Block clickedBlock, ItemStack canvasItem) {
        UUID uuid = player.getUniqueId();
        BlockData existing = lockedBlockData.get(uuid);
        if (existing != null) {
            player.sendMessage(miniMessage.deserialize(
                    "<red>[模仿画布] 你已锁定模仿方块：<yellow>" + formatMaterialName(existing.getMaterial()) + " <red>，本局无法重新选择！"));
            player.playSound(player, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        if (clickedBlock == null || !isMimicableBlock(clickedBlock)) {
            player.sendMessage(miniMessage.deserialize("<red>[模仿画布] 无法模仿该方块，请选择一个普通的实体方块！"));
            player.playSound(player, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        BlockData clonedData = clickedBlock.getBlockData().clone();
        lockedBlockData.put(uuid, clonedData);
        updateCanvasItemMeta(canvasItem, clonedData.getMaterial());

        player.sendMessage(miniMessage.deserialize(
                "<green>[模仿画布] 已锁定模仿目标：<yellow><b>" + formatMaterialName(clonedData.getMaterial())
                        + "</b> <gray>（手持右键即可伪装，一移动即解除）"));
        player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
    }

    /**
     * 普通右键：切换伪装（1 秒冷却，自动对齐方块中心）。
     */
    public void handleToggleDisguise(Player player) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        long until = cooldownUntilMs.getOrDefault(uuid, 0L);
        if (now < until) {
            double left = (until - now) / 1000.0;
            player.sendActionBar(miniMessage.deserialize(
                    "<red>模仿画布冷却中：" + String.format(Locale.ROOT, "%.1f", left) + "s"));
            return;
        }

        if (isDisguised(player)) {
            cooldownUntilMs.put(uuid, now + RIGHT_CLICK_COOLDOWN_MS);
            undisguise(player, "主动退出伪装");
            return;
        }

        BlockData blockData = lockedBlockData.get(uuid);
        if (blockData == null) {
            player.sendMessage(miniMessage.deserialize("<yellow>[模仿画布] 请先按住 <white>Shift + 右键 <yellow>一个方块来确定模仿目标！"));
            player.playSound(player, Sound.ENTITY_VILLAGER_NO, 1f, 1.1f);
            return;
        }

        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return;
        }

        // 进入伪装前先放下正在搬运的倒地玩家（放在冷却/绑定检查之后，避免误放）
        if (bankgame.isCarrying(player)) {
            Bankgamelistener.releaseCarriedPlayer(player, true, "进入伪装，已放下 ");
        }

        int bx = loc.getBlockX();
        int by = loc.getBlockY();
        int bz = loc.getBlockZ();
        Location alignedBlockLoc = new Location(world, bx, by, bz);

        // 自动对齐到当前方块的网格中心（保持玩家视角朝向）
        double originX = bx + 0.5;
        double originY = by;
        double originZ = bz + 0.5;
        Location alignedPlayerLoc = new Location(world, originX, originY, originZ, loc.getYaw(), loc.getPitch());
        player.teleport(alignedPlayerLoc);

        cooldownUntilMs.put(uuid, now + RIGHT_CLICK_COOLDOWN_MS);

        DisguiseSession session = new DisguiseSession(
                uuid,
                player.getEntityId(),
                alignedBlockLoc,
                blockData,
                originX,
                originY,
                originZ,
                System.currentTimeMillis()
        );
        activeDisguises.put(uuid, session);
        hiddenEntityToUuid.put(player.getEntityId(), uuid);
        fakeBlockToUuid.put(new BlockKey(world.getName(), bx, by, bz), uuid);

        // 向同世界其他所有玩家：销毁玩家实体 + 发送真实方块包
        WrapperPlayServerDestroyEntities destroyPacket = new WrapperPlayServerDestroyEntities(player.getEntityId());
        for (Player viewer : world.getPlayers()) {
            if (viewer.equals(player)) {
                continue;
            }
            PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, destroyPacket);
            viewer.sendBlockChange(alignedBlockLoc, blockData);
        }

        ensureSyncTaskRunning();

        player.sendActionBar(miniMessage.deserialize(
                "<green><b>🎭 已伪装为 " + formatMaterialName(blockData.getMaterial()) + " <gray>(移动或右键退出)"));
        player.playSound(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.3f);
    }

    /**
     * 移动检测：原地转头不解除，一旦产生位置移动立即退出伪装。
     */
    public void handleMove(Player player, Location to) {
        if (to == null) {
            return;
        }
        DisguiseSession session = activeDisguises.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        // 给对齐 teleport 极短宽限期，防止瞬移本身触发退出
        if (System.currentTimeMillis() - session.startMs < TELEPORT_GRACE_MS) {
            return;
        }
        double dx = to.getX() - session.originX;
        double dy = to.getY() - session.originY;
        double dz = to.getZ() - session.originZ;
        if (dx * dx + dy * dy + dz * dz > 0.02) {
            undisguise(player, "移动已退出伪装");
        }
    }

    /**
     * 解除单个玩家的伪装，恢复方块并重新同步玩家实体。
     */
    public void undisguise(Player player, String reason) {
        if (player == null) {
            return;
        }
        DisguiseSession session = activeDisguises.remove(player.getUniqueId());
        if (session == null) {
            return;
        }
        hiddenEntityToUuid.remove(session.entityId);
        World world = session.blockLocation.getWorld();
        if (world != null) {
            fakeBlockToUuid.remove(new BlockKey(
                    world.getName(),
                    session.blockLocation.getBlockX(),
                    session.blockLocation.getBlockY(),
                    session.blockLocation.getBlockZ()
            ));
            BlockData realData = session.blockLocation.getBlock().getBlockData();
            for (Player viewer : world.getPlayers()) {
                if (viewer.equals(player)) {
                    continue;
                }
                viewer.sendBlockChange(session.blockLocation, realData);
                if (player.isOnline()) {
                    viewer.hidePlayer(instance, player);
                    viewer.showPlayer(instance, player);
                }
            }
        }

        if (player.isOnline() && reason != null && !reason.isEmpty()) {
            player.sendActionBar(miniMessage.deserialize("<yellow>" + reason));
            player.playSound(player, Sound.BLOCK_WOOD_BREAK, 0.8f, 1.2f);
        }
        stopSyncTaskIfIdle();
    }

    public void handleQuit(Player player) {
        if (player == null) {
            return;
        }
        undisguise(player, null);
        lockedBlockData.remove(player.getUniqueId());
        cooldownUntilMs.remove(player.getUniqueId());
    }

    public void resetAll() {
        for (UUID uuid : new ArrayList<>(activeDisguises.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                undisguise(player, null);
            } else {
                DisguiseSession session = activeDisguises.remove(uuid);
                if (session != null) {
                    hiddenEntityToUuid.remove(session.entityId);
                    World world = session.blockLocation.getWorld();
                    if (world != null) {
                        fakeBlockToUuid.remove(new BlockKey(
                                world.getName(),
                                session.blockLocation.getBlockX(),
                                session.blockLocation.getBlockY(),
                                session.blockLocation.getBlockZ()
                        ));
                        BlockData realData = session.blockLocation.getBlock().getBlockData();
                        for (Player viewer : world.getPlayers()) {
                            viewer.sendBlockChange(session.blockLocation, realData);
                        }
                    }
                }
            }
        }
        activeDisguises.clear();
        hiddenEntityToUuid.clear();
        fakeBlockToUuid.clear();
        lockedBlockData.clear();
        cooldownUntilMs.clear();
        stopSyncTaskIfIdle();
    }

    private void ensureSyncTaskRunning() {
        if (syncTask != null && !syncTask.isCancelled()) {
            return;
        }
        syncTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!bankgame.isStart || activeDisguises.isEmpty()) {
                    if (!bankgame.isStart && !activeDisguises.isEmpty()) {
                        resetAll();
                    }
                    this.cancel();
                    syncTask = null;
                    return;
                }
                for (DisguiseSession session : new ArrayList<>(activeDisguises.values())) {
                    Player disguised = Bukkit.getPlayer(session.playerUuid);
                    if (disguised == null || !disguised.isOnline() || bankgame.isDowned(disguised)) {
                        undisguise(disguised, null);
                        continue;
                    }
                    World world = session.blockLocation.getWorld();
                    if (world == null) {
                        continue;
                    }
                    // 定期补发假方块包，防止新靠近/新加载区块的玩家看不到假方块
                    for (Player viewer : world.getPlayers()) {
                        if (!viewer.equals(disguised)) {
                            viewer.sendBlockChange(session.blockLocation, session.blockData);
                        }
                    }
                    disguised.sendActionBar(miniMessage.deserialize(
                            "<green><b>🎭 伪装中：" + formatMaterialName(session.blockData.getMaterial()) + " <gray>(移动或右键退出)"));
                }
            }
        }.runTaskTimer(instance, 20, 20);
    }

    private void stopSyncTaskIfIdle() {
        if (activeDisguises.isEmpty() && syncTask != null) {
            syncTask.cancel();
            syncTask = null;
        }
    }

    private boolean isMimicableBlock(Block block) {
        Material type = block.getType();
        if (!type.isBlock() || block.isEmpty() || block.isLiquid()) {
            return false;
        }
        return type != Material.BARRIER
                && type != Material.LIGHT
                && type != Material.STRUCTURE_VOID
                && type != Material.AIR
                && type != Material.CAVE_AIR
                && type != Material.VOID_AIR;
    }

    private void updateCanvasItemMeta(ItemStack item, Material material) {
        if (item == null || !item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        String name = formatMaterialName(material);
        meta.displayName(miniMessage.deserialize("<!i><#ffd24c><b>模仿画布 <gray>[" + name + "]"));
        meta.lore(List.of(
                miniMessage.deserialize("<!i><green>已锁定方块：<yellow>" + name),
                miniMessage.deserialize("<!i><gray>手持右键：对齐格子并伪装成该方块（冷却 1 秒）"),
                miniMessage.deserialize("<!i><gray>移动 / 再次右键 / 被识破：退出伪装")
        ));
        item.setItemMeta(meta);
    }

    private String formatMaterialName(Material material) {
        return material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (hiddenEntityToUuid.isEmpty()) {
            return;
        }
        var type = event.getPacketType();
        // 保留 Tab 列表与玩家信息包，防止通过 Tab 看穿伪装
        if (type == PacketType.Play.Server.PLAYER_INFO_UPDATE
                || type == PacketType.Play.Server.PLAYER_INFO_REMOVE) {
            return;
        }

        int entityId = extractEntityId(type, event);
        if (entityId < 0) {
            return;
        }
        UUID disguisedUuid = hiddenEntityToUuid.get(entityId);
        if (disguisedUuid == null) {
            return;
        }
        // 不拦截玩家自己的发包
        if (event.getUser() != null && disguisedUuid.equals(event.getUser().getUUID())) {
            return;
        }
        event.setCancelled(true);
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (fakeBlockToUuid.isEmpty()) {
            return;
        }
        if (event.getPacketType() != PacketType.Play.Client.PLAYER_DIGGING) {
            return;
        }
        WrapperPlayClientPlayerDigging wrapper = new WrapperPlayClientPlayerDigging(event);
        if (wrapper.getAction() != DiggingAction.START_DIGGING) {
            return;
        }
        UUID clickerUuid = event.getUser() != null ? event.getUser().getUUID() : null;
        if (clickerUuid == null) {
            return;
        }
        Vector3i pos = wrapper.getBlockPosition();
        // 切回主线程核对世界并识破伪装
        Bukkit.getScheduler().runTask(instance, () -> {
            Player clicker = Bukkit.getPlayer(clickerUuid);
            if (clicker == null || !clicker.isOnline()) {
                return;
            }
            BlockKey key = new BlockKey(clicker.getWorld().getName(), pos.getX(), pos.getY(), pos.getZ());
            UUID disguisedUuid = fakeBlockToUuid.get(key);
            if (disguisedUuid == null || disguisedUuid.equals(clickerUuid)) {
                return;
            }
            Player disguised = Bukkit.getPlayer(disguisedUuid);
            if (disguised != null && isDisguised(disguised)) {
                exposeDisguised(clicker, disguised);
            }
        });
    }

    private static int extractEntityId(Object type, PacketSendEvent event) {
        if (type == PacketType.Play.Server.SPAWN_ENTITY) {
            return new WrapperPlayServerSpawnEntity(event).getEntityId();
        } else if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE) {
            return new WrapperPlayServerEntityRelativeMove(event).getEntityId();
        } else if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION) {
            return new WrapperPlayServerEntityRelativeMoveAndRotation(event).getEntityId();
        } else if (type == PacketType.Play.Server.ENTITY_ROTATION) {
            return new WrapperPlayServerEntityRotation(event).getEntityId();
        } else if (type == PacketType.Play.Server.ENTITY_TELEPORT) {
            return new WrapperPlayServerEntityTeleport(event).getEntityId();
        } else if (type == PacketType.Play.Server.ENTITY_POSITION_SYNC) {
            return new WrapperPlayServerEntityPositionSync(event).getId();
        } else if (type == PacketType.Play.Server.ENTITY_HEAD_LOOK) {
            return new WrapperPlayServerEntityHeadLook(event).getEntityId();
        } else if (type == PacketType.Play.Server.ENTITY_METADATA) {
            return new WrapperPlayServerEntityMetadata(event).getEntityId();
        } else if (type == PacketType.Play.Server.ENTITY_EQUIPMENT) {
            return new WrapperPlayServerEntityEquipment(event).getEntityId();
        } else if (type == PacketType.Play.Server.ENTITY_ANIMATION) {
            return new WrapperPlayServerEntityAnimation(event).getEntityId();
        }
        return -1;
    }
}
