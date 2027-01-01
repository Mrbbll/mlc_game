package com.mlc.mlcgames.bank.utils;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Fillutils {
    public static final List<Block> replaceblocks = new ArrayList<>();

    public static int getreplaceblock(Location location1, Location location2, Material material1, Material material2) {
        replaceblocks.clear();
        if (location1 == null || location2 == null) {
            return 0;
        }
        World world = location1.getWorld();
        if (world == null || !world.equals(location2.getWorld())) {
            return 0;
        }

        int minX = Math.min(location1.getBlockX(), location2.getBlockX());
        int maxX = Math.max(location1.getBlockX(), location2.getBlockX());
        int minY = Math.min(location1.getBlockY(), location2.getBlockY());
        int maxY = Math.max(location1.getBlockY(), location2.getBlockY());
        int minZ = Math.min(location1.getBlockZ(), location2.getBlockZ());
        int maxZ = Math.max(location1.getBlockZ(), location2.getBlockZ());

        // 防止未配置的超大区域卡死
        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        if (volume <= 0 || volume > 5_000_000L) {
            return 0;
        }

        // 先按正确的区块坐标 (block >> 4) 加载涉及区块，避免把方块坐标当区块坐标传参
        Set<Long> loadedChunks = new HashSet<>();
        int minChunkX = minX >> 4;
        int maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4;
        int maxChunkZ = maxZ >> 4;
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                long key = (((long) cx) << 32) | (cz & 0xffffffffL);
                if (loadedChunks.add(key)) {
                    Chunk chunk = world.getChunkAt(cx, cz);
                    if (!chunk.isLoaded()) {
                        chunk.load();
                    }
                }
            }
        }

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Block block = world.getBlockAt(x, y, z);
                    Material material = block.getType();
                    if (material == material1 || material == material2) {
                        replaceblocks.add(block);
                    }
                }
            }
        }
        return replaceblocks.size();
    }

    public static void replaceblock(Material material) {
        if (replaceblocks.isEmpty()) {
            return;
        }
        for (Block block : replaceblocks) {
            if (block != null && block.getType() != material) {
                block.setType(material, false);
            }
        }
    }
}
