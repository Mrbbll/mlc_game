package com.mlc.mlcgames.clash.map;

import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapTemplate.BridgeSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.DeployZoneSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.state.TeamSide;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 向管理员定向发送彩色粒子边框预览（绿=红队部署区，青=蓝队部署区，红=禁放区，金=桥梁路点，紫=塔碰撞箱）。 */
public final class MapParticlePreviewer {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Particle.DustOptions RED_ZONE = new Particle.DustOptions(Color.fromRGB(0x2ECC71), 1.1f);
    private static final Particle.DustOptions BLUE_ZONE = new Particle.DustOptions(Color.fromRGB(0x00BCD4), 1.1f);
    private static final Particle.DustOptions BLOCKED = new Particle.DustOptions(Color.fromRGB(0xE53935), 1.1f);
    private static final Particle.DustOptions BRIDGE = new Particle.DustOptions(Color.fromRGB(0xFFD54F), 1.3f);
    private static final Particle.DustOptions TOWER = new Particle.DustOptions(Color.fromRGB(0xAB47BC), 1.1f);

    private final JavaPlugin plugin;
    private final ArenaWorldManager worldManager;
    private final Map<UUID, BukkitTask> active = new ConcurrentHashMap<>();

    public MapParticlePreviewer(JavaPlugin plugin, ArenaWorldManager worldManager) {
        this.plugin = plugin;
        this.worldManager = worldManager;
    }

    public void toggle(Player player, MapTemplate map) {
        BukkitTask prev = active.remove(player.getUniqueId());
        if (prev != null) {
            prev.cancel();
            player.sendMessage(MM.deserialize("<gray>已关闭地图粒子预览。</gray>"));
            return;
        }
        World world = worldManager.resolveWorld(map.worldName());
        if (world == null) {
            player.sendMessage(MM.deserialize("<red>地图所属世界未加载: " + map.worldName() + "</red>"));
            return;
        }
        RelPos origin = map.origin();
        BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || !player.getWorld().equals(world)) {
                stop(player.getUniqueId());
                return;
            }
            double y = origin.y() + 0.5;
            for (DeployZoneSpec zone : map.team(TeamSide.RED).deployZones()) {
                for (Box2D b : zone.boxes()) drawBox2D(player, b, origin, y, RED_ZONE);
            }
            for (DeployZoneSpec zone : map.team(TeamSide.BLUE).deployZones()) {
                for (Box2D b : zone.boxes()) drawBox2D(player, b, origin, y, BLUE_ZONE);
            }
            for (Box2D b : map.blockedZones()) {
                drawBox2D(player, b, origin, y + 0.25, BLOCKED);
            }
            for (BridgeSpec br : map.bridges()) {
                drawLine(player, br.redEntry(), br.center(), origin, y + 0.6, BRIDGE);
                drawLine(player, br.center(), br.blueEntry(), origin, y + 0.6, BRIDGE);
            }
            for (TowerSpec t : map.allTowers()) {
                drawBox3D(player, t.hitbox(), origin, TOWER);
            }
        }, 0L, 12L);
        active.put(player.getUniqueId(), task);
        player.sendMessage(MM.deserialize("<green>已开启地图 <yellow>" + map.id()
                + "</yellow> 粒子预览</green> <gray>（绿=红队部署 青=蓝队部署 红=禁放 金=桥 紫=塔；再次执行关闭）</gray>"));
    }

    public void stop(UUID playerId) {
        BukkitTask task = active.remove(playerId);
        if (task != null) task.cancel();
    }

    public void stopAll() {
        for (BukkitTask task : active.values()) task.cancel();
        active.clear();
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
