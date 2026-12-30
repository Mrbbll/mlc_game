package com.mlc.mlcgames.clash.map;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.mlc.mlcgames.clash.map.MapGeometry.Axis;
import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapTemplate.BridgeSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.DeployZoneSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.state.TeamSide;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 向管理员定向发送彩色粒子边框 + 纯发包虚拟 TextDisplay 区域标签。
 * 绿=红队部署区，青=蓝队部署区，红=禁放区，金=桥梁路点，紫=塔碰撞箱。
 * 标签仅管理员本人可见、不进入世界 Tick、关闭即销毁。
 */
public final class MapParticlePreviewer {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Particle.DustOptions RED_ZONE = new Particle.DustOptions(Color.fromRGB(0x2ECC71), 1.1f);
    private static final Particle.DustOptions BLUE_ZONE = new Particle.DustOptions(Color.fromRGB(0x00BCD4), 1.1f);
    private static final Particle.DustOptions BLOCKED = new Particle.DustOptions(Color.fromRGB(0xE53935), 1.1f);
    private static final Particle.DustOptions BRIDGE = new Particle.DustOptions(Color.fromRGB(0xFFD54F), 1.3f);
    private static final Particle.DustOptions TOWER = new Particle.DustOptions(Color.fromRGB(0xAB47BC), 1.1f);

    /* Paper 26.3 / MC 1.20.5+ TextDisplay 元数据索引（与 DamageHologram 一致） */
    private static final AtomicInteger NEXT_ID = new AtomicInteger(Integer.MAX_VALUE - 1_000_000);
    private static final byte BILLBOARD_CENTER = 3;
    private static final byte TEXT_FLAGS = 0x03; // shadow + see-through
    private static final int IDX_INTERP_DELAY = 8;
    private static final int IDX_INTERP_DURATION = 9;
    private static final int IDX_POS_ROT_INTERP = 10;
    private static final int IDX_SCALE = 12;
    private static final int IDX_BILLBOARD = 15;
    private static final int IDX_TEXT = 23;
    private static final int IDX_BG_COLOR = 25;
    private static final int IDX_TEXT_FLAGS = 27;

    private record PreviewSession(BukkitTask task, List<Integer> labelEntityIds) {}

    private final JavaPlugin plugin;
    private final ArenaWorldManager worldManager;
    private final Map<UUID, PreviewSession> active = new ConcurrentHashMap<>();

    public MapParticlePreviewer(JavaPlugin plugin, ArenaWorldManager worldManager) {
        this.plugin = plugin;
        this.worldManager = worldManager;
    }

    public void toggle(Player player, MapTemplate map) {
        if (active.containsKey(player.getUniqueId())) {
            stop(player.getUniqueId());
            player.sendMessage(MM.deserialize("<gray>已关闭地图粒子预览与区域标签。</gray>"));
            return;
        }
        World world = worldManager.resolveWorld(map.worldName());
        if (world == null) {
            player.sendMessage(MM.deserialize("<red>地图所属世界未加载: " + map.worldName() + "</red>"));
            return;
        }
        RelPos origin = map.origin();
        List<Integer> labelIds = spawnLabels(player, map, origin);

        BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || !player.getWorld().equals(world)) {
                stop(player.getUniqueId());
                return;
            }
            for (DeployZoneSpec zone : map.team(TeamSide.RED).deployZones()) {
                for (Box2D b : zone.boxes()) drawBox2D(player, b, origin, origin.y() + b.topY() + 0.05, RED_ZONE);
            }
            for (DeployZoneSpec zone : map.team(TeamSide.BLUE).deployZones()) {
                for (Box2D b : zone.boxes()) drawBox2D(player, b, origin, origin.y() + b.topY() + 0.05, BLUE_ZONE);
            }
            for (Box2D b : map.blockedZones()) {
                drawBox2D(player, b, origin, origin.y() + b.topY() + 0.08, BLOCKED);
            }
            for (BridgeSpec br : map.bridges()) {
                drawLine(player, br.redEntry(), br.center(), origin, origin.y() + br.center().y() + 0.08, BRIDGE);
                drawLine(player, br.center(), br.blueEntry(), origin, origin.y() + br.center().y() + 0.08, BRIDGE);
            }
            for (TowerSpec t : map.allTowers()) {
                drawBox3D(player, t.hitbox(), origin, TOWER);
            }
        }, 0L, 12L);
        active.put(player.getUniqueId(), new PreviewSession(task, labelIds));
        player.sendMessage(MM.deserialize("<green>已开启地图 <yellow>" + map.id()
                + "</yellow> 粒子与文本标签预览（共 " + labelIds.size() + " 个标签）</green> "
                + "<gray>（绿=红队部署 青=蓝队部署 红=禁放 金=桥 紫=塔；再次执行关闭）</gray>"));
    }

    public void stop(UUID playerId) {
        PreviewSession session = active.remove(playerId);
        if (session == null) return;
        session.task().cancel();
        destroyLabels(playerId, session.labelEntityIds());
    }

    public void stopAll() {
        for (UUID uid : new ArrayList<>(active.keySet())) {
            stop(uid);
        }
    }

    private List<Integer> spawnLabels(Player player, MapTemplate map, RelPos origin) {
        List<Integer> ids = new ArrayList<>();
        double baseY = origin.y();

        // 红/蓝部署区与口袋区
        for (TeamSide side : TeamSide.values()) {
            String color = side == TeamSide.RED ? "<green>" : "<aqua>";
            String colorEnd = side == TeamSide.RED ? "</green>" : "</aqua>";
            for (DeployZoneSpec zone : map.team(side).deployZones()) {
                String suffix = (zone.unlockedByTower() != null && !zone.unlockedByTower().isBlank())
                        ? "\n<yellow>解锁依赖: " + zone.unlockedByTower() + "</yellow>"
                        : "\n<gray>默认解锁</gray>";
                for (int i = 0; i < zone.boxes().size(); i++) {
                    Box2D b = zone.boxes().get(i);
                    double cx = origin.x() + (b.minX() + b.maxX()) * 0.5;
                    double cz = origin.z() + (b.minZ() + b.maxZ()) * 0.5;
                    String boxIdx = zone.boxes().size() > 1 ? " #" + i : "";
                    Component text = MM.deserialize(color + side.displayName() + "部署区: " + zone.id() + boxIdx + colorEnd + suffix);
                    ids.add(sendLabel(player, cx, baseY + b.topY() + 1.8, cz, text, 1.15f));
                }
            }
            var sp = map.team(side).commanderSpawn();
            if (sp != null) {
                Component text = MM.deserialize(side.miniMessageTag() + side.displayName() + "指挥官出生点");
                ids.add(sendLabel(player, origin.x() + sp.x(), origin.y() + sp.y() + 1.2, origin.z() + sp.z(), text, 1.1f));
            }
        }

        // 全局禁放区
        for (int i = 0; i < map.blockedZones().size(); i++) {
            Box2D b = map.blockedZones().get(i);
            double cx = origin.x() + (b.minX() + b.maxX()) * 0.5;
            double cz = origin.z() + (b.minZ() + b.maxZ()) * 0.5;
            Component text = MM.deserialize("<red>禁放区 #" + i + "</red>");
            ids.add(sendLabel(player, cx, baseY + b.topY() + 1.4, cz, text, 1.05f));
        }

        // 桥梁
        for (BridgeSpec br : map.bridges()) {
            Component text = MM.deserialize("<gold>桥梁: " + br.id() + "</gold>");
            ids.add(sendLabel(player, origin.x() + br.center().x(), baseY + br.center().y() + 1.8, origin.z() + br.center().z(), text, 1.15f));
        }

        // 主防御塔
        for (TowerSpec t : map.allTowers()) {
            RelPos c = t.hitbox().center();
            Component text = MM.deserialize("<light_purple>" + t.id() + "\n<gray>(" + t.role().displayName() + ")</gray></light_purple>");
            ids.add(sendLabel(player, origin.x() + c.x(), origin.y() + t.hitbox().maxY() + 1.8, origin.z() + c.z(), text, 1.2f));
        }

        // 河流区域中线标签
        if (map.river().halfWidth() > 0) {
            double rx = map.river().axis() == Axis.X ? origin.x() + map.river().center() : origin.x();
            double rz = map.river().axis() == Axis.Z ? origin.z() + map.river().center() : origin.z();
            Component text = MM.deserialize(String.format(Locale.ROOT,
                    "<blue>河流区域</blue>\n<gray>轴=%s 半宽=%.1f</gray>",
                    map.river().axis(), map.river().halfWidth()));
            ids.add(sendLabel(player, rx, baseY + 4.0, rz, text, 1.25f));
        }

        return ids;
    }

    private int sendLabel(Player player, double x, double y, double z, Component text, float scale) {
        int entityId = NEXT_ID.getAndDecrement();
        var pm = PacketEvents.getAPI().getPlayerManager();
        pm.sendPacket(player, new WrapperPlayServerSpawnEntity(
                entityId,
                Optional.of(UUID.randomUUID()),
                EntityTypes.TEXT_DISPLAY,
                new Vector3d(x, y, z),
                0.0f, 0.0f, 0.0f, 0,
                Optional.of(Vector3d.zero())
        ));
        List<EntityData<?>> metadata = List.of(
                new EntityData<>(IDX_INTERP_DELAY, EntityDataTypes.INT, 0),
                new EntityData<>(IDX_INTERP_DURATION, EntityDataTypes.INT, 0),
                new EntityData<>(IDX_POS_ROT_INTERP, EntityDataTypes.INT, 0),
                new EntityData<>(IDX_SCALE, EntityDataTypes.VECTOR3F, new Vector3f(scale, scale, scale)),
                new EntityData<>(IDX_BILLBOARD, EntityDataTypes.BYTE, BILLBOARD_CENTER),
                new EntityData<>(IDX_TEXT, EntityDataTypes.ADV_COMPONENT, text),
                new EntityData<>(IDX_BG_COLOR, EntityDataTypes.INT, 0x80000000),
                new EntityData<>(IDX_TEXT_FLAGS, EntityDataTypes.BYTE, TEXT_FLAGS)
        );
        pm.sendPacket(player, new WrapperPlayServerEntityMetadata(entityId, metadata));
        return entityId;
    }

    private void destroyLabels(UUID playerId, List<Integer> labelIds) {
        if (labelIds.isEmpty()) return;
        Player p = Bukkit.getPlayer(playerId);
        if (p == null || !p.isOnline()) return;
        int[] ids = labelIds.stream().mapToInt(Integer::intValue).toArray();
        PacketEvents.getAPI().getPlayerManager().sendPacket(p, new WrapperPlayServerDestroyEntities(ids));
    }

    private void drawBox2D(Player p, Box2D b, RelPos origin, double y, Particle.DustOptions dust) {
        double x1 = origin.x() + b.minX();
        double x2 = origin.x() + b.maxX();
        double z1 = origin.z() + b.minZ();
        double z2 = origin.z() + b.maxZ();
        drawWorldLine(p, x1, y, z1, x2, y, z1, dust);
        drawWorldLine(p, x2, y, z1, x2, y, z2, dust);
        drawWorldLine(p, x2, y, z2, x1, y, z2, dust);
        drawWorldLine(p, x1, y, z2, x1, y, z1, dust);
    }

    private void drawBox3D(Player p, Box3D b, RelPos origin, Particle.DustOptions dust) {
        double x1 = origin.x() + b.minX(), x2 = origin.x() + b.maxX();
        double y1 = origin.y() + b.minY(), y2 = origin.y() + b.maxY();
        double z1 = origin.z() + b.minZ(), z2 = origin.z() + b.maxZ();
        drawWorldLine(p, x1, y1, z1, x2, y1, z1, dust);
        drawWorldLine(p, x2, y1, z1, x2, y1, z2, dust);
        drawWorldLine(p, x2, y1, z2, x1, y1, z2, dust);
        drawWorldLine(p, x1, y1, z2, x1, y1, z1, dust);
        drawWorldLine(p, x1, y2, z1, x2, y2, z1, dust);
        drawWorldLine(p, x2, y2, z1, x2, y2, z2, dust);
        drawWorldLine(p, x2, y2, z2, x1, y2, z2, dust);
        drawWorldLine(p, x1, y2, z2, x1, y2, z1, dust);
        drawWorldLine(p, x1, y1, z1, x1, y2, z1, dust);
        drawWorldLine(p, x2, y1, z1, x2, y2, z1, dust);
        drawWorldLine(p, x2, y1, z2, x2, y2, z2, dust);
        drawWorldLine(p, x1, y1, z2, x1, y2, z2, dust);
    }

    private void drawLine(Player p, RelPos a, RelPos b, RelPos origin, double y, Particle.DustOptions dust) {
        drawWorldLine(p, origin.x() + a.x(), y, origin.z() + a.z(), origin.x() + b.x(), y, origin.z() + b.z(), dust);
    }

    private void drawWorldLine(Player p, double x1, double y1, double z1, double x2, double y2, double z2, Particle.DustOptions dust) {
        double dist = Math.sqrt(Math.pow(x2 - x1, 2) + Math.pow(y2 - y1, 2) + Math.pow(z2 - z1, 2));
        int steps = Math.max(2, (int) Math.ceil(dist / 1.5));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            p.spawnParticle(Particle.DUST, x1 + (x2 - x1) * t, y1 + (y2 - y1) * t, z1 + (z2 - z1) * t, 1, 0, 0, 0, 0, dust);
        }
    }
}
