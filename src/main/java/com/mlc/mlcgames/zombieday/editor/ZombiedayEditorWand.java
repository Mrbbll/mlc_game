package com.mlc.mlcgames.zombieday.editor;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.mlc.mlcgames.Mlcgames.instance;

/** 僵尸末日选点魔杖（沿用 Clash 选区魔杖交互）：左键 pos1 / 右键 pos2 / Shift+左键直接写入当前目标。 */
public final class ZombiedayEditorWand {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final NamespacedKey WAND_KEY = new NamespacedKey(instance, "zombieday_editor_wand");

    public enum PointTarget {
        LOBBY("lobby", "大厅回传点"),
        PREPARE("prepare", "准备大厅"),
        RESPAWN("respawn", "玩家出生点"),
        ZOMBIE1("zombie1", "僵尸刷怪点 1"),
        ZOMBIE2("zombie2", "僵尸刷怪点 2"),
        AREA1("area1", "区域门 1"),
        AREA2("area2", "区域门 2"),
        AREA3("area3", "区域门 3"),
        AREA4("area4", "区域门 4"),
        ADD_SKY("addsky", "新增空中刷怪点");

        private final String key;
        private final String display;

        PointTarget(String key, String display) {
            this.key = key;
            this.display = display;
        }

        public String key() { return key; }
        public String display() { return display; }

        public PointTarget next() {
            PointTarget[] all = values();
            return all[(ordinal() + 1) % all.length];
        }

        public static PointTarget fromKey(String key) {
            if (key == null) return null;
            for (PointTarget t : values()) {
                if (t.key.equalsIgnoreCase(key)) return t;
            }
            return null;
        }
    }

    private static final Map<UUID, Location> POS1 = new ConcurrentHashMap<>();
    private static final Map<UUID, Location> POS2 = new ConcurrentHashMap<>();
    private static final Map<UUID, PointTarget> TARGETS = new ConcurrentHashMap<>();

    private ZombiedayEditorWand() {}

    public static ItemStack createWand() {
        ItemStack item = new ItemStack(Material.GOLDEN_AXE);
        item.setData(DataComponentTypes.ITEM_NAME, MM.deserialize("<gold><bold>僵尸末日选点魔杖</bold></gold>"));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                MM.deserialize("<gray>左键方块设定 <yellow>pos1</yellow></gray>"),
                MM.deserialize("<gray>右键方块设定 <yellow>pos2</yellow></gray>"),
                MM.deserialize("<gray>Shift+左键 <green>直接写入当前绑定目标</green></gray>"),
                MM.deserialize("<gray>配合 <aqua>/zombieday config</aqua> 可视化配置</gray>")
        )));
        item.editMeta(meta -> meta.getPersistentDataContainer().set(WAND_KEY, PersistentDataType.BYTE, (byte) 1));
        return item;
    }

    public static boolean isWand(ItemStack item) {
        if (item == null || item.getType() != Material.GOLDEN_AXE || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(WAND_KEY, PersistentDataType.BYTE);
    }

    public static PointTarget getTarget(UUID playerId) {
        return TARGETS.getOrDefault(playerId, PointTarget.RESPAWN);
    }

    public static void setTarget(UUID playerId, PointTarget target) {
        TARGETS.put(playerId, target != null ? target : PointTarget.RESPAWN);
    }

    public static Location getPos1(Player player) {
        return POS1.get(player.getUniqueId());
    }

    public static Location getPos2(Player player) {
        return POS2.get(player.getUniqueId());
    }

    public static void setPos1(Player player, Location loc) {
        POS1.put(player.getUniqueId(), loc.toBlockLocation());
        sendStatus(player, "pos1", loc);
    }

    public static void setPos2(Player player, Location loc) {
        POS2.put(player.getUniqueId(), loc.toBlockLocation());
        sendStatus(player, "pos2", loc);
    }

    private static void sendStatus(Player player, String label, Location loc) {
        Location a = POS1.get(player.getUniqueId());
        Location b = POS2.get(player.getUniqueId());
        String sizeText = "";
        if (a != null && b != null && a.getWorld() == b.getWorld()) {
            int sx = Math.abs(a.getBlockX() - b.getBlockX()) + 1;
            int sy = Math.abs(a.getBlockY() - b.getBlockY()) + 1;
            int sz = Math.abs(a.getBlockZ() - b.getBlockZ()) + 1;
            sizeText = String.format(" <aqua>[%d×%d×%d]</aqua>", sx, sy, sz);
        }
        PointTarget target = getTarget(player.getUniqueId());
        player.sendActionBar(MM.deserialize(
                String.format("<green>%s</green> <white>%d, %d, %d</white>%s <gray>| 目标: <yellow>%s</yellow></gray>",
                        label, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), sizeText, target.display())
        ));
    }
}
