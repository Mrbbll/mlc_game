package com.mlc.mlcgames.clash.card;

import com.mlc.mlcgames.clash.card.CardEnums.CardCategory;
import com.mlc.mlcgames.clash.card.CardEnums.MoveLayer;
import com.mlc.mlcgames.clash.card.CardEnums.SpellKind;
import com.mlc.mlcgames.clash.card.CardEnums.TargetFilter;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.EntityType;

import java.util.List;
import java.util.Map;

/** 数据驱动卡牌定义记录（完全映射 cards.yml）。 */
public record CardDefinition(
        String id,
        String name,
        CardCategory category,
        int cost,
        Material icon,
        UnitSpec unit,
        BuildingSpec building,
        SpellSpec spell,
        String note
) {
    public record TraitSpec(String type, Map<String, Object> params) {
        public String str(String key, String def) {
            Object v = params.get(key);
            return v == null ? def : String.valueOf(v);
        }

        public double dbl(String key, double def) {
            Object v = params.get(key);
            if (v instanceof Number n) return n.doubleValue();
            if (v == null) return def;
            try { return Double.parseDouble(String.valueOf(v)); }
            catch (NumberFormatException e) { return def; }
        }

        public int integer(String key, int def) {
            Object v = params.get(key);
            if (v instanceof Number n) return n.intValue();
            if (v == null) return def;
            try { return Integer.parseInt(String.valueOf(v)); }
            catch (NumberFormatException e) { return def; }
        }

        public boolean bool(String key, boolean def) {
            Object v = params.get(key);
            if (v instanceof Boolean b) return b;
            if (v == null) return def;
            return Boolean.parseBoolean(String.valueOf(v));
        }
    }

    public record EquipmentSpec(String helmet, String chest, String legs, String boots,
                                String mainHand, String offHand, boolean glintMainHand) {
        public static final EquipmentSpec EMPTY = new EquipmentSpec(null, null, null, null, null, null, false);
    }

    public record UnitSpec(
            EntityType entityType,
            EntityType passengerType,
            boolean baby,
            int slimeSize,
            int count,
            double scale,
            double hp,
            double damage,
            double attackIntervalSec,
            double range,
            double moveSpeed,
            MoveLayer layer,
            TargetFilter target,
            double splashRadius,
            String projectile,
            EquipmentSpec equipment,
            EquipmentSpec passengerEquipment,
            List<TraitSpec> traits
    ) {
        public double shieldHp() {
            double total = 0;
            for (TraitSpec t : traits) {
                if ("SHIELD".equalsIgnoreCase(t.type())) total += t.dbl("hp", 0);
            }
            return total;
        }
    }

    public record BlockPartSpec(double dx, double dy, double dz, String materialToken,
                                float sx, float sy, float sz) {}

    public record BuildingSpec(
            EntityType coreEntity,
            double coreScale,
            double coreOffsetY,
            double hp,
            double lifetimeSec,
            double damage,
            double attackIntervalSec,
            double range,
            TargetFilter target,
            double radius,
            double splashRadius,
            String projectile,
            List<BlockPartSpec> baseBlocks,
            List<TraitSpec> traits
    ) {
        public TraitSpec findTrait(String type) {
            for (TraitSpec t : traits) {
                if (t.type().equalsIgnoreCase(type)) return t;
            }
            return null;
        }
    }

    public record SpellSpec(
            SpellKind kind,
            double flightSeconds,
            double durationSeconds,
            double radius,
            double width,
            double length,
            double speed,
            int waves,
            int waveGapTicks,
            int ticks,
            int targets,
            double damage,
            double towerDamage,
            double buildingMultiplier,
            boolean groundOnly,
            double stunSeconds,
            double freezeSeconds,
            double slowSeconds,
            double slowRatio,
            double knockback,
            double pullStrength,
            double allyRageBoost,
            Particle particle,
            Sound sound,
            Material visualItem,
            double visualScale,
            Material rollBlock,
            boolean lightning,
            String summonUnitId,
            int summonCount
    ) {}

    public double previewRadius() {
        return switch (category) {
            case UNIT -> 1.2;
            case BUILDING -> building != null ? Math.max(1.0, building.radius()) : 1.2;
            case SPELL -> spell != null ? spell.radius() : 2.5;
        };
    }

    public double previewRange() {
        return category == CardCategory.BUILDING && building != null ? building.range() : 0.0;
    }
}
