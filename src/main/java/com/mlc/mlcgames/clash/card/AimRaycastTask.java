package com.mlc.mlcgames.clash.card;

import com.mlc.mlcgames.clash.card.CardEnums.CardCategory;
import com.mlc.mlcgames.clash.card.CardEnums.SpellKind;
import com.mlc.mlcgames.clash.map.MapTemplate;
import com.mlc.mlcgames.clash.map.ZoneEvaluator;
import com.mlc.mlcgames.clash.packet.VirtualPreviewService;
import com.mlc.mlcgames.clash.packet.VirtualPreviewService.IndicatorKind;
import com.mlc.mlcgames.clash.player.ClashPlayer;
import com.mlc.mlcgames.clash.state.TeamSide;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 指挥官高空瞄准射线任务：求交地图地面平面 y = origin.y，
 * 通过 VirtualPreviewService 发送仅本队可见的纯发包地面贴图预览。
 */
public final class AimRaycastTask {
    private final VirtualPreviewService previewService;
    private final CardRegistry cardRegistry;
    private final boolean showTeammateCursor;

    public AimRaycastTask(VirtualPreviewService previewService, CardRegistry cardRegistry, boolean showTeammateCursor) {
        this.previewService = previewService;
        this.cardRegistry = cardRegistry;
        this.showTeammateCursor = showTeammateCursor;
    }

    public void updatePlayer(ClashPlayer cp, MapTemplate map, ZoneEvaluator zones,
                             Set<String> destroyedTowerIds, Collection<double[]> buildingFootprints,
                             List<Player> teamViewers) {
        updatePlayer(cp, map, zones, destroyedTowerIds, buildingFootprints, teamViewers, List.of());
    }

    public void updatePlayer(ClashPlayer cp, MapTemplate map, ZoneEvaluator zones,
                             Set<String> destroyedTowerIds, Collection<double[]> buildingFootprints,
                             List<Player> teamViewers, List<Player> spectators) {
        Player p = cp.bukkit();
        if (p == null || !p.isOnline() || cp.cycle() == null) return;
        String key = "aim_" + cp.uuid();
        String rangeKey = "aim_range_" + cp.uuid();
        String blindKey = "aim_blind_" + cp.uuid();
        int slot = p.getInventory().getHeldItemSlot();
        if (slot < 0 || slot > 3) {
            previewService.remove(key);
            previewService.remove(rangeKey);
            previewService.remove(blindKey);
            cp.updateAim(null, null, false);
            return;
        }
        String cardId = cp.cycle().cardAt(slot);
        CardDefinition card = cardRegistry.get(cardId);
        if (card == null) {
            previewService.remove(key);
            previewService.remove(rangeKey);
            previewService.remove(blindKey);
            cp.updateAim(null, null, false);
            return;
        }
        Location hit = raycastGround(p, map.origin().y(), map);
        if (hit == null) {
            previewService.remove(key);
            previewService.remove(rangeKey);
            previewService.remove(blindKey);
            cp.updateAim(null, cardId, false);
            return;
        }

        CastValidator.Result res = CastValidator.validate(cp, card, hit, map, zones, destroyedTowerIds, buildingFootprints);
        cp.updateAim(hit, cardId, res.valid());

        IndicatorKind kind;
        float width;
        float length;
        float yaw = cp.team() == TeamSide.RED ? 0.0f : 180.0f;

        Location displayCenter = hit;
        if (!res.valid()) {
            kind = IndicatorKind.DEPLOY_INVALID;
            width = (float) (card.previewRadius() * 2.0);
            length = width;
        } else if (card.category() == CardCategory.SPELL && card.spell() != null) {
            if (card.spell().kind() == SpellKind.LINE_ROLL) {
                kind = IndicatorKind.SPELL_LINE;
                width = (float) card.spell().width();
                length = (float) card.spell().length();
                double zSign = cp.team() == TeamSide.RED ? 1.0 : -1.0;
                displayCenter = hit.clone().add(0, 0, zSign * length * 0.5);
            } else {
                kind = IndicatorKind.SPELL_AOE;
                width = (float) (card.spell().radius() * 2.0);
                length = width;
            }
        } else if (card.category() == CardCategory.BUILDING) {
            kind = IndicatorKind.BUILDING_FOOTPRINT;
            width = (float) (card.previewRadius() * 2.0);
            length = width;
        } else {
            kind = IndicatorKind.DEPLOY_VALID;
            width = (float) (card.previewRadius() * 2.0);
            length = width;
        }

        // 非法红圈仅本人可见；合法预览按开关决定是否共享给本队；旁观者始终可见双方全部预览框
        List<Player> baseViewers = (!res.valid() || !showTeammateCursor)
                ? Collections.singletonList(p)
                : teamViewers;
        List<Player> viewers;
        if (spectators == null || spectators.isEmpty()) {
            viewers = baseViewers;
        } else {
            viewers = new java.util.ArrayList<>(baseViewers);
            for (Player sp : spectators) {
                if (sp != null && sp.isOnline() && !viewers.contains(sp)) viewers.add(sp);
            }
        }
        previewService.showOrUpdate(key, kind, displayCenter, width, length, yaw, viewers);

        // 放置有攻击范围的建筑时同步显示射程圈（及迫击炮近身盲区红圈）
        if (res.valid() && card.category() == CardCategory.BUILDING
                && card.building() != null && card.building().range() > 0.05) {
            var b = card.building();
            float outerDiam = (float) ((b.range() + b.radius()) * 2.0);
            previewService.showOrUpdate(rangeKey, IndicatorKind.RANGE_RING,
                    hit.clone().add(0, -0.01, 0), outerDiam, outerDiam, 0f, viewers);
            var minRangeTrait = b.findTrait("MIN_RANGE");
            double minRange = minRangeTrait != null ? minRangeTrait.dbl("min", 0.0) : 0.0;
            if (minRange > 0.05) {
                float innerDiam = (float) ((minRange + b.radius()) * 2.0);
                previewService.showOrUpdate(blindKey, IndicatorKind.BLIND_RING,
                        hit.clone().add(0, 0.01, 0), innerDiam, innerDiam, 0f, viewers);
            } else {
                previewService.remove(blindKey);
            }
        } else {
            previewService.remove(rangeKey);
            previewService.remove(blindKey);
        }
    }

    public static Location raycastGround(Player player, double groundY, MapTemplate map) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        if (dir.getY() >= -0.05) return null; // 抬头望天不产生地面落点
        World w = eye.getWorld();

        double minX = map.origin().x() + map.bounds().box().minX() - 4;
        double maxX = map.origin().x() + map.bounds().box().maxX() + 4;
        double minZ = map.origin().z() + map.bounds().box().minZ() - 4;
        double maxZ = map.origin().z() + map.bounds().box().maxZ() + 4;

        // 优先用真实方块射线求交，使放置预览贴合当前准星指向的方块顶面（不埋在地底）
        var hitResult = w.rayTraceBlocks(eye, dir, 120.0, org.bukkit.FluidCollisionMode.NEVER, true);
        if (hitResult != null && hitResult.getHitBlock() != null) {
            Location pos = hitResult.getHitPosition().toLocation(w);
            double hx = Math.clamp(pos.getX(), minX, maxX);
            double hz = Math.clamp(pos.getZ(), minZ, maxZ);
            double relX = hx - map.origin().x();
            double relZ = hz - map.origin().z();
            double surfaceY = Math.max(pos.getY(), hitResult.getHitBlock().getBoundingBox().getMaxY());
            // 若命中了过高屋顶/装饰墙，回退到已录入地面高度
            if (surfaceY > map.origin().y() + 4.5 || surfaceY < map.origin().y() - 4.0) {
                surfaceY = map.surfaceWorldYAt(relX, relZ);
            }
            return new Location(w, hx, surfaceY, hz);
        }

        // 没碰到实体方块时，回退至地面平面求交，并自动抬升至区域表面 topY
        double t = (groundY - eye.getY()) / dir.getY();
        if (t <= 0 || t > 120.0) return null;
        double hx = Math.clamp(eye.getX() + dir.getX() * t, minX, maxX);
        double hz = Math.clamp(eye.getZ() + dir.getZ() * t, minZ, maxZ);
        double surfaceY = map.surfaceWorldYAt(hx - map.origin().x(), hz - map.origin().z());
        return new Location(w, hx, surfaceY, hz);
    }
}
