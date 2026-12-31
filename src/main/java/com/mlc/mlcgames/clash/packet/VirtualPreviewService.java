package com.mlc.mlcgames.clash.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemModel;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemType;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 纯发包虚拟 ItemDisplay 地面贴图预览服务（不进入世界 Tick，仅本队可见）。
 * 模型键位全部配置于 visuals.yml，通过 ITEM_MODEL 组件加载配套材质包扁平贴图。
 */
public final class VirtualPreviewService {
    public enum IndicatorKind {
        DEPLOY_VALID,
        DEPLOY_INVALID,
        SPELL_AOE,
        SPELL_LINE,
        BUILDING_FOOTPRINT,
        TEAMMATE_PREVIEW,
        RANGE_RING,
        BLIND_RING
    }

    /* MC 1.20.5+ / 26.3 ItemDisplay 元数据索引 */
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
    private static final byte BILLBOARD_FIXED = 0;
    private static final byte DISPLAY_FIXED = 5;

    private static final AtomicInteger NEXT_ID = new AtomicInteger(Integer.MAX_VALUE - 500_000);

    private static final class VirtualDisplay {
        final int entityId;
        final UUID uuid = UUID.randomUUID();
        final IndicatorKind kind;
        final Collection<UUID> viewers = ConcurrentHashMap.newKeySet();

        VirtualDisplay(int entityId, IndicatorKind kind) {
            this.entityId = entityId;
            this.kind = kind;
        }
    }

    private final Map<IndicatorKind, ItemStack> modelItems = new EnumMap<>(IndicatorKind.class);
    private final Map<String, VirtualDisplay> displays = new ConcurrentHashMap<>();
    private float translationY = 0.05f;
    private int interpolationDuration = 2;
    private int brightness = (15 << 4) | (15 << 20);
    private float rotationXDeg = 0.0f;
    private float baseModelSize = 1.0f;

    public void load(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "clash/visuals.yml");
        plugin.saveResource("clash/visuals.yml", true);
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        this.translationY = (float) yml.getDouble("rendering.translation-y", 0.05);
        this.interpolationDuration = yml.getInt("rendering.interpolation-duration", 2);
        int bl = Math.clamp(yml.getInt("rendering.block-light", 15), 0, 15);
        int sl = Math.clamp(yml.getInt("rendering.sky-light", 15), 0, 15);
        this.brightness = (bl << 4) | (sl << 20);
        this.rotationXDeg = (float) yml.getDouble("rendering.rotation-x-deg", 0.0);
        this.baseModelSize = Math.max(0.1f, (float) yml.getDouble("rendering.base-model-size", 1.0));

        String baseName = yml.getString("rendering.base-item", "paper").toLowerCase();
        ItemType baseType = ItemTypes.getByName(baseName);
        if (baseType == null) baseType = ItemTypes.PAPER;

        modelItems.clear();
        putModel(baseType, IndicatorKind.DEPLOY_VALID, yml.getString("models.deploy-valid", "mlcgames:clash/indicator/deploy_valid"));
        putModel(baseType, IndicatorKind.DEPLOY_INVALID, yml.getString("models.deploy-invalid", "mlcgames:clash/indicator/deploy_invalid"));
        putModel(baseType, IndicatorKind.SPELL_AOE, yml.getString("models.spell-aoe", "mlcgames:clash/indicator/spell_aoe"));
        putModel(baseType, IndicatorKind.SPELL_LINE, yml.getString("models.spell-line", "mlcgames:clash/indicator/spell_line"));
        putModel(baseType, IndicatorKind.BUILDING_FOOTPRINT, yml.getString("models.building-footprint", "mlcgames:clash/indicator/building_footprint"));
        putModel(baseType, IndicatorKind.TEAMMATE_PREVIEW, yml.getString("models.teammate-preview", "mlcgames:clash/indicator/teammate_preview"));
        putModel(baseType, IndicatorKind.RANGE_RING, yml.getString("models.range-ring", "mlcgames:clash/indicator/range_ring"));
        putModel(baseType, IndicatorKind.BLIND_RING, yml.getString("models.blind-ring", "mlcgames:clash/indicator/blind_ring"));
    }

    private void putModel(ItemType baseType, IndicatorKind kind, String keyStr) {
        ItemStack stack = ItemStack.builder().type(baseType).amount(1).build();
        ResourceLocation loc = keyStr.contains(":")
                ? new ResourceLocation(keyStr.substring(0, keyStr.indexOf(':')), keyStr.substring(keyStr.indexOf(':') + 1))
                : new ResourceLocation("mlcgames", keyStr);
        stack.setComponent(ComponentTypes.ITEM_MODEL, new ItemModel(loc));
        modelItems.put(kind, stack);
    }

    /** 创建或更新一个指定 key 的虚拟贴图预览；viewers 必须仅含允许可见的玩家（本队）。 */
    public void showOrUpdate(String key, IndicatorKind kind, Location center, float width, float length,
                             float yawDeg, Collection<Player> viewers) {
        if (viewers.isEmpty()) {
            remove(key);
            return;
        }
        VirtualDisplay existing = displays.get(key);
        float sx = Math.max(0.1f, width / baseModelSize);
        float sz = Math.max(0.1f, length / baseModelSize);
        Vector3f scale = new Vector3f(sx, 1.0f, sz);
        Quaternion4f rot = xRotationQuaternion(rotationXDeg);

        if (existing == null || existing.kind != kind) {
            if (existing != null) remove(key);
            VirtualDisplay created = new VirtualDisplay(NEXT_ID.getAndDecrement(), kind);
            displays.put(key, created);
            WrapperPlayServerSpawnEntity spawn = new WrapperPlayServerSpawnEntity(
                    created.entityId,
                    Optional.of(created.uuid),
                    EntityTypes.ITEM_DISPLAY,
                    new Vector3d(center.getX(), center.getY(), center.getZ()),
                    0.0f, yawDeg, yawDeg, 0,
                    Optional.of(Vector3d.zero())
            );
            WrapperPlayServerEntityMetadata meta = new WrapperPlayServerEntityMetadata(
                    created.entityId, fullMetadata(kind, scale, rot));
            for (Player v : viewers) {
                if (!v.isOnline()) continue;
                created.viewers.add(v.getUniqueId());
                send(v, spawn);
                send(v, meta);
            }
            return;
        }

        WrapperPlayServerEntityTeleport tp = new WrapperPlayServerEntityTeleport(
                existing.entityId,
                new Vector3d(center.getX(), center.getY(), center.getZ()),
                yawDeg, 0.0f, false
        );
        WrapperPlayServerEntityMetadata meta = new WrapperPlayServerEntityMetadata(
                existing.entityId, List.of(
                new EntityData<>(IDX_INTERP_DELAY, EntityDataTypes.INT, 0),
                new EntityData<>(IDX_INTERP_DURATION, EntityDataTypes.INT, interpolationDuration),
                new EntityData<>(IDX_POS_ROT_INTERP, EntityDataTypes.INT, interpolationDuration),
                new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, scale)
        ));
        for (Player v : viewers) {
            if (!v.isOnline()) continue;
            if (!existing.viewers.contains(v.getUniqueId())) {
                existing.viewers.add(v.getUniqueId());
                send(v, new WrapperPlayServerSpawnEntity(
                        existing.entityId, Optional.of(existing.uuid), EntityTypes.ITEM_DISPLAY,
                        new Vector3d(center.getX(), center.getY(), center.getZ()),
                        0.0f, yawDeg, yawDeg, 0, Optional.of(Vector3d.zero())
                ));
                send(v, new WrapperPlayServerEntityMetadata(existing.entityId, fullMetadata(kind, scale, rot)));
            } else {
                send(v, tp);
                send(v, meta);
            }
        }
    }

    /** 显示 1 秒等时长的临时部署前摇贴图（仅本队可见）。 */
    public void showTimed(JavaPlugin plugin, String key, IndicatorKind kind, Location center,
                          float width, float length, float yawDeg, Collection<Player> viewers, long durationTicks) {
        showOrUpdate(key, kind, center, width, length, yawDeg, viewers);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> remove(key), Math.max(1L, durationTicks));
    }

    public void remove(String key) {
        VirtualDisplay disp = displays.remove(key);
        if (disp == null) return;
        WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(disp.entityId);
        for (UUID uid : disp.viewers) {
            Player p = org.bukkit.Bukkit.getPlayer(uid);
            if (p != null && p.isOnline()) send(p, destroy);
        }
    }

    public void removeByPrefix(String prefix) {
        List<String> keys = new ArrayList<>();
        for (String k : displays.keySet()) {
            if (k.startsWith(prefix)) keys.add(k);
        }
        for (String k : keys) remove(k);
    }

    public void clearAll() {
        List<String> keys = new ArrayList<>(displays.keySet());
        for (String k : keys) remove(k);
    }

    private List<EntityData<?>> fullMetadata(IndicatorKind kind, Vector3f scale, Quaternion4f rot) {
        ItemStack stack = modelItems.getOrDefault(kind, ItemStack.builder().type(ItemTypes.PAPER).build());
        return List.of(
                new EntityData<>(IDX_INTERP_DELAY, EntityDataTypes.INT, 0),
                new EntityData<>(IDX_INTERP_DURATION, EntityDataTypes.INT, interpolationDuration),
                new EntityData<>(IDX_POS_ROT_INTERP, EntityDataTypes.INT, interpolationDuration),
                new EntityData<>(IDX_TRANSLATION, EntityDataTypes.VECTOR3F, new Vector3f(0.0f, translationY, 0.0f)),
                new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, scale),
                new EntityData<>(IDX_LEFT_ROTATION, EntityDataTypes.QUATERNION, rot),
                new EntityData<>(IDX_BILLBOARD, EntityDataTypes.BYTE, BILLBOARD_FIXED),
                new EntityData<>(IDX_BRIGHTNESS, EntityDataTypes.INT, brightness),
                new EntityData<>(IDX_VIEW_RANGE, EntityDataTypes.FLOAT, 2.0f),
                new EntityData<>(IDX_DISPLAYED_ITEM, EntityDataTypes.ITEMSTACK, stack),
                new EntityData<>(IDX_DISPLAY_TYPE, EntityDataTypes.BYTE, DISPLAY_FIXED)
        );
    }

    private static Quaternion4f xRotationQuaternion(float deg) {
        double rad = Math.toRadians(deg) * 0.5;
        return new Quaternion4f((float) Math.sin(rad), 0.0f, 0.0f, (float) Math.cos(rad));
    }

    private static void send(Player viewer, PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
    }
}
