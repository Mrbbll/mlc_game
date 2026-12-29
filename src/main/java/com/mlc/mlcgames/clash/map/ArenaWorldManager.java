package com.mlc.mlcgames.clash.map;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Random;

/**
 * 零第三方依赖的内置虚空竞技场世界管理器。
 * 使用 Paper 原生 WorldCreator + 空 ChunkGenerator 自动创建并锁定环境规则。
 */
public final class ArenaWorldManager {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final JavaPlugin plugin;
    private String worldName;
    private int platformY;
    private World arenaWorld;

    public ArenaWorldManager(JavaPlugin plugin, String worldName, int platformY) {
        this.plugin = plugin;
        this.worldName = worldName;
        this.platformY = platformY;
    }

    public World ensureLoaded() {
        World existing = Bukkit.getWorld(worldName);
        if (existing != null) {
            this.arenaWorld = existing;
            lockRules(existing);
            return existing;
        }
        WorldCreator creator = new WorldCreator(worldName);
        creator.generator(new VoidChunkGenerator());
        creator.generateStructures(false);
        World created = creator.createWorld();
        if (created == null) {
            throw new IllegalStateException("无法创建或加载虚空世界: " + worldName);
        }
        lockRules(created);
        ensureInitialPlatform(created);
        created.setSpawnLocation(0, platformY + 1, 0);
        this.arenaWorld = created;
        plugin.getLogger().info("[Clash] 已加载专用虚空竞技场世界: " + worldName);
        return created;
    }

    private void lockRules(World world) {
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.SPAWN_MONSTERS, false);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        world.setGameRule(GameRules.SPAWN_PATROLS, false);
        world.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        world.setGameRule(GameRules.SPAWN_WARDENS, false);
        world.setGameRule(GameRules.SPAWNER_BLOCKS_WORK, false);
        world.setGameRule(GameRules.MOB_GRIEFING, false);
        world.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        world.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        world.setTime(6000L);
        world.setStorm(false);
        world.setThundering(false);
    }

    private void ensureInitialPlatform(World world) {
        if (!world.getBlockAt(0, platformY, 0).getType().isAir()) return;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                Material mat = (dx == 0 && dz == 0) ? Material.BEDROCK : Material.GLASS;
                world.getBlockAt(dx, platformY, dz).setType(mat, false);
            }
        }
    }

    public World world() {
        return arenaWorld != null ? arenaWorld : Bukkit.getWorld(worldName);
    }

    public String worldName() {
        return worldName;
    }

    public void reconfigure(String worldName, int platformY) {
        this.worldName = worldName;
        this.platformY = platformY;
    }

    public World resolveWorld(String name) {
        if (name == null || name.isBlank()) return ensureLoaded();
        if (name.equalsIgnoreCase(worldName)) return ensureLoaded();
        return Bukkit.getWorld(name);
    }

    public void teleportForBuilding(Player player) {
        World w = ensureLoaded();
        player.setGameMode(GameMode.CREATIVE);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.teleport(new Location(w, 0.5, platformY + 1.5, 0.5));
        player.sendMessage(MM.deserialize("<green>已传送至虚空建图世界 <yellow>" + worldName + "</yellow>（已开启创造与飞行）。</green>"));
    }

    /** 空区块生成器，零地形开销。 */
    public static final class VoidChunkGenerator extends ChunkGenerator {
        @Override
        public boolean shouldGenerateNoise() { return false; }

        @Override
        public boolean shouldGenerateSurface() { return false; }

        @Override
        public boolean shouldGenerateCaves() { return false; }

        @Override
        public boolean shouldGenerateDecorations() { return false; }

        @Override
        public boolean shouldGenerateMobs() { return false; }

        @Override
        public boolean shouldGenerateStructures() { return false; }

        @Override
        public Location getFixedSpawnLocation(World world, Random random) {
            return new Location(world, 0.5, 64.0, 0.5);
        }
    }
}
