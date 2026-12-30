package com.mlc.mlcgames.clash.map;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.function.operation.ForwardExtentCopy;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.util.SideEffectSet;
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

import java.io.File;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Level;

/**
 * 零第三方多世界插件依赖的内置虚空竞技场世界管理器。
 * 支持：1) 自动创建专用虚空建图世界；2) 每局开战从模板世界克隆独立临时副本世界，局末卸载删除（原世界零修改）。
 */
public final class ArenaWorldManager {
    public record PreparedMatch(World world, int yShift) {}

    public static final String TEMP_WORLD_PREFIX = "clash_match_";
    public static final String REUSABLE_MATCH_WORLD = "clash_match_instance";
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private CuboidRegion lastCopiedRegion;
    private int matchGroundY = 0;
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

    public void setMatchGroundY(int matchGroundY) {
        this.matchGroundY = matchGroundY;
    }

    public World resolveWorld(String name) {
        if (name == null || name.isBlank()) return ensureLoaded();
        if (name.equalsIgnoreCase(worldName)) return ensureLoaded();
        return Bukkit.getWorld(name);
    }

    /**
     * 每局开战复用独立副本虚空世界（不删除世界目录），从模板世界克隆 bounds 区域，
     * 并自动将低于 matchGroundY（默认 0）的场地抬升至 matchGroundY，避免虚空底部过黑。
     */
    public PreparedMatch prepareMatchWorld(MapTemplate template) {
        World sourceWorld = resolveWorld(template.worldName());
        if (sourceWorld == null) {
            throw new IllegalStateException("找不到模板世界: " + template.worldName());
        }
        World matchWorld = Bukkit.getWorld(REUSABLE_MATCH_WORLD);
        if (matchWorld == null) {
            WorldCreator creator = new WorldCreator(REUSABLE_MATCH_WORLD);
            creator.generator(new VoidChunkGenerator());
            creator.generateStructures(false);
            matchWorld = creator.createWorld();
            if (matchWorld == null) {
                throw new IllegalStateException("创建副本世界失败: " + REUSABLE_MATCH_WORLD);
            }
            matchWorld.setAutoSave(false);
            lockRules(matchWorld);
        }

        // 彻底清理复用副本世界残留的旧展示实体/生物/投射物（不影响原模板世界）
        purgeNonPlayerEntities(matchWorld);

        var weSource = BukkitAdapter.adapt(sourceWorld);
        var weTarget = BukkitAdapter.adapt(matchWorld);

        // 先清空上一局区域，防止切换不同大小/位置地图后残留旧方块
        if (lastCopiedRegion != null) {
            try (EditSession clear = WorldEdit.getInstance().newEditSessionBuilder()
                    .world(weTarget).maxBlocks(-1).fastMode(true).setSideEffectSet(SideEffectSet.none()).build()) {
                clear.setBlocks((com.sk89q.worldedit.regions.Region) lastCopiedRegion,
                        com.sk89q.worldedit.world.block.BlockTypes.AIR.getDefaultState());
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "[Clash] 清理上一局副本区域失败", e);
            }
        }

        // 计算 Y 轴抬升偏移（例如超平坦 y=-60 → yShift=+60，克隆后地面基准位于 y=0）
        var o = template.origin();
        var b = template.bounds().box();
        int yShift = o.y() < matchGroundY ? (int) Math.round(matchGroundY - o.y()) : 0;

        BlockVector3 min = BlockVector3.at(
                (int) Math.floor(o.x() + b.minX()) - 1,
                Math.max(sourceWorld.getMinHeight(), (int) Math.floor(o.y() + b.minY()) - 1),
                (int) Math.floor(o.z() + b.minZ()) - 1
        );
        BlockVector3 max = BlockVector3.at(
                (int) Math.ceil(o.x() + b.maxX()) + 1,
                Math.min(sourceWorld.getMaxHeight() - 1, (int) Math.ceil(o.y() + b.maxY()) + 1),
                (int) Math.ceil(o.z() + b.maxZ()) + 1
        );
        BlockVector3 dstMin = min.add(0, yShift, 0);
        BlockVector3 dstMax = max.add(0, yShift, 0);

        CuboidRegion region = new CuboidRegion(weSource, min, max);
        try (EditSession edit = WorldEdit.getInstance().newEditSessionBuilder()
                .world(weTarget).maxBlocks(-1).fastMode(true).setSideEffectSet(SideEffectSet.none()).build()) {
            ForwardExtentCopy copy = new ForwardExtentCopy(weSource, region, edit, dstMin);
            copy.setCopyingEntities(false);
            copy.setCopyingBiomes(false);
            Operations.complete(copy);
            lastCopiedRegion = new CuboidRegion(weTarget, dstMin, dstMax);
        } catch (Exception e) {
            throw new IllegalStateException("克隆地图模板到副本世界失败: " + e.getMessage(), e);
        }

        plugin.getLogger().info("[Clash] 已将地图 [" + template.id() + "] 克隆至副本世界 " + REUSABLE_MATCH_WORLD
                + "（Y 抬升 " + (yShift >= 0 ? "+" : "") + yShift + "，地面基准 Y=" + (o.y() + yShift) + "）");
        return new PreparedMatch(matchWorld, yShift);
    }

    /** 清理复用副本世界内所有非玩家实体（防止旧对局血条 TextDisplay、法术展示实体等残留）。 */
    public static int purgeNonPlayerEntities(World world) {
        if (world == null || !REUSABLE_MATCH_WORLD.equalsIgnoreCase(world.getName())) return 0;
        int removed = 0;
        for (org.bukkit.entity.Entity e : new java.util.ArrayList<>(world.getEntities())) {
            if (e instanceof Player) continue;
            if (e.isValid()) {
                e.remove();
                removed++;
            }
        }
        return removed;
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
