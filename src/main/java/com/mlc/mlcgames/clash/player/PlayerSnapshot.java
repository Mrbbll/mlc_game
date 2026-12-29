package com.mlc.mlcgames.clash.player;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collection;

/** 玩家入场前跨世界状态快照与无损还原。 */
public final class PlayerSnapshot {
    private final Location location;
    private final ItemStack[] contents;
    private final GameMode gameMode;
    private final double health;
    private final double maxHealth;
    private final int foodLevel;
    private final float saturation;
    private final int level;
    private final float exp;
    private final boolean allowFlight;
    private final boolean flying;
    private final boolean collidable;
    private final boolean invulnerable;
    private final Collection<PotionEffect> effects;
    private final org.bukkit.scoreboard.Scoreboard scoreboard;

    private PlayerSnapshot(Player player) {
        this.location = player.getLocation().clone();
        this.contents = cloneItems(player.getInventory().getContents());
        this.gameMode = player.getGameMode();
        this.health = player.getHealth();
        var maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
        this.maxHealth = maxAttr != null ? maxAttr.getBaseValue() : 20.0;
        this.foodLevel = player.getFoodLevel();
        this.saturation = player.getSaturation();
        this.level = player.getLevel();
        this.exp = player.getExp();
        this.allowFlight = player.getAllowFlight();
        this.flying = player.isFlying();
        this.collidable = player.isCollidable();
        this.invulnerable = player.isInvulnerable();
        this.effects = new ArrayList<>(player.getActivePotionEffects());
        this.scoreboard = player.getScoreboard();
    }

    public static PlayerSnapshot capture(Player player) {
        return new PlayerSnapshot(player);
    }

    public void restore(Player player) {
        if (!player.isOnline()) return;
        for (PotionEffect effect : new ArrayList<>(player.getActivePotionEffects())) {
            player.removePotionEffect(effect.getType());
        }
        player.getInventory().setContents(cloneItems(contents));
        player.setGameMode(gameMode);
        var maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxAttr != null) maxAttr.setBaseValue(maxHealth);
        player.setHealth(Math.min(Math.max(1.0, health), maxHealth));
        player.setFoodLevel(foodLevel);
        player.setSaturation(saturation);
        player.setLevel(level);
        player.setExp(Math.clamp(exp, 0.0f, 0.999f));
        player.setAllowFlight(allowFlight);
        player.setFlying(allowFlight && flying);
        player.setCollidable(collidable);
        player.setInvulnerable(invulnerable);
        for (PotionEffect effect : effects) player.addPotionEffect(effect);
        if (scoreboard != null) player.setScoreboard(scoreboard);
        if (location.getWorld() != null) {
            player.teleport(location);
        }
    }

    private static ItemStack[] cloneItems(ItemStack[] src) {
        ItemStack[] copy = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) {
            copy[i] = src[i] == null ? null : src[i].clone();
        }
        return copy;
    }
}
