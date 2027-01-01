package com.mlc.mlcgames.zombieday.inv;

import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.tactical.TacticalManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.mlc.mlcgames.Mlcgames.miniMessage;

/** 属性强化贩卖机（27格美化菜单、标注价格/加成/已激活状态、从背包自动扣除货币）。 */
public class EffectInv {
    private static final int UPGRADE_COST = 64;
    public static Inventory inv = Bukkit.createInventory(null, 27,
            miniMessage.deserialize("<b><#55ff88>属性强化贩卖机</b>"));

    private static final Set<Integer> purchasedSlots = new HashSet<>();

    private record UpgradeDef(int slot, Material icon, String title, String effectDesc,
                              Attribute attribute, double delta, String broadcastText) {}

    private static final List<UpgradeDef> UPGRADES = List.of(
            new UpgradeDef(10, Material.REDSTONE, "<#ff5566><b>生命上限提升</b>", "全队最大生命值 +10", Attribute.MAX_HEALTH, 10.0, "开启了生命上限提升 (+10)"),
            new UpgradeDef(12, Material.RABBIT_FOOT, "<#55ddff><b>移动速度提升</b>", "全队移动速度 +0.02", Attribute.MOVEMENT_SPEED, 0.02, "开启了速度提升 (+0.02)"),
            new UpgradeDef(13, Material.DIAMOND_PICKAXE, "<#ffdd55><b>放置/挖掘加速</b>", "全队挖掘速度 +0.2", Attribute.BLOCK_BREAK_SPEED, 0.2, "开启了挖掘速度提升 (+0.2)"),
            new UpgradeDef(14, Material.DIAMOND_CHESTPLATE, "<#77bbff><b>护甲值提升</b>", "全队基础护甲 +4", Attribute.ARMOR, 4.0, "开启了护甲提升 (+4)"),
            new UpgradeDef(16, Material.DIAMOND_SWORD, "<#ffaa44><b>攻击击退提升</b>", "全队攻击击退 +0.2", Attribute.ATTACK_KNOCKBACK, 0.2, "开启了击退提升 (+0.2)")
    );

    static {
        init();
    }

    public static void init() {
        purchasedSlots.clear();
        renderAll();
    }

    private static void renderAll() {
        ItemStack filler = plain(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray> </dark_gray>", List.of(), false);
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, filler);
        }
        for (UpgradeDef def : UPGRADES) {
            boolean bought = purchasedSlots.contains(def.slot);
            List<String> lore = List.of(
                    "<gray>效果: <white>" + def.effectDesc + "</white></gray>",
                    "<gray>价格: <green>" + UPGRADE_COST + " 货币</green> <dark_gray>(自动从背包扣除)</dark_gray></gray>",
                    "",
                    bought ? "<green><b>✔ 本局已激活</b></green>" : "<yellow><b>[点击购买全队生效]</b></yellow>"
            );
            inv.setItem(def.slot, plain(def.icon, def.title, lore, bought));
        }
        inv.setItem(22, plain(Material.EMERALD, "<green><b>团队强化说明</b></green>", List.of(
                "<gray>每项强化仅需一名玩家支付 64 货币</gray>",
                "<gray>购买后 <yellow>全队永久生效</yellow>（本局结束重置）</gray>"
        ), false));
    }

    public static void open(Player player) {
        renderAll();
        player.openInventory(inv);
    }

    public static void selectHandler(ItemStack clicked, Player player) {
        if (Zombiedaygame.players == null || clicked == null) return;
        UpgradeDef matched = null;
        for (UpgradeDef def : UPGRADES) {
            if (clicked.getType() == def.icon) {
                matched = def;
                break;
            }
        }
        if (matched == null) return;

        if (purchasedSlots.contains(matched.slot)) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            player.sendMessage(miniMessage.deserialize("<yellow>该项强化本局已经激活过了。</yellow>"));
            return;
        }
        if (!TacticalManager.consumeEmerald(player, UPGRADE_COST)) {
            int owned = TacticalManager.countEmerald(player);
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            player.sendMessage(miniMessage.deserialize("<red>货币不足！需要 " + UPGRADE_COST + " 货币（当前背包：" + owned + "）</red>"));
            return;
        }

        purchasedSlots.add(matched.slot);
        for (Player member : Zombiedaygame.players) {
            if (member == null || !member.isOnline()) continue;
            AttributeInstance attr = member.getAttribute(matched.attribute);
            if (attr != null) {
                attr.setBaseValue(attr.getBaseValue() + matched.delta);
            }
            member.playSound(member.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.3f);
            member.sendMessage(miniMessage.deserialize("<b><#55ff88>" + player.getName() + " " + matched.broadcastText + "</b>"));
        }
        renderAll();
    }

    private static ItemStack plain(Material mat, String name, List<String> lore, boolean glow) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(miniMessage.deserialize(name).decoration(TextDecoration.ITALIC, false));
            if (!lore.isEmpty()) {
                List<Component> lines = lore.stream()
                        .map(s -> miniMessage.deserialize(s).decoration(TextDecoration.ITALIC, false))
                        .toList();
                meta.lore(lines);
            }
            if (glow) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
