package com.mlc.mlcgames.sandgame.menus;

import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import com.mlc.mlcgames.sandgame.items.shopmenuitem;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.mlc.mlcgames.Mlcgames.miniMessage;

/**
 * 沙子游戏商店菜单：
 * 按玩家打开独立视图，动态显示余额、沙库状态、买得起/买不起状态与分类指引。
 */
public class ShopMenu {

    public static final int SLOT_INFO = 4;
    public static final int SLOT_CLOSE = 49;

    // 保留静态引用兼容旧代码
    public static Inventory shop_menu;

    public static class ShopMenuHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }

    public static void init() {
        ShopMenuHolder holder = new ShopMenuHolder();
        shop_menu = Bukkit.createInventory(holder, 54, miniMessage.deserialize("<dark_gray><b>沙子游戏 · 战术商店"));
        holder.setInventory(shop_menu);
        render(shop_menu, 0, 0);
    }

    public static void open(Player player) {
        int balance = Sandgame.stats.getMoney(player.getUniqueId());
        int teamId = Sandgame.getTeamId(player);
        ShopMenuHolder holder = new ShopMenuHolder();
        Inventory inv = Bukkit.createInventory(holder, 54,
                miniMessage.deserialize("<dark_gray><b>战术商店 <dark_gray>| <gold>金币: <yellow>" + balance));
        holder.setInventory(inv);
        render(inv, balance, teamId);
        player.openInventory(inv);
    }

    public static void refreshFor(Player player, Inventory inv) {
        if (!(inv.getHolder() instanceof ShopMenuHolder)) {
            return;
        }
        render(inv, Sandgame.stats.getMoney(player.getUniqueId()), Sandgame.getTeamId(player));
    }

    public static void render(Inventory inv, int balance, int teamId) {
        ItemStack bg = pane(Material.GRAY_STAINED_GLASS_PANE, " ");
        ItemStack accent = pane(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) {
            boolean border = i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8;
            inv.setItem(i, border ? accent : bg);
        }

        // 顶部信息格
        ItemStack info = new ItemStack(Material.EMERALD);
        info.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><gold>我的商店信息"));
            List<Component> lore = new ArrayList<>();
            lore.add(miniMessage.deserialize("<!i><gray>当前金币：<yellow><b>" + balance));
            if (teamId == 1 || teamId == 2) {
                lore.add(miniMessage.deserialize("<!i><gray>所属队伍：" + Sandgame.teamDisplayName(teamId)));
                lore.add(miniMessage.deserialize("<!i><gray>己方沙子：<white><b>" + Sandgame.getTeamSandCount(teamId)));
            }
            lore.add(Component.empty());
            lore.add(miniMessage.deserialize("<!i><gray>左键：购买 1 份"));
            lore.add(miniMessage.deserialize("<!i><dark_gray>Shift + 左键：可连购商品一次买 4 份"));
            meta.lore(lore);
        });
        inv.setItem(SLOT_INFO, info);

        // 左侧分类图标
        inv.setItem(9, icon(Material.IRON_SWORD, "<gold><b>近战/远程武器", "剑、击退棒、弓与速射强弩"));
        inv.setItem(18, icon(Material.IRON_CHESTPLATE, "<aqua><b>防具与弹药", "精铁套装与箭矢（头盔保留队色）"));
        inv.setItem(27, icon(Material.POTION, "<#ff88cc><b>补给与药水", "食物、金苹果、增益药水与珍珠"));
        inv.setItem(36, icon(Material.OBSIDIAN, "<dark_purple><b>战术设备", "生成器、防御塔、插件、炸弹与蜘蛛网"));

        for (shopmenuitem.ShopEntry entry : shopmenuitem.entries) {
            inv.setItem(entry.slot(), buildDisplayItem(entry, balance, teamId));
        }

        ItemStack close = new ItemStack(Material.BARRIER);
        close.editMeta(meta -> meta.displayName(miniMessage.deserialize("<!i><b><red>关闭商店")));
        inv.setItem(SLOT_CLOSE, close);
    }

    private static ItemStack buildDisplayItem(shopmenuitem.ShopEntry entry, int balance, int teamId) {
        boolean scales = Sandgame.isEscalatingItem(entry.id()) && Sandgame.config.devicePriceStepPercent > 0.0;
        int bought = scales ? Sandgame.getTeamPurchaseCount(teamId, entry.id()) : 0;
        int price = Sandgame.effectivePrice(teamId, entry);
        boolean affordable = SandgameRules.canAfford(balance, price);
        int missing = SandgameRules.missingAmount(balance, price);

        ItemStack display = entry.baseItem().clone();
        display.editMeta(meta -> {
            List<Component> lore = new ArrayList<>();
            if (meta.hasLore()) {
                lore.addAll(Objects.requireNonNull(meta.lore()));
            }
            lore.add(Component.empty());
            lore.add(miniMessage.deserialize("<!i><gray>价格：<yellow><b>" + price + " <gray>金币"
                    + (scales && bought > 0 ? " <dark_gray>(原价 " + entry.price() + ")" : "")));
            if (scales) {
                lore.add(miniMessage.deserialize("<!i><dark_gray>本队已购 " + bought + " 次 · 每买 1 次涨价 +"
                        + trimPercent(Sandgame.config.devicePriceStepPercent) + "%"));
            }
            if (affordable) {
                lore.add(miniMessage.deserialize("<!i><green><b>▶ 点击购买</b>"));
                if (entry.allowBulkBuy()) {
                    int bulkTotal = Sandgame.effectiveBulkPrice(teamId, entry, 4);
                    lore.add(miniMessage.deserialize("<!i><dark_gray>Shift+点击购买 4 份（" + bulkTotal + " 金币）"));
                }
            } else {
                lore.add(miniMessage.deserialize("<!i><red><b>✘ 金币不足</b> <gray>（还差 " + missing + "）"));
            }
            meta.lore(lore);
        });
        return display;
    }

    private static String trimPercent(double val) {
        return val == Math.floor(val) ? String.valueOf((int) val) : String.valueOf(val);
    }

    private static ItemStack icon(Material mat, String name, String desc) {
        ItemStack item = new ItemStack(mat);
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i>" + name));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>" + desc)));
        });
        return item;
    }

    private static ItemStack pane(Material mat, String name) {
        ItemStack item = new ItemStack(mat);
        item.editMeta(meta -> meta.displayName(miniMessage.deserialize("<!i>" + name)));
        return item;
    }
}
