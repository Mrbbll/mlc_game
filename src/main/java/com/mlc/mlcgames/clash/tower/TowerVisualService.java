package com.mlc.mlcgames.clash.tower;

import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.state.TeamSide;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * 主防御塔表现服务：内存 BlockData 快照、战损废墟替换、局末/关服无损回滚、头顶 TextDisplay 血条。
 */
public final class TowerVisualService {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private record BlockSnapshot(int x, int y, int z, BlockData data) {}

    private final List<BlockSnapshot> snapshots = new ArrayList<>();
    private TextDisplay hpDisplay;
    private boolean ruined = false;

    public void spawnHpDisplay(World world, RelPos origin, RelPos relPos, TeamSide team, TowerRole role,
                               double hp, double maxHp, boolean awake) {
        removeHpDisplay();
        Location loc = relPos.toWorld(world, origin);
        hpDisplay = world.spawn(loc, TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setSeeThrough(true);
            td.setShadowed(true);
            td.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            td.setPersistent(false);
            td.setInvulnerable(true);
        });
        updateHpDisplay(team, role, hp, maxHp, awake, false);
    }

    public void updateHpDisplay(TeamSide team, TowerRole role, double hp, double maxHp, boolean awake, boolean destroyed) {
        updateHpDisplay(team, role, hp, maxHp, awake, destroyed, "");
    }

    public void updateHpDisplay(TeamSide team, TowerRole role, double hp, double maxHp,
                                boolean awake, boolean destroyed, String statusTag) {
        if (hpDisplay == null || !hpDisplay.isValid()) return;
        if (destroyed) {
            removeHpDisplay();
            return;
        }
        double ratio = maxHp > 0 ? Math.clamp(hp / maxHp, 0.0, 1.0) : 0.0;
        int filled = (int) Math.round(ratio * 10);
        String bar = team.miniMessageTag() + "█".repeat(filled) + "<dark_gray>" + "█".repeat(10 - filled) + "</dark_gray>";
        String state = (role == TowerRole.KING && !awake) ? " <gray>[休眠中]</gray>" : "";
        String extra = (statusTag != null && !statusTag.isEmpty()) ? " " + statusTag : "";
        String text = String.format(Locale.ROOT,
                "%s♛ %s%s%s\n%s\n<white>%.0f / %.0f</white>",
                team.miniMessageTag(), role.displayName(), state, extra, bar, Math.max(0, hp), maxHp);
        hpDisplay.text(MM.deserialize(text));
    }

    public void collapseToRuins(World world, RelPos origin, Box3D structureBounds, long seed) {
        if (ruined) return;
        ruined = true;
        snapshots.clear();
        int minX = (int) Math.floor(origin.x() + structureBounds.minX());
        int maxX = (int) Math.ceil(origin.x() + structureBounds.maxX()) - 1;
        int minY = (int) Math.floor(origin.y() + structureBounds.minY());
        int maxY = (int) Math.ceil(origin.y() + structureBounds.maxY()) - 1;
        int minZ = (int) Math.floor(origin.z() + structureBounds.minZ());
        int maxZ = (int) Math.ceil(origin.z() + structureBounds.maxZ()) - 1;

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Block block = world.getBlockAt(x, y, z);
                    snapshots.add(new BlockSnapshot(x, y, z, block.getBlockData().clone()));
                }
            }
        }

        Location center = structureBounds.center().toWorld(world, origin);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, center, 2, 1.0, 1.0, 1.0, 0.0);
        world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, center, 24, 1.5, 1.2, 1.5, 0.02);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.4f, 0.75f);

        Random rnd = new Random(seed);
        for (BlockSnapshot snap : snapshots) {
            if (snap.data().getMaterial().isAir()) continue;
            Block block = world.getBlockAt(snap.x(), snap.y(), snap.z());
            int dy = snap.y() - minY;
            if (dy == 0) {
                Material mat = switch (rnd.nextInt(3)) {
                    case 0 -> Material.COBBLESTONE;
                    case 1 -> Material.CRACKED_STONE_BRICKS;
                    default -> Material.STONE_BRICKS;
                };
                block.setType(mat, false);
            } else if (dy == 1 && rnd.nextDouble() < 0.45) {
                Material mat = rnd.nextDouble() < 0.25 ? Material.STONE_BRICK_SLAB : Material.CRACKED_STONE_BRICKS;
                block.setType(mat, false);
            } else {
                block.setType(Material.AIR, false);
            }
        }
        removeHpDisplay();
    }

    public void restore(World world) {
        if (!snapshots.isEmpty() && world != null) {
            for (BlockSnapshot snap : snapshots) {
                world.getBlockAt(snap.x(), snap.y(), snap.z()).setBlockData(snap.data(), false);
            }
            snapshots.clear();
        }
        ruined = false;
        removeHpDisplay();
    }

    public void removeHpDisplay() {
        if (hpDisplay != null) {
            if (hpDisplay.isValid()) hpDisplay.remove();
            hpDisplay = null;
        }
    }
}
