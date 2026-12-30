package com.mlc.mlcgames.clash.deck;

import com.mlc.mlcgames.clash.card.CardDefinition;
import com.mlc.mlcgames.clash.card.CardEnums.CardCategory;
import com.mlc.mlcgames.clash.card.CardLoreRenderer;
import com.mlc.mlcgames.clash.card.CardLoreRenderer.RenderMode;
import com.mlc.mlcgames.clash.card.CardRegistry;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 54 格 6 行分页 + 分类自选配卡菜单（全原版 Material 图标）。
 * - 第 1~4 行 (0~35): 当前页卡池
 * - 第 5 行 (36~44): 上一页 / 筛选 / 统计 / 随机 / 重置 / 下一页
 * - 第 6 行 (45~53): 已选 8 卡槽位 + 保存并关闭
 */
public final class DeckBuilderGui {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final int PAGE_SIZE = 36;
    private static final int SLOT_PREV = 36;
    private static final int SLOT_FILTER = 38;
    private static final int SLOT_STATS = 39;
    private static final int SLOT_RANDOM = 41;
    private static final int SLOT_RESET = 42;
    private static final int SLOT_NEXT = 44;
    private static final int SLOT_SAVE = 53;

    public static final class DeckHolder implements InventoryHolder {
        private final List<String> selected;
        private int page;
        private CardCategory filter; // null = 全部

        public DeckHolder(List<String> initial) {
            this.selected = new ArrayList<>(initial);
            this.page = 0;
            this.filter = null;
        }

        public List<String> selected() { return selected; }
        public int page() { return page; }
        public void setPage(int page) { this.page = page; }
        public CardCategory filter() { return filter; }
        public void cycleFilter() {
            this.filter = switch (filter) {
                case null -> CardCategory.UNIT;
                case UNIT -> CardCategory.BUILDING;
                case BUILDING -> CardCategory.SPELL;
                case SPELL -> null;
            };
            this.page = 0;
        }

        @Override
        public Inventory getInventory() { return null; }
    }

    private final CardRegistry registry;
    private final CardLoreRenderer loreRenderer;
    private final DeckStorage storage;
    private CardEditGui cardEditGui;

    public DeckBuilderGui(CardRegistry registry, CardLoreRenderer loreRenderer, DeckStorage storage) {
        this.registry = registry;
        this.loreRenderer = loreRenderer;
        this.storage = storage;
    }

    public void setCardEditGui(CardEditGui cardEditGui) {
        this.cardEditGui = cardEditGui;
    }

    public void open(Player player) {
        DeckHolder holder = new DeckHolder(storage.getDeck(player.getUniqueId()));
        Inventory inv = Bukkit.createInventory(holder, 54,
                MM.deserialize("<gold><bold>Clash 卡组编辑器</bold></gold> <gray>(8卡)</gray>"));
        render(inv, holder);
        player.openInventory(inv);
    }

    public void render(Inventory inv, DeckHolder holder) {
        inv.clear();
        List<CardDefinition> pool = registry.filtered(holder.filter());
        int totalPages = Math.max(1, (int) Math.ceil((double) pool.size() / PAGE_SIZE));
        holder.setPage(Math.clamp(holder.page(), 0, totalPages - 1));

        int start = holder.page() * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int idx = start + i;
            if (idx >= pool.size()) break;
            CardDefinition card = pool.get(idx);
            boolean sel = holder.selected().contains(card.id());
            inv.setItem(i, loreRenderer.render(card, sel ? RenderMode.MENU_SELECTED : RenderMode.MENU_UNSELECTED));
        }

        // 第 5 行分隔装饰
        ItemStack filler = named(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray> </dark_gray>", List.of());
        for (int s = 36; s <= 44; s++) inv.setItem(s, filler);

        if (holder.page() > 0) {
            inv.setItem(SLOT_PREV, named(Material.ARROW, "<yellow>上一页</yellow>",
                    List.of("<gray>当前第 " + (holder.page() + 1) + " / " + totalPages + " 页</gray>")));
        }
        String filterName = holder.filter() == null ? "全部" : holder.filter().label();
        inv.setItem(SLOT_FILTER, named(Material.HOPPER, "<aqua>分类筛选: <white>" + filterName + "</white></aqua>",
                List.of("<gray>点击切换: 全部 / 部队 / 建筑 / 法术</gray>")));

        double avg = averageCost(holder.selected());
        inv.setItem(SLOT_STATS, named(Material.EXPERIENCE_BOTTLE, "<gold>卡组统计</gold>",
                List.of(
                        "<gray>已选: <white>" + holder.selected().size() + " / 8</white></gray>",
                        String.format(Locale.ROOT, "<gray>平均费用: <aqua>%.2f 费</aqua></gray>", avg)
                )));

        inv.setItem(SLOT_RANDOM, named(Material.ENDER_EYE, "<light_purple>随机均衡配卡</light_purple>",
                List.of("<gray>自动生成 5 部队 + 1 建筑 + 2 法术</gray>")));
        inv.setItem(SLOT_RESET, named(Material.BARRIER, "<red>重置默认卡组</red>",
                List.of("<gray>恢复为系统推荐 8 张卡</gray>")));

        if (holder.page() + 1 < totalPages) {
            inv.setItem(SLOT_NEXT, named(Material.ARROW, "<yellow>下一页</yellow>",
                    List.of("<gray>当前第 " + (holder.page() + 1) + " / " + totalPages + " 页</gray>")));
        }

        // 第 6 行已选 8 卡槽位
        for (int i = 0; i < 8; i++) {
            if (i < holder.selected().size()) {
                CardDefinition card = registry.get(holder.selected().get(i));
                if (card != null) {
                    inv.setItem(45 + i, loreRenderer.render(card, RenderMode.MENU_SELECTED));
                    continue;
                }
            }
            inv.setItem(45 + i, named(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<gray>空槽位 " + (i + 1) + "</gray>", List.of()));
        }

        boolean full = holder.selected().size() == 8;
        inv.setItem(SLOT_SAVE, full
                ? named(Material.LIME_DYE, "<green><bold>保存并关闭</bold></green>", List.of("<gray>修改在下一局生效</gray>"))
                : named(Material.RED_DYE, "<red><bold>尚未选满 8 张</bold></red>",
                List.of("<gray>当前 " + holder.selected().size() + " / 8，请补满后再保存</gray>")));
    }

    public void handleClick(Player player, Inventory inv, DeckHolder holder, int slot, ClickType click) {
        if (slot >= 0 && slot < PAGE_SIZE) {
            ItemStack clicked = inv.getItem(slot);
            String cardId = loreRenderer.readCardId(clicked);
            if (cardId == null) return;
            // 仅管理员 Shift+左键可进入隐藏数值编辑界面（Lore 默认不提示）
            if (click == ClickType.SHIFT_LEFT && cardEditGui != null
                    && player.hasPermission("mlcgames.clash.admin")) {
                cardEditGui.open(player, cardId);
                return;
            }
            if (holder.selected().contains(cardId)) {
                holder.selected().remove(cardId);
            } else if (holder.selected().size() < 8) {
                holder.selected().add(cardId);
            } else {
                player.sendMessage(MM.deserialize("<yellow>已选满 8 张卡，请先移出一张再添加。</yellow>"));
                return;
            }
            render(inv, holder);
            return;
        }
        if (slot >= 45 && slot <= 52) {
            int idx = slot - 45;
            if (idx < holder.selected().size()) {
                if (click == ClickType.SHIFT_LEFT && cardEditGui != null
                        && player.hasPermission("mlcgames.clash.admin")) {
                    cardEditGui.open(player, holder.selected().get(idx));
                    return;
                }
                holder.selected().remove(idx);
                render(inv, holder);
            }
            return;
        }
        switch (slot) {
            case SLOT_PREV -> {
                if (holder.page() > 0) {
                    holder.setPage(holder.page() - 1);
                    render(inv, holder);
                }
            }
            case SLOT_NEXT -> {
                holder.setPage(holder.page() + 1);
                render(inv, holder);
            }
            case SLOT_FILTER -> {
                holder.cycleFilter();
                render(inv, holder);
            }
            case SLOT_RANDOM -> {
                holder.selected().clear();
                holder.selected().addAll(DefaultDeckProvider.randomBalancedDeck(registry));
                render(inv, holder);
            }
            case SLOT_RESET -> {
                holder.selected().clear();
                holder.selected().addAll(DefaultDeckProvider.defaultDeck(registry));
                render(inv, holder);
            }
            case SLOT_SAVE -> {
                if (holder.selected().size() != 8) {
                    player.sendMessage(MM.deserialize("<red>必须选满 8 张卡牌才能保存。</red>"));
                    return;
                }
                storage.saveDeck(player.getUniqueId(), holder.selected());
                player.closeInventory();
                player.sendMessage(MM.deserialize("<green>卡组已保存！若正在对局中，新卡组将在下一局生效。</green>"));
            }
            default -> {}
        }
    }

    private double averageCost(List<String> ids) {
        if (ids.isEmpty()) return 0.0;
        int sum = 0;
        int count = 0;
        for (String id : ids) {
            CardDefinition c = registry.get(id);
            if (c != null) { sum += c.cost(); count++; }
        }
        return count == 0 ? 0.0 : (double) sum / count;
    }

    private static ItemStack named(Material mat, String miniName, List<String> loreLines) {
        ItemStack item = new ItemStack(mat);
        item.setData(DataComponentTypes.ITEM_NAME, MM.deserialize(miniName).decoration(TextDecoration.ITALIC, false));
        if (!loreLines.isEmpty()) {
            List<Component> lore = new ArrayList<>(loreLines.size());
            for (String s : loreLines) lore.add(MM.deserialize(s).decoration(TextDecoration.ITALIC, false));
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        }
        return item;
    }
}
