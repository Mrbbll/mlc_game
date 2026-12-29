package com.mlc.mlcgames.clash.tower;

/** 主防御塔角色。 */
public enum TowerRole {
    PRINCESS("副塔"),
    KING("国王塔");

    private final String displayName;

    TowerRole(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static TowerRole parse(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toUpperCase()) {
            case "PRINCESS" -> PRINCESS;
            case "KING" -> KING;
            default -> null;
        };
    }
}
