package com.mlc.mlcgames.clash.card;

/** 卡牌分类、移动层、索敌目标与法术形态枚举。 */
public final class CardEnums {
    private CardEnums() {}

    public enum CardCategory {
        UNIT("部队"),
        BUILDING("建筑"),
        SPELL("法术");

        private final String label;
        CardCategory(String label) { this.label = label; }
        public String label() { return label; }
    }

    public enum MoveLayer {
        GROUND("地面"),
        GROUND_JUMP_RIVER("跳河"),
        AIR("空中"),
        STATIC_BUILDING("固定");

        private final String label;
        MoveLayer(String label) { this.label = label; }
        public String label() { return label; }
    }

    public enum TargetFilter {
        ALL("陆空"),
        GROUND_ONLY("仅地"),
        BUILDINGS_ONLY("建筑");

        private final String label;
        TargetFilter(String label) { this.label = label; }
        public String label() { return label; }
    }

    public enum SpellKind {
        INSTANT_CIRCLE("瞬发圆"),
        PROJECTILE_CIRCLE("投射圆"),
        LINE_ROLL("直线滚"),
        ZONE_DOT("持续区"),
        HIGHEST_HP_STRIKE("锁敌雷");

        private final String label;
        SpellKind(String label) { this.label = label; }
        public String label() { return label; }
    }
}
