package com.mlc.mlcgames.clash.map;

import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 游戏内地图选区魔杖：左键 pos1、右键 pos2，ActionBar 实时显示尺寸与相对偏移。 */
public final class MapEditorWand {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final NamespacedKey wandKey;
    private final Map<UUID, Location> pos1 = new ConcurrentHashMap<>();
    private final Map<UUID, Location> pos2 = new ConcurrentHashMap<>();
    private final Map<UUID, String> activeMap = new ConcurrentHashMap<>();

    public MapEditorWand(JavaPlugin plugin) {
        this.wandKey = new NamespacedKey(plugin, "clash_map_wand");
    }

    public ItemStack createWand() {
        ItemStack item = new ItemStack(Material.GOLDEN_AXE);
        item.setData(DataComponentTypes.ITEM_NAME, MM.deserialize("<gold><bold>Clash 建图选区魔杖</bold></gold>"));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                MM.deserialize("<gray>左键方块设定 <yellow>pos1</yellow></gray>"),
                MM.deserialize("<gray>右键方块设定 <yellow>pos2</yellow></gray>"),
                MM.deserialize("<gray>配合 <aqua>/clash map ...</aqua> 录入拓扑</gray>")
        )));
        item.editMeta(meta -> meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1));
        return item;
    }

    public boolean isWand(ItemStack item) {
        if (item == null || item.getType() != Material.GOLDEN_AXE || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    public void setActiveMap(UUID playerId, String mapId) {
        if (mapId == null) activeMap.remove(playerId);
        else activeMap.put(playerId, mapId);
    }

    public String getActiveMap(UUID playerId) {
        return activeMap.get(playerId);
    }

    public void setPos1(Player player, Location loc, MapRegistry registry) {
        pos1.put(player.getUniqueId(), loc.toBlockLocation());
        sendStatus(player, "pos1", loc, registry);
    }

    public void setPos2(Player player, Location loc, MapRegistry registry) {
        pos2.put(player.getUniqueId(), loc.toBlockLocation());
        sendStatus(player, "pos2", loc, registry);
    }

    private void sendStatus(Player player, String label, Location loc, MapRegistry registry) {
        Location a = pos1.get(player.getUniqueId());
        Location b = pos2.get(player.getUniqueId());
        String mapId = activeMap.get(player.getUniqueId());
        MapTemplate map = mapId != null ? registry.get(mapId) : null;
        String relText = "";
        if (map != null) {
            RelPos rel = RelPos.fromWorld(loc.toBlockLocation(), map.origin());
            relText = String.format(" <gray>(相对 %s: %.0f, %.0f, %.0f)</gray>", map.id(), rel.x(), rel.y(), rel.z());
        }
        String sizeText = "";
        if (a != null && b != null && a.getWorld() == b.getWorld()) {
            int sx = Math.abs(a.getBlockX() - b.getBlockX()) + 1;
            int sy = Math.abs(a.getBlockY() - b.getBlockY()) + 1;
            int sz = Math.abs(a.getBlockZ() - b.getBlockZ()) + 1;
            sizeText = String.format(" <aqua>[%d×%d×%d]</aqua>", sx, sy, sz);
        }
        player.sendActionBar(MM.deserialize(
                String.format("<green>%s</green> <white>%d, %d, %d</white>%s%s",
                        label, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), relText, sizeText)
        ));
    }

    public boolean hasSelection(Player player) {
        Location a = pos1.get(player.getUniqueId());
        Location b = pos2.get(player.getUniqueId());
        return a != null && b != null && a.getWorld() == b.getWorld();
    }

    /** 返回世界绝对连续区间 [minBlock, maxBlock + 1.0]，适合自动计算奇/偶数格精确几何中心。 */
    public Box3D requireWorldSelectionBox3D(Player player) {
        Location a = pos1.get(player.getUniqueId());
        Location b = pos2.get(player.getUniqueId());
        if (a == null || b == null || a.getWorld() != b.getWorld()) {
            throw new IllegalStateException("请先用 /clash map wand 在同一世界内选择 pos1 与 pos2。");
        }
        return new Box3D(
                Math.min(a.getBlockX(), b.getBlockX()),
                Math.min(a.getBlockY(), b.getBlockY()),
                Math.min(a.getBlockZ(), b.getBlockZ()),
                Math.max(a.getBlockX(), b.getBlockX()) + 1.0,
                Math.max(a.getBlockY(), b.getBlockY()) + 1.0,
                Math.max(a.getBlockZ(), b.getBlockZ()) + 1.0
        );
    }

    public Box3D requireSelectionBox3D(Player player, RelPos origin) {
        Box3D w = requireWorldSelectionBox3D(player);
        return new Box3D(
                w.minX() - origin.x(), w.minY() - origin.y(), w.minZ() - origin.z(),
                w.maxX() - origin.x(), w.maxY() - origin.y(), w.maxZ() - origin.z()
        );
    }

    public Box2D requireSelectionBox2D(Player player, RelPos origin) {
        return requireSelectionBox3D(player, origin).toBox2D();
    }
}
