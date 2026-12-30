package com.mlc.mlcgames.clash.map;

import com.mlc.mlcgames.clash.arena.ClashArena;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 大厅地图投票菜单（展示最多 3 张按人数筛选的候选地图 + 本局时长快捷调整）。 */
public final class MapVoteGui {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final int[] SLOTS = {11, 13, 15};
    public static final int SLOT_NORMAL_TIME = 21;
    public static final int SLOT_DOUBLE_TIME = 22;
    public static final int SLOT_OVERTIME = 23;

    public record VoteHolder(List<String> mapIds) implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private MapVoteGui() {}

    public static void open(Player player, ClashArena arena) {
        MapSelector selector = arena.mapSelector();
        List<MapTemplate> candidates = selector.candidates();
        if (candidates.isEmpty()) {
            player.sendMessage(MM.deserialize("<yellow>当前没有可供投票的启用地图。</yellow>"));
            return;
        }
        List<String> ids = candidates.stream().map(MapTemplate::id).toList();
        Inventory inv = Bukkit.createInventory(new VoteHolder(ids), 27, MM.deserialize("<gold><bold>选择对战地图与时长</bold></gold>"));
        renderInto(inv, player, selector, arena);
        player.openInventory(inv);
    }

    public static void renderInto(Inventory inv, Player player, MapSelector selector, ClashArena arena) {
        inv.clear();
        ItemStack bg = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        bg.setData(DataComponentTypes.ITEM_NAME, noItalic("<dark_gray> </dark_gray>"));
        for (int s = 0; s < inv.getSize(); s++) inv.setItem(s, bg);

        List<MapTemplate> candidates = selector.candidates();
        String myVote = selector.playerVote(player.getUniqueId());

        for (int i = 0; i < Math.min(candidates.size(), SLOTS.length); i++) {
            MapTemplate map = candidates.get(i);
            ItemStack item = new ItemStack(map.icon());
            boolean voted = myVote != null && myVote.equalsIgnoreCase(map.id());
            item.setData(DataComponentTypes.ITEM_NAME, MM.deserialize(map.displayName()).decoration(TextDecoration.ITALIC, false));
            item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, voted);
            List<Component> lore = List.of(
                    noItalic("<gray>适用人数: <white>" + map.matchmaking().minPlayers() + " ~ " + map.matchmaking().maxPlayers() + "</white></gray>"),
                    noItalic("<gray>桥梁数量: <white>" + map.bridges().size() + "</white> | 塔数/队: <white>" + map.team(com.mlc.mlcgames.clash.state.TeamSide.RED).towers().size() + "</white></gray>"),
                    noItalic("<gray>回费倍率: <aqua>" + map.modifiers().elixirMultiplier() + "x</aqua> | 跳河: " + (map.modifiers().allowRiverJump() ? "<green>允许</green>" : "<red>禁止</red>") + "</gray>"),
                    noItalic("<yellow>当前票数: <white>" + selector.voteCount(map.id()) + "</white></yellow>"),
                    Component.empty(),
                    noItalic(voted ? "<green>[✔ 你已投给该地图]</green>" : "<aqua>[点击投票]</aqua>")
            );
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
            inv.setItem(SLOTS[i], item);
        }

        if (arena != null) {
            int total = arena.normalSeconds() + arena.doubleElixirSeconds() + arena.overtimeSeconds();
            inv.setItem(SLOT_NORMAL_TIME, timeItem(Material.CLOCK, "<aqua><bold>常规时间 (1x)</bold></aqua>",
                    arena.normalSeconds(), total, "30s ~ 600s"));
            inv.setItem(SLOT_DOUBLE_TIME, timeItem(Material.GOLD_INGOT, "<gold><bold>双倍时间 (2x)</bold></gold>",
                    arena.doubleElixirSeconds(), total, "30s ~ 300s"));
            inv.setItem(SLOT_OVERTIME, timeItem(Material.NETHER_STAR, "<red><bold>加时时间 (突然死亡)</bold></red>",
                    arena.overtimeSeconds(), total, "0s ~ 300s"));
        }
    }

    private static ItemStack timeItem(Material mat, String name, int seconds, int totalSeconds, String rangeHint) {
        ItemStack item = new ItemStack(mat);
        item.setData(DataComponentTypes.ITEM_NAME, noItalic(name));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                noItalic("<gray>当前时长: <white>" + formatSec(seconds) + "</white></gray>"),
                noItalic("<gray>整局最长: <yellow>" + formatSec(totalSeconds) + "</yellow></gray>"),
                noItalic("<dark_gray>范围: " + rangeHint + "</dark_gray>"),
                Component.empty(),
                noItalic("<aqua>左键 -30s | 右键 +30s</aqua>"),
                noItalic("<gold>Shift+左键 -60s | Shift+右键 +60s</gold>")
        )));
        return item;
    }

    private static String formatSec(int sec) {
        int m = sec / 60;
        int s = sec % 60;
        return m > 0 ? (s == 0 ? m + "分" : m + "分" + s + "秒") : (s + "秒");
    }

    private static Component noItalic(String mini) {
        return MM.deserialize(mini).decoration(TextDecoration.ITALIC, false);
    }

    public static String mapIdAtSlot(VoteHolder holder, int slot) {
        for (int i = 0; i < SLOTS.length && i < holder.mapIds().size(); i++) {
            if (SLOTS[i] == slot) return holder.mapIds().get(i);
        }
        return null;
    }
}
