package com.mlc.mlcgames.clash.state;

/** 局内四阶段流转。 */
public enum MatchPhase {
    NORMAL(1.0, "常规阶段"),
    DOUBLE_ELIXIR(2.0, "双倍圣水"),
    OVERTIME(2.0, "加时骤死"),
    TRIPLE_ELIXIR(3.0, "三倍圣水"),
    TIEBREAKER(0.0, "绝杀判定");

    private final double elixirMultiplier;
    private final String displayName;

    MatchPhase(double elixirMultiplier, String displayName) {
        this.elixirMultiplier = elixirMultiplier;
        this.displayName = displayName;
    }

    public double elixirMultiplier() {
        return elixirMultiplier;
    }

    public String displayName() {
        return displayName;
    }
}
