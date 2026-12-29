package com.mlc.mlcgames.clash.card;

import com.mlc.mlcgames.clash.card.CardEnums.CardCategory;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapTemplate;
import com.mlc.mlcgames.clash.map.ZoneEvaluator;
import com.mlc.mlcgames.clash.player.ClashPlayer;
import org.bukkit.Location;

import java.util.Collection;
import java.util.Set;

/**
 * 出牌校验器：仅校验费用足够 + 落点合法（包含区 - 排除区 - 自动并入主塔 hitbox）。
 * 不设任何单位数量上限与建筑数量上限。
 */
public final class CastValidator {
    public record Result(boolean valid, String reason) {
        public static final Result OK = new Result(true, "");
    }

    private CastValidator() {}

    public static Result validate(ClashPlayer caster, CardDefinition card, Location groundLoc,
                                  MapTemplate map, ZoneEvaluator zones, Set<String> destroyedTowerIds,
                                  Collection<double[]> existingBuildingFootprints) {
        if (caster == null || card == null || groundLoc == null) {
            return new Result(false, "<red>无效目标位置</red>");
        }
        if (!caster.elixir().canAfford(card.cost())) {
            return new Result(false, "<red>圣水不足（需要 " + card.cost() + " 费）</red>");
        }
        RelPos rel = RelPos.fromWorld(groundLoc, map.origin());
        if (card.category() == CardCategory.SPELL) {
            if (!zones.inMapBoundsXZ(rel.x(), rel.z())) {
                return new Result(false, "<red>超出战场边界</red>");
            }
            return Result.OK;
        }
        if (zones.isBlocked(rel.x(), rel.z(), card.category() == CardCategory.BUILDING ? 0.5 : 0.0)) {
            return new Result(false, "<red>禁放区 / 塔基位置无法部署</red>");
        }
        if (!zones.isInUnlockedDeployZone(caster.team(), rel.x(), rel.z(), destroyedTowerIds)) {
            return new Result(false, "<red>只能部署在己方已解锁区域内</red>");
        }
        if (card.category() == CardCategory.BUILDING && card.building() != null) {
            double r = card.building().radius();
            if (zones.blocksBridgeCenter(rel.x(), rel.z(), r)) {
                return new Result(false, "<red>不能在桥梁主通道上建造</red>");
            }
            if (zones.overlapsBuilding(rel.x(), rel.z(), r, existingBuildingFootprints)) {
                return new Result(false, "<red>与其他已部署建筑重叠</red>");
            }
        }
        return Result.OK;
    }
}
