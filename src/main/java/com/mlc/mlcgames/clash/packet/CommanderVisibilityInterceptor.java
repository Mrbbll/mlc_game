package com.mlc.mlcgames.clash.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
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
import com.mlc.mlcgames.clash.state.TeamSide;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 跨阵营指挥官发包隐身拦截器（PacketEvents 协议层隔离）。
 * 拦截 10 种敌对指挥官实体包，放行 PLAYER_INFO_UPDATE / REMOVE 保留 Tab 列表。
 */
public final class CommanderVisibilityInterceptor extends PacketListenerAbstract {
    private final Map<Integer, TeamSide> trackedEntityTeam = new ConcurrentHashMap<>();
    private final Map<UUID, TeamSide> viewerTeam = new ConcurrentHashMap<>();
    private volatile boolean active = false;

    public CommanderVisibilityInterceptor() {
        super(PacketListenerPriority.NORMAL);
    }

    public void register() {
        PacketEvents.getAPI().getEventManager().registerListener(this);
    }

    public void unregister() {
        clearAll();
        PacketEvents.getAPI().getEventManager().unregisterListener(this);
    }

    public void activateMatch(Map<UUID, TeamSide> playerTeams) {
        trackedEntityTeam.clear();
        viewerTeam.clear();
        viewerTeam.putAll(playerTeams);
        Map<TeamSide, Set<Integer>> teamEntityIds = new ConcurrentHashMap<>();
        teamEntityIds.put(TeamSide.RED, ConcurrentHashMap.newKeySet());
        teamEntityIds.put(TeamSide.BLUE, ConcurrentHashMap.newKeySet());

        for (Map.Entry<UUID, TeamSide> entry : playerTeams.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null && p.isOnline()) {
                trackedEntityTeam.put(p.getEntityId(), entry.getValue());
                teamEntityIds.get(entry.getValue()).add(p.getEntityId());
            }
        }
        this.active = true;

        // 开局分队瞬间向每位玩家销毁所有敌方指挥官实体 ID
        for (Map.Entry<UUID, TeamSide> entry : playerTeams.entrySet()) {
            Player viewer = Bukkit.getPlayer(entry.getKey());
            if (viewer == null || !viewer.isOnline()) continue;
            Set<Integer> enemyIds = teamEntityIds.get(entry.getValue().opposite());
            if (enemyIds != null && !enemyIds.isEmpty()) {
                int[] ids = enemyIds.stream().mapToInt(Integer::intValue).toArray();
                PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, new WrapperPlayServerDestroyEntities(ids));
            }
        }
    }

    public void removePlayer(UUID uuid, int entityId) {
        viewerTeam.remove(uuid);
        trackedEntityTeam.remove(entityId);
    }

    public void clearAll() {
        this.active = false;
        // 通过 Bukkit showPlayer 提示客户端重新同步原本被隐藏的指挥官实体
        Collection<UUID> players = Set.copyOf(viewerTeam.keySet());
        trackedEntityTeam.clear();
        viewerTeam.clear();
        for (UUID aId : players) {
            Player a = Bukkit.getPlayer(aId);
            if (a == null || !a.isOnline()) continue;
            for (UUID bId : players) {
                if (aId.equals(bId)) continue;
                Player b = Bukkit.getPlayer(bId);
                if (b != null && b.isOnline()) {
                    // 仅触发实体包重发（先 hide 再 show 刷新客户端追踪状态）
                    a.hidePlayer(a.getServer().getPluginManager().getPlugins()[0], b);
                    a.showPlayer(a.getServer().getPluginManager().getPlugins()[0], b);
                }
            }
        }
    }

    public void clearAllWithPlugin(org.bukkit.plugin.java.JavaPlugin plugin) {
        this.active = false;
        Collection<UUID> players = Set.copyOf(viewerTeam.keySet());
        trackedEntityTeam.clear();
        viewerTeam.clear();
        for (UUID aId : players) {
            Player a = Bukkit.getPlayer(aId);
            if (a == null || !a.isOnline()) continue;
            for (UUID bId : players) {
                if (aId.equals(bId)) continue;
                Player b = Bukkit.getPlayer(bId);
                if (b != null && b.isOnline()) {
                    a.hidePlayer(plugin, b);
                    a.showPlayer(plugin, b);
                }
            }
        }
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (!active) return;
        UUID receiverId = event.getUser().getUUID();
        if (receiverId == null) return;
        TeamSide receiverTeam = viewerTeam.get(receiverId);
        if (receiverTeam == null) return;

        var type = event.getPacketType();
        if (type == PacketType.Play.Server.PLAYER_INFO_UPDATE
                || type == PacketType.Play.Server.PLAYER_INFO_REMOVE) {
            return;
        }

        int entityId = extractEntityId(type, event);
        if (entityId < 0) return;
        TeamSide targetTeam = trackedEntityTeam.get(entityId);
        if (targetTeam != null && targetTeam != receiverTeam) {
            event.setCancelled(true);
        }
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
