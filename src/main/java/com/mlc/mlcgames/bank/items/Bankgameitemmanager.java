package com.mlc.mlcgames.bank.items;

import com.mlc.mlcgames.bank.utils.BankMimicManager;
import com.mlc.mlcgames.bank.utils.Jobs;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class Bankgameitemmanager {
    // 菜单物品
    public static ItemStack bankgamemenu;
    // 金库内物品
    public static ItemStack golditem;

    // 队伍选择物品
    public static ItemStack whiteconcrete;
    public static ItemStack lightblueconcrete;
    public static ItemStack redconcrete;
    public static ItemStack netheritesword;

    // 职业菜单显示物品
    public static ItemStack police_stonesword;
    public static ItemStack police_crossbow;
    public static ItemStack police_woodenaxe;
    public static ItemStack police_wolfspawnegg;
    public static ItemStack police_bow;

    public static ItemStack thief_stonesword;
    public static ItemStack thief_crossbow;
    public static ItemStack thief_woodenaxe;
    public static ItemStack thief_wolfspawnegg;
    public static ItemStack thief_bow;

    // 武器与装备模板
    public static ItemStack shield;
    public static ItemStack arrow;
    public static ItemStack spectral_arrow;
    public static ItemStack slow_arrow;
    public static ItemStack stonesword;
    public static ItemStack crossbow;
    public static ItemStack quickcrossbow;
    public static ItemStack woodenaxe;
    public static ItemStack stoneaxe;
    public static ItemStack wolfspawnegg;
    public static ItemStack bow;
    public static ItemStack normal_bow;
    public static ItemStack normal_crossbow;
    public static ItemStack woodensword;
    public static ItemStack iron_sword;
    public static ItemStack iron_chestplate;
    public static ItemStack iron_leggings;
    public static ItemStack iron_boots;
    public static ItemStack iron_helmet;
    public static ItemStack lether_chestplate;
    public static ItemStack lether_leggings;
    public static ItemStack lether_boots;
    public static ItemStack lether_helmet;
    public static ItemStack diamond_chestplate;
    public static ItemStack diamond_leggings;
    public static ItemStack diamond_boots;
    public static ItemStack diamond_helmet;
    public static ItemStack heal_potion;
    public static ItemStack damage_potion;
    public static ItemStack weakness_potion;
    public static ItemStack bone;
    public static ItemStack wolf_armor;
    public static ItemStack beef;
    public static ItemStack golden_apple;
    public static ItemStack mimic_canvas;

    public static void inititem() {
        // 菜单物品
        bankgamemenu = new ItemStack(Material.ECHO_SHARD);
        ItemMeta itemMeta = bankgamemenu.getItemMeta();
        itemMeta.displayName(miniMessage.deserialize("<!i><bold><#fffb00>抢银行菜单"));
        itemMeta.setItemModel(NamespacedKey.fromString("mlcgames:mlcmenu"));
        bankgamemenu.setItemMeta(itemMeta);

        // 金库内物品
        golditem = new ItemStack(Material.GOLD_INGOT);
        itemMeta = golditem.getItemMeta();
        itemMeta.displayName(miniMessage.deserialize("<!i><#ffc403>金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条"));
        itemMeta.lore(List.of(miniMessage.deserialize("<!i><#ffc403>金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条金条")));
        golditem.setItemMeta(itemMeta);

        // 队伍选择物品
        whiteconcrete = createNamedItem(Material.WHITE_CONCRETE, "<!i>旁观",
                List.of("<!i><gray>以旁观模式观看本局游戏"));
        lightblueconcrete = createNamedItem(Material.LIGHT_BLUE_CONCRETE, "<!i><#0de3ff>蓝队",
                List.of("<!i><#0de3ff>警察vs小偷模式下为【警察队】"));
        redconcrete = createNamedItem(Material.RED_CONCRETE, "<!i><#ff5340>红队",
                List.of("<!i><#ff5340>警察vs小偷模式下为【小偷队】"));
        netheritesword = createNamedItem(Material.NETHERITE_SWORD, "<!i><bold>开始选职业",
                List.of("<!i><bold><#fffb00>需要管理员权限"));

        // 警察职业菜单显示物品（附装备说明）
        police_stonesword = createNamedItem(Material.STONE_SWORD, "<!i><bold><#2efff8>全副武装的警察",
                List.of("<!i><gray>武器：铁剑 + 防爆盾 + 弓(12箭)",
                        "<!i><gray>防具：全套钻石甲",
                        "<!i><gray>补给：金苹果×6、牛排×48"));
        police_crossbow = createNamedItem(Material.CROSSBOW, "<!i><bold><#ffd342>带远程攻击上debuff的警察",
                List.of("<!i><gray>武器：石剑 + 快速装填II弩",
                        "<!i><gray>弹药：光灵箭×48、迟缓箭×16",
                        "<!i><gray>防具：全套钻石甲 | 金苹果×2、牛排×48"));
        police_woodenaxe = createNamedItem(Material.WOODEN_AXE, "<!i><bold><#d16eff>爱上debuff的警察",
                List.of("<!i><gray>武器：石斧",
                        "<!i><gray>药水：治疗×2、虚弱×2、伤害×2",
                        "<!i><gray>防具：全套钻石甲 | 金苹果×3、牛排×48"));
        police_wolfspawnegg = createNamedItem(Material.WOLF_SPAWN_EGG, "<!i><bold><#ff3d6e>喜欢养狗的警察",
                List.of("<!i><gray>武器：石剑 + 警犬刷怪蛋×4 + 狼铠×4",
                        "<!i><gray>防具：全套钻石甲 | 金苹果×1、牛排×48"));
        police_bow = createNamedItem(Material.BOW, "<!i><bold><#99ff1c>远程攻击的警察",
                List.of("<!i><gray>武器：弓(60箭) + 石剑",
                        "<!i><gray>防具：全套钻石甲 | 金苹果×2、牛排×48"));

        // 小偷职业菜单显示物品（附装备说明）
        thief_stonesword = createNamedItem(Material.STONE_SWORD, "<!i><bold><#2efff8>喜欢打架的贼",
                List.of("<!i><gray>武器：石剑 + 弓(6箭)",
                        "<!i><gray>防具：铁头+铁胸+皮革护腿+皮革靴",
                        "<!i><gray>补给：牛排×8"));
        thief_crossbow = createNamedItem(Material.CROSSBOW, "<!i><bold><#ffd342>喜欢远程加debuff的贼",
                List.of("<!i><gray>武器：弩 + 迟缓箭×16 + 光灵箭×16",
                        "<!i><gray>防具：钻石头+钻石靴",
                        "<!i><gray>补给：牛排×8"));
        thief_woodenaxe = createNamedItem(Material.WOODEN_AXE, "<!i><bold><#d16eff>喜欢喷水的贼",
                List.of("<!i><gray>武器：木斧 + 治疗瓶×2 + 伤害瓶×1",
                        "<!i><gray>防具：铁胸+皮革头+皮革靴",
                        "<!i><gray>补给：牛排×8"));
        thief_wolfspawnegg = createNamedItem(Material.WOLF_SPAWN_EGG, "<!i><bold><#ff3d6e>喜欢养狗的贼",
                List.of("<!i><gray>武器：狼刷怪蛋×2 + 狼铠×1 + 骨头×64",
                        "<!i><gray>防具：皮革头",
                        "<!i><gray>补给：牛排×8"));
        thief_bow = createNamedItem(Material.BOW, "<!i><bold><#99ff1c>喜欢射的贼",
                List.of("<!i><gray>武器：弓(12箭) + 木剑",
                        "<!i><gray>防具：铁头+皮革靴",
                        "<!i><gray>补给：牛排×8"));

        // 武器与装备
        shield = createNamedItem(Material.SHIELD, "<!i>防爆盾", null);
        stonesword = createUnbreakable(Material.STONE_SWORD);
        iron_sword = createUnbreakable(Material.IRON_SWORD);
        crossbow = createUnbreakable(Material.CROSSBOW);

        quickcrossbow = createUnbreakable(Material.CROSSBOW);
        itemMeta = quickcrossbow.getItemMeta();
        itemMeta.addEnchant(Enchantment.QUICK_CHARGE, 2, true);
        quickcrossbow.setItemMeta(itemMeta);

        woodenaxe = createUnbreakable(Material.WOODEN_AXE);
        stoneaxe = createUnbreakable(Material.STONE_AXE);
        wolfspawnegg = new ItemStack(Material.WOLF_SPAWN_EGG);

        arrow = new ItemStack(Material.ARROW, 6);

        slow_arrow = new ItemStack(Material.TIPPED_ARROW, 16);
        itemMeta = slow_arrow.getItemMeta();
        itemMeta.displayName(miniMessage.deserialize("<!i>迟缓箭"));
        ((PotionMeta) itemMeta).addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, 15 * 20, 0), true);
        slow_arrow.setItemMeta(itemMeta);

        spectral_arrow = new ItemStack(Material.SPECTRAL_ARROW, 16);

        bow = createUnbreakable(Material.BOW);
        normal_bow = createUnbreakable(Material.BOW);
        normal_crossbow = createUnbreakable(Material.CROSSBOW);
        woodensword = createUnbreakable(Material.WOODEN_SWORD);

        iron_chestplate = createUnbreakable(Material.IRON_CHESTPLATE);
        iron_leggings = createUnbreakable(Material.IRON_LEGGINGS);
        iron_boots = createUnbreakable(Material.IRON_BOOTS);
        iron_helmet = createUnbreakable(Material.IRON_HELMET);

        lether_chestplate = createUnbreakable(Material.LEATHER_CHESTPLATE);
        lether_leggings = createUnbreakable(Material.LEATHER_LEGGINGS);
        lether_boots = createUnbreakable(Material.LEATHER_BOOTS);
        lether_helmet = createUnbreakable(Material.LEATHER_HELMET);

        diamond_chestplate = createUnbreakable(Material.DIAMOND_CHESTPLATE);
        diamond_leggings = createUnbreakable(Material.DIAMOND_LEGGINGS);
        diamond_boots = createUnbreakable(Material.DIAMOND_BOOTS);
        diamond_helmet = createUnbreakable(Material.DIAMOND_HELMET);

        heal_potion = createSplashPotion("<!i>治疗瓶", new PotionEffect(PotionEffectType.REGENERATION, 20 * 10, 1));
        damage_potion = createSplashPotion("<!i>伤害瓶", new PotionEffect(PotionEffectType.INSTANT_DAMAGE, 20, 0));
        weakness_potion = createSplashPotion("<!i>虚弱瓶", new PotionEffect(PotionEffectType.WEAKNESS, 20 * 10, 1));

        bone = new ItemStack(Material.BONE, 64);
        wolf_armor = new ItemStack(Material.WOLF_ARMOR, 1);
        beef = new ItemStack(Material.COOKED_BEEF, 8);
        golden_apple = new ItemStack(Material.GOLDEN_APPLE, 1);

        // 小偷专属道具：模仿画布
        mimic_canvas = createNamedItem(Material.PAINTING, "<!i><#ffd24c><b>模仿画布 <gray>[未绑定]",
                List.of("<!i><yellow>Shift + 右键方块：<gray>锁定模仿目标（每局仅限一次）",
                        "<!i><yellow>手持右键：<gray>对齐格子并伪装成目标方块（冷却 1 秒）",
                        "<!i><gray>移动 / 再次右键 / 被识破：退出伪装"));
        ItemMeta canvasMeta = mimic_canvas.getItemMeta();
        canvasMeta.getPersistentDataContainer().set(BankMimicManager.getCanvasKey(), PersistentDataType.BYTE, (byte) 1);
        mimic_canvas.setItemMeta(canvasMeta);
    }

    private static ItemStack createNamedItem(Material material, String name, List<String> loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(miniMessage.deserialize(name));
        if (loreLines != null && !loreLines.isEmpty()) {
            meta.lore(loreLines.stream().map(miniMessage::deserialize).toList());
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack createUnbreakable(Material material) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setUnbreakable(true);
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack createSplashPotion(String name, PotionEffect effect) {
        ItemStack stack = new ItemStack(Material.SPLASH_POTION);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(miniMessage.deserialize(name));
        ((PotionMeta) meta).addCustomEffect(effect, true);
        stack.setItemMeta(meta);
        return stack;
    }

    private static void giveClone(Player player, ItemStack template, int times) {
        for (int i = 0; i < times; i++) {
            player.getInventory().addItem(template.clone());
        }
    }

    private static void equipDiamondArmor(Player player) {
        player.getInventory().setHelmet(diamond_helmet.clone());
        player.getInventory().setChestplate(diamond_chestplate.clone());
        player.getInventory().setLeggings(diamond_leggings.clone());
        player.getInventory().setBoots(diamond_boots.clone());
    }

    public static void givepoliceitem(Player player) {
        Jobs job = bankgame.playerJobs.getOrDefault(player, Jobs.sword);
        if (job == null || job == Jobs.None) {
            job = Jobs.sword;
        }
        equipDiamondArmor(player);
        giveClone(player, beef, 6);

        switch (job) {
            case sword -> {
                giveClone(player, iron_sword, 1);
                player.getInventory().setItemInOffHand(shield.clone());
                giveClone(player, normal_bow, 1);
                giveClone(player, arrow, 2);
                giveClone(player, golden_apple, 6);
            }
            case crossbow -> {
                giveClone(player, stonesword, 1);
                giveClone(player, quickcrossbow, 1);
                giveClone(player, golden_apple, 2);
                giveClone(player, spectral_arrow, 3);
                giveClone(player, slow_arrow, 1);
            }
            case woodenaxe -> {
                giveClone(player, stoneaxe, 1);
                giveClone(player, golden_apple, 3);
                giveClone(player, heal_potion, 2);
                giveClone(player, weakness_potion, 2);
                giveClone(player, damage_potion, 2);
            }
            case wolfspawnegg -> {
                giveClone(player, stonesword, 1);
                giveClone(player, wolfspawnegg, 4);
                giveClone(player, wolf_armor, 4);
                giveClone(player, golden_apple, 1);
            }
            case bow -> {
                giveClone(player, bow, 1);
                giveClone(player, stonesword, 1);
                giveClone(player, golden_apple, 2);
                giveClone(player, arrow, 10);
            }
            default -> giveClone(player, iron_sword, 1);
        }
    }

    public static void givethiefitem(Player player) {
        Jobs job = bankgame.playerJobs.getOrDefault(player, Jobs.sword);
        if (job == null || job == Jobs.None) {
            job = Jobs.sword;
        }
        giveClone(player, beef, 1);
        giveClone(player, mimic_canvas, 1);

        switch (job) {
            case sword -> {
                giveClone(player, stonesword, 1);
                player.getInventory().setBoots(lether_boots.clone());
                player.getInventory().setHelmet(iron_helmet.clone());
                player.getInventory().setChestplate(iron_chestplate.clone());
                player.getInventory().setLeggings(lether_leggings.clone());
                giveClone(player, normal_bow, 1);
                giveClone(player, arrow, 1);
            }
            case crossbow -> {
                giveClone(player, crossbow, 1);
                giveClone(player, slow_arrow, 1);
                giveClone(player, spectral_arrow, 1);
                player.getInventory().setHelmet(diamond_helmet.clone());
                player.getInventory().setBoots(diamond_boots.clone());
            }
            case woodenaxe -> {
                giveClone(player, woodenaxe, 1);
                giveClone(player, heal_potion, 2);
                giveClone(player, damage_potion, 1);
                player.getInventory().setChestplate(iron_chestplate.clone());
                player.getInventory().setBoots(lether_boots.clone());
                player.getInventory().setHelmet(lether_helmet.clone());
            }
            case wolfspawnegg -> {
                giveClone(player, wolfspawnegg, 2);
                giveClone(player, wolf_armor, 1);
                giveClone(player, bone, 1);
                player.getInventory().setHelmet(lether_helmet.clone());
            }
            case bow -> {
                giveClone(player, bow, 1);
                giveClone(player, woodensword, 1);
                giveClone(player, arrow, 2);
                player.getInventory().setHelmet(iron_helmet.clone());
                player.getInventory().setBoots(lether_boots.clone());
            }
            default -> giveClone(player, stonesword, 1);
        }
    }
}
