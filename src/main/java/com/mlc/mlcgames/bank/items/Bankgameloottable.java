package com.mlc.mlcgames.bank.items;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class Bankgameloottable {
    public static int keycount = 10;
    public static ItemStack key;
    public static ItemStack beef;
    public static ItemStack mutton;
    public static ItemStack cookie;
    public static ItemStack chicken;
    public static ItemStack air;
    public static ItemStack bone;
    public static ItemStack diamond;
    public static ItemStack emerald;
    public static ItemStack gold;
    public static ItemStack arrow;
    public static ItemStack knockbackstick;
    public static ItemStack luolihat;

    public static ItemStack speedpotion;
    public static ItemStack jumppotion;
    public static ItemStack regenpotion;
    public static ItemStack strengthpotion;
    public static ItemStack invisibilitypotion;
    public static ItemStack speedpotion_splash;
    public static ItemStack jumppotion_splash;
    public static ItemStack regenpotion_splash;
    public static ItemStack strengthpotion_splash;
    public static ItemStack invisibilitypotion_splash;

    private record LootEntry(ItemStack item, int weight) {}

    private static final List<LootEntry> weightedLoot = new ArrayList<>();
    private static int totalWeight = 0;

    public static void init() {
        weightedLoot.clear();
        totalWeight = 0;

        key = new ItemStack(Material.OMINOUS_TRIAL_KEY);
        ItemMeta keymeta = key.getItemMeta();
        keymeta.customName(Component.text("枪械库钥匙"));
        key.setItemMeta(keymeta);

        beef = new ItemStack(Material.COOKED_BEEF);
        mutton = new ItemStack(Material.COOKED_MUTTON);
        chicken = new ItemStack(Material.COOKED_CHICKEN);
        cookie = new ItemStack(Material.COOKIE);
        air = new ItemStack(Material.AIR);
        bone = new ItemStack(Material.BONE);
        diamond = new ItemStack(Material.DIAMOND);
        emerald = new ItemStack(Material.EMERALD);

        gold = new ItemStack(Material.GOLD_INGOT);
        ItemMeta goldmeta = gold.getItemMeta();
        goldmeta.customName(miniMessage.deserialize("<!i>以假乱真的金条"));
        gold.setItemMeta(goldmeta);

        arrow = new ItemStack(Material.ARROW, 4);

        knockbackstick = new ItemStack(Material.WOODEN_SWORD);
        ItemMeta meta = knockbackstick.getItemMeta();
        meta.customName(miniMessage.deserialize("<!i>击退剑"));
        meta.addEnchant(Enchantment.KNOCKBACK, 5, true);
        Damageable damageable1 = (Damageable) meta;
        damageable1.setUnbreakable(false);
        damageable1.setMaxDamage(2);
        damageable1.setDamage(0);
        meta.addAttributeModifier(Attribute.ATTACK_DAMAGE,
                new AttributeModifier(Objects.requireNonNull(NamespacedKey.fromString("mlcgame:knockback")), -0.5, AttributeModifier.Operation.ADD_NUMBER));
        knockbackstick.setItemMeta(meta);

        luolihat = new ItemStack(Material.NETHERITE_HELMET);
        ItemMeta luolihatmeta = luolihat.getItemMeta();
        luolihatmeta.customName(miniMessage.deserialize("<!i><#ff6eb9><b>萝莉帽"));
        luolihatmeta.lore(List.of(
                miniMessage.deserialize("<!i><#ffbfc2>想变萝莉？满足你~"),
                miniMessage.deserialize("<!i><#5c2939>只有一点耐久")
        ));
        Damageable damageable = (Damageable) luolihatmeta;
        damageable.setUnbreakable(false);
        damageable.setMaxDamage(1);
        damageable.setDamage(0);
        luolihatmeta.addAttributeModifier(Attribute.SCALE,
                new AttributeModifier(Objects.requireNonNull(NamespacedKey.fromString("mlcgame:bobyshape")), -0.4, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.HEAD));
        luolihat.setItemMeta(luolihatmeta);

        speedpotion = createPotion(Material.POTION, "<!i>速度药水", new PotionEffect(PotionEffectType.SPEED, 30 * 20, 0));
        jumppotion = createPotion(Material.POTION, "<!i>跳跃药水", new PotionEffect(PotionEffectType.JUMP_BOOST, 60 * 20, 2));
        regenpotion = createPotion(Material.POTION, "<!i>再生药水", new PotionEffect(PotionEffectType.REGENERATION, 30 * 20, 0));
        strengthpotion = createPotion(Material.POTION, "<!i>力量药水", new PotionEffect(PotionEffectType.STRENGTH, 30 * 20, 0));
        invisibilitypotion = createPotion(Material.POTION, "<!i>隐身药水", new PotionEffect(PotionEffectType.INVISIBILITY, 30 * 20, 1));

        speedpotion_splash = createPotion(Material.SPLASH_POTION, "<!i>速度药水", new PotionEffect(PotionEffectType.SPEED, 30 * 20, 0));
        jumppotion_splash = createPotion(Material.SPLASH_POTION, "<!i>跳跃药水", new PotionEffect(PotionEffectType.JUMP_BOOST, 60 * 20, 2));
        regenpotion_splash = createPotion(Material.SPLASH_POTION, "<!i>再生药水", new PotionEffect(PotionEffectType.REGENERATION, 30 * 20, 0));
        strengthpotion_splash = createPotion(Material.SPLASH_POTION, "<!i>力量药水", new PotionEffect(PotionEffectType.STRENGTH, 30 * 20, 0));
        invisibilitypotion_splash = createPotion(Material.SPLASH_POTION, "<!i>隐身药水", new PotionEffect(PotionEffectType.INVISIBILITY, 30 * 20, 1));

        // 使用权重表替代重复复制粘贴，保持与原战利品表近似的概率分布
        addLoot(air, 23);
        addLoot(beef, 4);
        addLoot(cookie, 4);
        addLoot(chicken, 4);
        addLoot(mutton, 4);
        addLoot(arrow, 4);
        addLoot(bone, 1);
        addLoot(diamond, 2);
        addLoot(emerald, 4);
        addLoot(gold, 1);
        addLoot(knockbackstick, 1);
        addLoot(luolihat, 1);

        addLoot(speedpotion, 1);
        addLoot(jumppotion, 1);
        addLoot(regenpotion, 1);
        addLoot(strengthpotion, 1);
        addLoot(invisibilitypotion, 1);
        addLoot(speedpotion_splash, 1);
        addLoot(jumppotion_splash, 1);
        addLoot(regenpotion_splash, 1);
        addLoot(strengthpotion_splash, 1);
        addLoot(invisibilitypotion_splash, 1);

        // 彩蛋书籍（每本权重 3，对应原表重复 3 遍）
        List<ItemStack> books = List.of(
                createBook("伏尼契手稿"),
                createBook("工务部宣传单"),
                createBook("货运列车路线图"),
                createBook("技术笔记（阿拜多斯）"),
                createBook("技术笔记（阿里乌斯）"),
                createBook("技术笔记（千禧年）"),
                createBook("技术笔记（圣三一）"),
                createBook("技术笔记（山海经）"),
                createBook("技术笔记（瓦尔基里）"),
                createBook("技术笔记（红冬）"),
                createBook("技术笔记（格黑娜）"),
                createBook("技术笔记（百鬼夜行）"),
                createBook("谜之杂志", "刊载了大量来源不明的阴谋论的杂志。随便翻翻无妨，但切勿盲目轻信。"),
                createBook("评论笔记本", "密密麻麻记录着某人评论的语句的笔记本。虽然用词合乎礼仪，内容却严厉尖锐。"),
                createBook("情人节挑战书", "玲纱的挑战书形状的巧克力。其实只是在宽敞的巧克力上放着挑战书信封。里面有玲纱的来信。"),
                createBook("若藻逮捕令", "为了逮补若藻，而从女武神警察学园取得的逮捕令。上面写着若藻一直以来犯下的可怕罪行。"),
                createBook("书之友", "经过特殊处理而不易脏手的圆球状特制巧克力。在志美子等读书人之间很受欢迎。"),
                createBook("完整的罗洪特抄本", "状态完整的罗洪特抄本。可用来进行各种制造及强化。"),
                createBook("文化书籍的样刊", "象征着文化交流的书籍的样本。健全的文化交流是很重要的。在奇怪的误解扩散之前，早点去回收吧。"),
                createBook("修学旅行指南计划表", "总结了修学旅行指南计划的文件。即便计划会被打乱，制定计划也仍至关重要。"),
                createBook("学院交流会传单", "公告百鬼夜行和格黑娜学园间的交流会将要举办的传单。上面除了有主办人尼娅的问候，也有这次交流会的主要行程。"),
                createBook("指南手册", "晄轮大祭实行委员本部发的指南手册。除了赛程之外，还详细记载着场地附近的美食地图。"),
                createBook("初音未来的写真卡",
                        "初音未来在<基沃托斯现场演唱会>上发送的特制写真小卡。因为演唱会盛况空前，小卡成了凡是初音粉丝都想入手的稀有周边商品。",
                        "（赠予任意学生时 ＋60 好感经验。）"),
                createBook("禁忌之恋 ~不被允许的恋情才更加美好~", "最近人气恋爱小说作者「恋爱鲤鱼」的最新作！ 无法实现的禁忌之恋，令人魂牵梦萦的话题作品！"),
                createBook("游戏杂志 『HIT GIRLS 』", "不放过任何琐碎的情报。 收录基沃托斯最新游戏发售消息、经典游戏攻略、游戏周边发售等消息的游戏杂志。"),
                createBook("桌游「THE·人生」", "可以就业、中头奖、进行宇宙之旅的好玩桌游。每局游戏都有难以预料结果的轮盘和骰子，就如同我们的人生一样。"),
                createBook("游戏杂志", "对游戏开发部所做游戏作出激烈批评的杂志。也许回收后烧掉比较好……？"),
                createBook("奥秘之书", "记载着战术奥秘的技术笔记。")
        );
        for (ItemStack book : books) {
            addLoot(book, 3);
        }
    }

    private static void addLoot(ItemStack item, int weight) {
        if (item == null || weight <= 0) {
            return;
        }
        weightedLoot.add(new LootEntry(item, weight));
        totalWeight += weight;
    }

    private static ItemStack createPotion(Material material, String name, PotionEffect effect) {
        ItemStack potion = new ItemStack(material);
        ItemMeta meta = potion.getItemMeta();
        meta.customName(miniMessage.deserialize(name));
        ((PotionMeta) meta).addCustomEffect(effect, true);
        potion.setItemMeta(meta);
        return potion;
    }

    private static ItemStack createBook(String title, String... loreLines) {
        ItemStack book = new ItemStack(Material.BOOK);
        ItemMeta meta = book.getItemMeta();
        meta.customName(miniMessage.deserialize("<!i>" + title));
        if (loreLines != null && loreLines.length > 0) {
            List<Component> lore = new ArrayList<>();
            for (String line : loreLines) {
                lore.add(miniMessage.deserialize("<!i>" + line));
            }
            meta.lore(lore);
        }
        book.setItemMeta(meta);
        return book;
    }

    public static void addrandomitem(@Nullable Block clickedBlock) {
        if (clickedBlock == null || clickedBlock.getType() != Material.BARREL) {
            return;
        }
        keycount--;
        Barrel barrel = (Barrel) clickedBlock.getState();
        Inventory inv = barrel.getInventory();
        inv.clear();

        // 随机打乱 27 个格子，让物品自然分布而不是挤在最前面几格
        List<Integer> slots = new ArrayList<>(27);
        for (int i = 0; i < 27; i++) {
            slots.add(i);
        }
        Collections.shuffle(slots, ThreadLocalRandom.current());

        int rollCount = ThreadLocalRandom.current().nextInt(3, 12);
        int cursor = 0;

        // 达到保底木桶数时必定放入枪械库钥匙，不会因为随机数量为 0 被吞掉
        if (keycount == 0) {
            inv.setItem(slots.get(cursor++), key.clone());
        }

        for (int i = cursor; i < rollCount && i < slots.size(); i++) {
            ItemStack item = getrandomitem();
            if (item.getType() != Material.AIR) {
                inv.setItem(slots.get(i), item);
            }
        }
    }

    private static ItemStack getrandomitem() {
        if (totalWeight <= 0 || weightedLoot.isEmpty()) {
            return new ItemStack(Material.AIR);
        }
        int r = ThreadLocalRandom.current().nextInt(totalWeight);
        int acc = 0;
        for (LootEntry entry : weightedLoot) {
            acc += entry.weight();
            if (r < acc) {
                return entry.item().clone();
            }
        }
        return new ItemStack(Material.AIR);
    }
}
