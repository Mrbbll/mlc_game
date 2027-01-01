package com.mlc.mlcgames.zombieday.managers;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import static com.mlc.mlcgames.Mlcgames.miniMessage;

/** 僵尸末日全局 HUD：波次进度 BossBar 与信标商店/抽奖/区域门悬浮全息标签。 */
public final class ZombiedayHud {
    private static BossBar waveBar;
    private static final List<TextDisplay> holograms = new ArrayList<>();
    private static final List<AreaHolo> areaHolograms = new ArrayList<>();

    private ZombiedayHud() {}

    public static void showWaveBar(Set<Player> players) {
        hideWaveBar();
        waveBar = BossBar.bossBar(
                miniMessage.deserialize("<b><#02a82e>僵尸末日准备中...</b>"),
                1.0f,
                BossBar.Color.GREEN,
                BossBar.Overlay.PROGRESS
        );
        if (players != null) {
            for (Player player : players) {
                if (player != null && player.isOnline()) {
                    player.showBossBar(waveBar);
                }
            }
        }
        updateWaveBar();
    }

    public static void updateWaveBar() {
        if (waveBar == null) return;
        int turn = Math.max(0, Zombiedaygame.turn);
        int maxTurns = Math.max(1, Zombiedaygame.maxTurns);
        int cd = Math.max(0, Zombiedaygame.countdown);
        boolean isNight = cd <= 90;
        String timeState = isNight ? "<#ff6666>夜晚</#ff6666>" : "<#ffdd55>白天</#ffdd55>";
        String text = String.format(
                "<b><#55ff55>第 %d/%d 波</#55ff55></b> <dark_gray>|</dark_gray> <gray>剩余僵尸:</gray> <#ff5555><b>%d</b></#ff5555> <dark_gray>|</dark_gray> %s <white>%ds</white>",
                turn, maxTurns, Zombiedaygame.zombiecount, timeState, cd
        );
        // 进度条对应当前昼夜阶段倒计时（白天 30s / 夜晚 90s），与右侧倒计时直观一致
        float progress = isNight
                ? Math.max(0.0f, Math.min(1.0f, cd / 90.0f))
                : Math.max(0.0f, Math.min(1.0f, (cd - 90) / 30.0f));
        waveBar.name(miniMessage.deserialize(text));
        waveBar.progress(progress);
        waveBar.color(isNight ? BossBar.Color.RED : BossBar.Color.YELLOW);

        if (Teammanager.zombieday_team != null) {
            for (Player player : Teammanager.getteamplayer(Teammanager.zombieday_team)) {
                if (player != null && player.isOnline()) {
                    player.showBossBar(waveBar);
                }
            }
        }
    }

    public static void hideWaveBar() {
        if (waveBar == null) return;
        for (Player player : org.bukkit.Bukkit.getOnlinePlayers()) {
            player.hideBossBar(waveBar);
        }
        waveBar = null;
    }

    /** 扫描出生点周围已加载区块内的信标，为商店/抽奖/区域门生成悬浮全息标签。 */
    public static void spawnHolograms() {
        clearHolograms();
        Location center = Zombiedaygame.respawnloc;
        if (center == null || center.getWorld() == null) return;
        World world = center.getWorld();
        int centerChunkX = center.getBlockX() >> 4;
        int centerChunkZ = center.getBlockZ() >> 4;
        int chunkRadius = 5; // 覆盖约 160x160 区域

        for (int cx = centerChunkX - chunkRadius; cx <= centerChunkX + chunkRadius; cx++) {
            for (int cz = centerChunkZ - chunkRadius; cz <= centerChunkZ + chunkRadius; cz++) {
                if (!world.isChunkLoaded(cx, cz)) continue;
                Chunk chunk = world.getChunkAt(cx, cz);
                for (BlockState state : chunk.getTileEntities()) {
                    if (!(state instanceof Beacon)) continue;
                    Block beaconBlock = state.getBlock();
                    Material below = beaconBlock.getRelative(BlockFace.DOWN).getType();
                    String label = resolveBeaconLabel(below);
                    if (label == null) continue;
                    if (below == Material.COBBLESTONE_WALL) {
                        // 区域门在信标下面一格，使用透视 TextDisplay 显示在门高度，避免被墙遮挡
                        Location areaHoloLoc = beaconBlock.getLocation().add(0.5, -0.35, 0.5);
                        TextDisplay display = spawnText(world, areaHoloLoc, formatAreaLabel(), true);
                        areaHolograms.add(new AreaHolo(beaconBlock.getLocation(), display));
                    } else {
                        Location holoLoc = beaconBlock.getLocation().add(0.5, 1.55, 0.5);
                        holograms.add(spawnText(world, holoLoc, label, false));
                    }
                }
            }
        }
    }

    /** 更新所有未解锁区域门全息标签的当前价格。 */
    public static void updateAreaHolograms() {
        String text = formatAreaLabel();
        Iterator<AreaHolo> it = areaHolograms.iterator();
        while (it.hasNext()) {
            AreaHolo area = it.next();
            if (area.display == null || !area.display.isValid()) {
                it.remove();
                continue;
            }
            area.display.text(miniMessage.deserialize(text));
        }
    }

    /** 解锁某扇区域门后移除对应的全息标签并刷新其他门的价格。 */
    public static void removeAreaHologramNear(Location wallBlockLoc) {
        Iterator<AreaHolo> it = areaHolograms.iterator();
        while (it.hasNext()) {
            AreaHolo area = it.next();
            if (area.beaconLoc.getWorld() == wallBlockLoc.getWorld()
                    && area.beaconLoc.distanceSquared(wallBlockLoc) <= 9.0) {
                if (area.display != null && area.display.isValid()) {
                    area.display.remove();
                }
                it.remove();
            }
        }
        updateAreaHolograms();
    }

    public static void clearHolograms() {
        for (TextDisplay d : holograms) {
            if (d != null && d.isValid()) {
                d.remove();
            }
        }
        holograms.clear();
        for (AreaHolo area : areaHolograms) {
            if (area.display != null && area.display.isValid()) {
                area.display.remove();
            }
        }
        areaHolograms.clear();
    }

    public static boolean isHologram(Entity entity) {
        return entity instanceof TextDisplay td && (holograms.contains(td)
                || areaHolograms.stream().anyMatch(a -> a.display == td));
    }

    private static String resolveBeaconLabel(Material below) {
        return switch (below) {
            case COPPER_BLOCK -> "<#ffaa33><b>枪械弹药贩卖机</b></#ffaa33>\n<gray>右键打开</gray>";
            case IRON_BLOCK -> "<#55ddff><b>药水补给贩卖机</b></#55ddff>\n<gray>右键打开</gray>";
            case HAY_BLOCK -> "<#ffd84d><b>食物补给贩卖机</b></#ffd84d>\n<gray>右键打开</gray>";
            case WHITE_WOOL -> "<#e6f2ff><b>护甲装备贩卖机</b></#e6f2ff>\n<gray>右键打开</gray>";
            case EMERALD_BLOCK -> "<#55ff88><b>属性强化贩卖机</b></#55ff88>\n<gray>每项 64 货币</gray>";
            case REDSTONE_BLOCK -> "<#ff6644><b>战术道具贩卖机</b></#ff6644>\n<gray>火堆/地雷/炮台</gray>";
            case LODESTONE -> "<#d1ffef><b>神秘抽奖箱</b></#d1ffef>\n<gray>手持 64 货币抽奖</gray>";
            case COBBLESTONE_WALL -> formatAreaLabel();
            default -> null;
        };
    }

    private static String formatAreaLabel() {
        return "<#55ff55><b>解锁新区域</b></#55ff55>\n<yellow>需要 " + Zombiedaygame.getNextAreaCost() + " 货币</yellow>";
    }

    private static TextDisplay spawnText(World world, Location loc, String miniMsgText, boolean seeThrough) {
        TextDisplay display = (TextDisplay) world.spawnEntity(loc, EntityType.TEXT_DISPLAY);
        display.text(miniMessage.deserialize(miniMsgText));
        display.setBillboard(Display.Billboard.CENTER);
        display.setSeeThrough(seeThrough);
        display.setShadowed(true);
        display.setBackgroundColor(Color.fromARGB(130, 0, 0, 0));
        display.setViewRange(0.75f);
        display.setPersistent(false);
        return display;
    }

    private record AreaHolo(Location beaconLoc, TextDisplay display) {}
}
