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

import java.util.ArrayList;
import java.util.List;

/** 大厅地图投票菜单（54 格分页展示全部已启用地图 + 本局时长快捷调整）。 */
public final class MapVoteGui {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    public static final int PAGE_SIZE = 36;
    public static final int SLOT_PREV = 36;
    public static final int SLOT_PAGE_INFO = 40;
    public static final int SLOT_NEXT = 44;
    public static final int SLOT_NORMAL_TIME = 48;
    public static final int SLOT_DOUBLE_TIME = 49;
    public static final int SLOT_OVERTIME = 50;
    public static final int SLOT_CLOSE = 53;

    public static final class VoteHolder implements InventoryHolder {
        private final List<String> mapIds;
        private int page;

        public VoteHolder(List<String> mapIds, int page) {
            this.mapIds = mapIds;
            this.page = page;
        }

        public List<String> mapIds() { return mapIds; }
        public int page() { return page; }
        public void setPage(int page) { this.page = Math.max(0, page); }

        @Override
        public Inventory getInventory() { return null; }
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
        VoteHolder holder = new VoteHolder(ids, 0);
        Inventory inv = Bukkit.createInventory(holder, 54,
                MM.deserialize("<gold><bold>选择对战地图与时长</bold></gold>"));
        renderInto(inv, holder, player, selector, arena);
        player.openInventory(inv);
    }

    public static void renderInto(Inventory inv, VoteHolder holder, Player player,
                                  MapSelector selector, ClashArena arena) {
        inv.clear();
        List<MapTemplate> candidates = selector.candidates();
        int totalPages = Math.max(1, (int) Math.ceil((double) candidates.size() / PAGE_SIZE));
        holder.setPage(Math.clamp(holder.page(), 0, totalPages - 1));

        String myVote = selector.playerVote(player.getUniqueId());
        int start = holder.page() * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int idx = start + i;
            if (idx >= candidates.size()) break;
            MapTemplate map = candidates.get(idx);
            ItemStack item = new ItemStack(map.icon());
            boolean voted = myVote != null && myVote.equalsIgnoreCase(map.id());
            item.setData(DataComponentTypes.ITEM_NAME,
                    MM.deserialize(map.displayName()).decoration(TextDecoration.ITALIC, false));
            item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, voted);
            List<Component> lore = List.of(
                    noItalic("<gray>地图 ID: <white>" + map.id() + "</white></gray>"),
                    noItalic("<gray>适用人数: <white>" + map.matchmaking().minPlayers() + " ~ " + map.matchmaking().maxPlayers() + "</white></gray>"),
                    noItalic("<gray>桥梁数量: <white>" + map.bridges().size() + "</white> | 塔数/队: <white>" + map.team(com.mlc.mlcgames.clash.state.TeamSide.RED).towers().size() + "</white></gray>"),
                    noItalic("<gray>回费倍率: <aqua>" + map.modifiers().elixirMultiplier() + "x</aqua> | 跳河: " + (map.modifiers().allowRiverJump() ? "<green>允许</green>" : "<red>禁止</red>") + "</gray>"),
                    noItalic("<yellow>当前票数: <white>" + selector.voteCount(map.id()) + "</white></yellow>"),
                    Component.empty(),
                    noItalic(voted ? "<green>[✔ 你已投给该地图]</green>" : "<aqua>[点击投票]</aqua>")
            );
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
            inv.setItem(i, item);
        }

        // 第 5~6 行底色与控制栏
        ItemStack bg = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        bg.setData(DataComponentTypes.ITEM_NAME, noItalic("<dark_gray> </dark_gray>"));
        for (int s = 36; s < 54; s++) inv.setItem(s, bg);

        if (holder.page() > 0) {
            ItemStack prev = new ItemStack(Material.ARROW);
            prev.setData(DataComponentTypes.ITEM_NAME, noItalic("<yellow>上一页</yellow>"));
            inv.setItem(SLOT_PREV, prev);
        }
        ItemStack pageInfo = new ItemStack(Material.PAPER);
        pageInfo.setData(DataComponentTypes.ITEM_NAME,
                noItalic("<aqua>已启用地图 <white>" + candidates.size() + "</white> 张 <gray>(" + (holder.page() + 1) + "/" + totalPages + ")</gray></aqua>"));
        inv.setItem(SLOT_PAGE_INFO, pageInfo);
        if (holder.page() + 1 < totalPages) {
            ItemStack next = new ItemStack(Material.ARROW);
            next.setData(DataComponentTypes.ITEM_NAME, noItalic("<yellow>下一页</yellow>"));
            inv.setItem(SLOT_NEXT, next);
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

        ItemStack close = new ItemStack(Material.BARRIER);
        close.setData(DataComponentTypes.ITEM_NAME, noItalic("<red>关闭菜单</red>"));
        inv.setItem(SLOT_CLOSE, close);
    }

    public static String mapIdAtSlot(VoteHolder holder, int slot) {
        if (slot < 0 || slot >= PAGE_SIZE) return null;
        int idx = holder.page() * PAGE_SIZE + slot;
        if (idx < 0 || idx >= holder.mapIds().size()) return null;
        return holder.mapIds().get(idx);
    }

    private static ItemStack timeItem(Material mat, String name, int seconds, int totalSeconds, String rangeHint) {
        ItemStack item = new ItemStack(mat);
        item.setData(DataComponentTypes.ITEM_NAME, noItalic(name));
        List<Component> lore = new ArrayList<>();
        lore.add(noItalic("<gray>当前时长: <white>" + formatSec(seconds) + "</white></gray>"));
        lore.add(noItalic("<gray>整局最长: <yellow>" + formatSec(totalSeconds) + "</yellow></gray>"));
        lore.add(noItalic("<dark_gray>范围: " + rangeHint + "</dark_gray>"));
        lore.add(Component.empty());
        lore.add(noItalic("<aqua>左键 -30s | 右键 +30s</aqua>"));
        lore.add(noItalic("<gold>Shift+左键 -60s | Shift+右键 +60s</gold>"));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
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
}
