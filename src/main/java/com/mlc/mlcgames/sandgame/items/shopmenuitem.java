package com.mlc.mlcgames.sandgame.items;

import com.mlc.mlcgames.sandgame.Sandgame;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

/**
 * 商店物品定义注册表。
 * 使用槽位 + 不可变 ShopEntry 记录替代原先易出错的 Map<ItemStack, Integer>。
 */
public class shopmenuitem {

    public enum Category {
        WEAPON("武器"),
        ARMOR("防具与弹药"),
        SUPPLY("补给药水"),
        DEVICE("战术设备"),
        SAND("沙子物资");

        public final String displayName;

        Category(String displayName) {
            this.displayName = displayName;
        }
    }

    public record ShopEntry(
            String id,
            int slot,
            Category category,
            ItemStack baseItem,
            String shortName,
            int defaultPrice,
            boolean allowBulkBuy
    ) {
        public int price() {
            return Sandgame.config.priceOf(id, defaultPrice);
        }
    }

    public static ItemStack sand;
    public static ItemStack stonesword;
    public static ItemStack ironsword;
    public static ItemStack diamondsword;
    public static ItemStack knockbackstick;
    public static ItemStack beef;
    public static ItemStack cobweb;
    public static ItemStack bow;
    public static ItemStack flamebow;
    public static ItemStack crossbow;
    public static ItemStack arrow;
    public static ItemStack goldenapple;
    public static ItemStack iron_chestplate;
    public static ItemStack iron_leggings;
    public static ItemStack iron_boots;

    public static ItemStack invispotion;
    public static ItemStack speedpotion;
    public static ItemStack jumppotion;
    public static ItemStack regenpotion;
    public static ItemStack endpeal;

    public static ItemStack coingen;
    public static ItemStack coingenfast;
    public static ItemStack bomb;
    public static ItemStack tower;
    public static ItemStack towerdmg;
    public static ItemStack towerarmor;
    public static ItemStack sandgen;

    public static final List<ShopEntry> entries = new ArrayList<>();
    public static final Map<Integer, ShopEntry> entriesBySlot = new HashMap<>();

    public static void init() {
        entries.clear();
        entriesBySlot.clear();

        // 统一使用 itemmanager 工厂生成沙子/牛肉/箭矢，保证与掉落物可正常堆叠
        sand = itemmanager.createSand(1);

        // ===== 武器 =====
        stonesword = buildSword(Material.STONE_SWORD, "<gold>精锻石剑", 5.0, "stone_sword_damage",
                List.of("<gray>比木剑更高伤害的近战武器", "<dark_gray>可破坏蜘蛛网 | 永不磨损"), 0);
        ironsword = buildSword(Material.IRON_SWORD, "<white>寒铁长剑", 6.5, "iron_sword_damage",
                List.of("<gray>高伤害主力近战武器", "<dark_gray>可破坏蜘蛛网 | 永不磨损"), 0);
        diamondsword = buildSword(Material.DIAMOND_SWORD, "<aqua>曜石钻石剑", 8.0, "diamond_sword_damage",
                List.of("<aqua>附魔：锋利 I", "<gray>顶级近战斩击武器", "<dark_gray>可破坏蜘蛛网 | 永不磨损"), 1);

        knockbackstick = new ItemStack(Material.STICK);
        knockbackstick.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><yellow>击退木棍"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>附魔：击退 II"),
                    miniMessage.deserialize("<!i><dark_gray>守卫沙库、轰飞偷沙贼的神器")
            ));
            meta.addEnchant(Enchantment.KNOCKBACK, 2, true);
        });

        bow = new ItemStack(Material.BOW);
        bow.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><gold>强化长弓"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>附魔：力量 II"),
                    miniMessage.deserialize("<!i><dark_gray>远程压制利器 | 永不磨损")
            ));
            meta.setUnbreakable(true);
            meta.addEnchant(Enchantment.POWER, 2, true);
        });

        flamebow = new ItemStack(Material.BOW);
        flamebow.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><red>烈焰神弓"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>附魔：力量 II · 火矢 I · 冲击 I"),
                    miniMessage.deserialize("<!i><dark_gray>远程灼烧与击退兼备 | 永不磨损")
            ));
            meta.setUnbreakable(true);
            meta.addEnchant(Enchantment.POWER, 2, true);
            meta.addEnchant(Enchantment.FLAME, 1, true);
            meta.addEnchant(Enchantment.PUNCH, 1, true);
        });

        crossbow = new ItemStack(Material.CROSSBOW);
        crossbow.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><gold>速射强弩"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>附魔：快速装填 II · 穿透 I"),
                    miniMessage.deserialize("<!i><dark_gray>预装弹药、狭窄地形爆发利器 | 永不磨损")
            ));
            meta.setUnbreakable(true);
            meta.addEnchant(Enchantment.QUICK_CHARGE, 2, true);
            meta.addEnchant(Enchantment.PIERCING, 1, true);
        });

        // ===== 防具与弹药 =====
        iron_chestplate = buildArmor(Material.IRON_CHESTPLATE, "<white>精铁胸甲", "显著提升胸甲防御 | 永不磨损", 0, 0);
        iron_leggings = buildArmor(Material.IRON_LEGGINGS, "<white>精铁护腿", "基础腿部护甲 | 永不磨损", 0, 0);
        iron_boots = buildArmor(Material.IRON_BOOTS, "<white>精铁战靴", "轻量护甲 · 摔落保护 II | 永不磨损", 0, 2);

        arrow = itemmanager.createArrow(4);

        // ===== 补给与药水 =====
        beef = itemmanager.createBeef(4);

        cobweb = new ItemStack(Material.COBWEB, 3);
        cobweb.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><white>战术蜘蛛网"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>拖延追兵或封锁沙库入口"),
                    miniMessage.deserialize("<!i><dark_gray>对局结束后自动清除")
            ));
        });
        cobweb.setData(DataComponentTypes.CAN_PLACE_ON, itemmanager.buildAdventurePredicate(itemmanager.placeableCobwebMaterials()));

        goldenapple = new ItemStack(Material.GOLDEN_APPLE);
        goldenapple.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><gold>金苹果"));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>提供生命恢复与伤害吸收")));
        });

        invispotion = itemmanager.createPotion(PotionEffectType.INVISIBILITY, 30, 0, "<#d580ff>隐身药水", "潜行偷沙神技（30秒，受击/攻击显形）", Color.fromRGB(213, 128, 255));
        speedpotion = itemmanager.createPotion(PotionEffectType.SPEED, 30, 1, "<#55ffff>迅捷药水 II", "提升移动速度（30秒）", Color.fromRGB(85, 255, 255));
        jumppotion = itemmanager.createPotion(PotionEffectType.JUMP_BOOST, 30, 1, "<#88ff88>跳跃药水 II", "提升跳跃高度（30秒）", Color.fromRGB(136, 255, 136));
        regenpotion = itemmanager.createPotion(PotionEffectType.REGENERATION, 30, 0, "<#ff66aa>生命再生药水", "持续恢复生命值（30秒）", Color.fromRGB(255, 102, 170));

        endpeal = new ItemStack(Material.ENDER_PEARL);
        endpeal.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><aqua>末影珍珠"));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>瞬间传送，突袭或撤离必备")));
        });

        // ===== 战术设备 =====
        coingen = new ItemStack(Material.EMERALD_BLOCK);
        coingen.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><green>金币生成器"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>右键放置，每 <yellow>" + Sandgame.config.coinGenInterval + " <gray>秒产出 1 绿宝石币"),
                    miniMessage.deserialize("<!i><dark_gray>可安装【速度插件】加速")
            ));
        });

        coingenfast = new ItemStack(Material.SUGAR);
        coingenfast.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><yellow>速度加强插件"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>对准己方金币生成器右键使用"),
                    miniMessage.deserialize("<!i><gray>加速为每 <yellow>" + Sandgame.config.coinGenFastInterval + " <gray>秒产出 1 绿宝石币")
            ));
        });

        bomb = new ItemStack(Material.TNT);
        bomb.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><red>拆迁炸弹"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>右键引爆，拆除 <yellow>" + Sandgame.config.bombRadius + " <gray>格内敌方设备"),
                    miniMessage.deserialize("<!i><dark_gray>未命中目标不会消耗")
            ));
        });

        tower = new ItemStack(Material.OBSIDIAN);
        tower.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><dark_purple>防御塔"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>右键放置，自动攻击 <yellow>" + (int) Sandgame.config.towerRange + " <gray>格内敌军"),
                    miniMessage.deserialize("<!i><gray>基础伤害 <yellow>" + (int) Sandgame.config.towerDamage + " <dark_gray>| 每 " + Sandgame.config.towerInterval + " 秒攻击一次")
            ));
        });

        towerdmg = new ItemStack(Material.BLAZE_POWDER);
        towerdmg.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><gold>攻击加强插件"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>对准己方防御塔右键使用"),
                    miniMessage.deserialize("<!i><gray>将防御塔伤害提升至 <yellow>" + (int) Sandgame.config.towerUpgradedDamage)
            ));
        });

        towerarmor = new ItemStack(Material.SHIELD);
        towerarmor.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><aqua>护甲加强插件"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>对准己方任意设备右键使用"),
                    miniMessage.deserialize("<!i><gray>为设备提供可抵挡 1 次炸弹的护甲")
            ));
        });

        sandgen = new ItemStack(Material.SANDSTONE);
        sandgen.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><yellow>沙子生成器"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>右键放置，每 <yellow>" + Sandgame.config.sandGenInterval + " <gray>秒产出 1 份金沙"),
                    miniMessage.deserialize("<!i><dark_gray>高价值战略设备，记得加护甲！")
            ));
        });

        // 第 2 行（slot 10..16）：武器
        register("stonesword", 10, Category.WEAPON, stonesword, "精锻石剑", 300, false);
        register("ironsword", 11, Category.WEAPON, ironsword, "寒铁长剑", 600, false);
        register("diamondsword", 12, Category.WEAPON, diamondsword, "曜石钻石剑", 1100, false);
        register("knockbackstick", 13, Category.WEAPON, knockbackstick, "击退木棍", 450, false);
        register("bow", 14, Category.WEAPON, bow, "强化长弓", 300, false);
        register("flamebow", 15, Category.WEAPON, flamebow, "烈焰神弓", 850, false);
        register("crossbow", 16, Category.WEAPON, crossbow, "速射强弩", 550, false);

        // 第 3 行（slot 20..22, 24）：防具与弹药
        register("iron_chestplate", 20, Category.ARMOR, iron_chestplate, "精铁胸甲", 200, false);
        register("iron_leggings", 21, Category.ARMOR, iron_leggings, "精铁护腿", 180, false);
        register("iron_boots", 22, Category.ARMOR, iron_boots, "精铁战靴", 150, false);
        register("arrow", 24, Category.ARMOR, arrow, "箭矢 x4", 10, true);

        // 第 4 行（slot 28..34）：补给与药水
        register("beef", 28, Category.SUPPLY, beef, "熟牛排 x4", 50, true);
        register("goldenapple", 29, Category.SUPPLY, goldenapple, "金苹果", 150, true);
        register("speedpotion", 30, Category.SUPPLY, speedpotion, "迅捷药水 II", 300, false);
        register("jumppotion", 31, Category.SUPPLY, jumppotion, "跳跃药水 II", 300, false);
        register("regenpotion", 32, Category.SUPPLY, regenpotion, "生命再生药水", 300, false);
        register("invispotion", 33, Category.SUPPLY, invispotion, "隐身药水", 300, false);
        register("endpeal", 34, Category.SUPPLY, endpeal, "末影珍珠", 1000, false);

        // 第 5 行（slot 37..43）：战术设备与控场
        register("coingen", 37, Category.DEVICE, coingen, "金币生成器", 300, false);
        register("coingenfast", 38, Category.DEVICE, coingenfast, "速度加强插件", 300, false);
        register("tower", 39, Category.DEVICE, tower, "防御塔", 300, false);
        register("towerdmg", 40, Category.DEVICE, towerdmg, "攻击加强插件", 300, false);
        register("towerarmor", 41, Category.DEVICE, towerarmor, "护甲加强插件", 100, false);
        register("bomb", 42, Category.DEVICE, bomb, "拆迁炸弹", 150, true);
        register("cobweb", 43, Category.DEVICE, cobweb, "战术蜘蛛网 x3", 150, true);

        // 底行核心物资（48 = 金沙，49 = 关闭商店，50 = 沙子生成器）
        register("sand", 48, Category.SAND, sand, "金沙", 1000, true);
        register("sandgen", 50, Category.SAND, sandgen, "沙子生成器", 2000, false);
    }

    private static ItemStack buildSword(Material mat, String name, double damage, String keyName, List<String> loreLines, int sharpnessLevel) {
        ItemStack item = new ItemStack(mat);
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b>" + name));
            meta.lore(loreLines.stream().map(line -> miniMessage.deserialize("<!i>" + line)).toList());
            meta.setUnbreakable(true);
            meta.addAttributeModifier(Attribute.ATTACK_DAMAGE,
                    new AttributeModifier(new NamespacedKey(instance, keyName), damage,
                            AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.HAND));
            if (sharpnessLevel > 0) {
                meta.addEnchant(Enchantment.SHARPNESS, sharpnessLevel, true);
            }
        });
        item.setData(DataComponentTypes.CAN_BREAK, itemmanager.buildAdventurePredicate(itemmanager.breakableMaterials()));
        return item;
    }

    private static ItemStack buildArmor(Material mat, String name, String desc, int protLevel, int featherLevel) {
        ItemStack item = new ItemStack(mat);
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b>" + name));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>" + desc)));
            meta.setUnbreakable(true);
            if (protLevel > 0) {
                meta.addEnchant(Enchantment.PROTECTION, protLevel, true);
            }
            if (featherLevel > 0) {
                meta.addEnchant(Enchantment.FEATHER_FALLING, featherLevel, true);
            }
        });
        return item;
    }

    private static void register(String id, int slot, Category category, ItemStack baseItem, String shortName, int defaultPrice, boolean allowBulkBuy) {
        ShopEntry entry = new ShopEntry(id, slot, category, baseItem, shortName, defaultPrice, allowBulkBuy);
        entries.add(entry);
        entriesBySlot.put(slot, entry);
    }

    public static ShopEntry getBySlot(int slot) {
        return entriesBySlot.get(slot);
    }
}
