package com.mlc.mlcgames.clash.state;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.Material;

/** 对战双方阵营定义及颜色资源映射。 */
public enum TeamSide {
    RED("红方", "RED_", NamedTextColor.RED, "<red>", Color.fromRGB(0xE53935), DyeColor.RED, Material.RED_CONCRETE),
    BLUE("蓝方", "BLUE_", NamedTextColor.BLUE, "<blue>", Color.fromRGB(0x1E88E5), DyeColor.BLUE, Material.BLUE_CONCRETE);

    private final String displayName;
    private final String towerPrefix;
    private final NamedTextColor textColor;
    private final String miniMessageTag;
    private final Color leatherColor;
    private final DyeColor dyeColor;
    private final Material concreteMaterial;

    TeamSide(String displayName, String towerPrefix, NamedTextColor textColor, String miniMessageTag,
             Color leatherColor, DyeColor dyeColor, Material concreteMaterial) {
        this.displayName = displayName;
        this.towerPrefix = towerPrefix;
        this.textColor = textColor;
        this.miniMessageTag = miniMessageTag;
        this.leatherColor = leatherColor;
        this.dyeColor = dyeColor;
        this.concreteMaterial = concreteMaterial;
    }

    public TeamSide opposite() {
        return this == RED ? BLUE : RED;
    }

    public String displayName() {
        return displayName;
    }

    public String towerPrefix() {
        return towerPrefix;
    }

    public NamedTextColor textColor() {
        return textColor;
    }

    public String miniMessageTag() {
        return miniMessageTag;
    }

    public Color leatherColor() {
        return leatherColor;
    }

    public DyeColor dyeColor() {
        return dyeColor;
    }

    public Material concreteMaterial() {
        return concreteMaterial;
    }

    public static TeamSide parse(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toUpperCase()) {
            case "RED" -> RED;
            case "BLUE" -> BLUE;
            default -> null;
        };
    }
}
