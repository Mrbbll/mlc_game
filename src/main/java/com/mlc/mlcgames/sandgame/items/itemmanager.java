package com.mlc.mlcgames.sandgame.items;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import io.papermc.paper.block.BlockPredicate;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAdventurePredicate;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.set.RegistrySet;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.BlockType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class itemmanager {

    public static NamespacedKey BASE_ITEM_KEY;
    public static NamespacedKey ITEM_SPAWN_TAG_KEY;
    public static NamespacedKey TEAM_SELECTOR_KEY;

    public static ItemStack sand;
    public static ItemStack baseitem_sword;

    public static ItemStack team_1_wool;
    public static ItemStack team_2_wool;
    public static ItemStack baseitem_helmet_1;
    public static ItemStack baseitem_helmet_2;

    public static ItemStack arrow;
    public static ItemStack spectral_arrow;
    public static ItemStack bow;

    public static ItemStack potion_speed;
    public static ItemStack potion_jump;
    public static ItemStack potion_regeneration;
    public static ItemStack cooked_beef;

    public static ItemStack emerald;

    public static final List<ItemStack> canspawnitems = new ArrayList<>();

    // 剑在冒险模式下可破坏的方块：蜘蛛网
    static List<Material> breakableMaterials() {
        return List.of(Material.COBWEB);
    }

    // 蜘蛛网可放置的地面方块
    static List<Material> placeableCobwebMaterials() {
        return List.of(
                Material.SMOOTH_SANDSTONE,
                Material.MUD_BRICKS,
                Material.BLUE_ICE,
                Material.BAMBOO_MOSAIC
        );
    }

    // 把 Material 列表转成冒险模式破坏/放置谓词（Data Component API）
    static ItemAdventurePredicate buildAdventurePredicate(List<Material> materials) {
        List<BlockType> blocks = materials.stream()
                .map(m -> Objects.requireNonNull(m.asBlockType()))
                .toList();
        BlockPredicate predicate = BlockPredicate.predicate()
                .blocks(RegistrySet.keySetFromValues(RegistryKey.BLOCK, blocks))
                .build();
        return ItemAdventurePredicate.itemAdventurePredicate(List.of(predicate));
    }

    public static void init() {
        BASE_ITEM_KEY = new NamespacedKey(instance, "sandgame_base_item");
        ITEM_SPAWN_TAG_KEY = new NamespacedKey(instance, "sandgame_spawned_item");
        TEAM_SELECTOR_KEY = new NamespacedKey(instance, "sandgame_team_selector");
        canspawnitems.clear();

        sand = createSand(1);
        baseitem_sword = createBaseSword();
        team_1_wool = createTeamBadge(1);
        team_2_wool = createTeamBadge(2);
        baseitem_helmet_1 = createTeamHelmet(1);
        baseitem_helmet_2 = createTeamHelmet(2);
        arrow = createArrow(16);
        spectral_arrow = createSpectralArrow(4);
        bow = createBaseBow();
        potion_speed = createPotion(PotionEffectType.SPEED, 30, 1, "<#55ffff>迅捷药水 II", "提升移动速度（30秒）", Color.fromRGB(85, 255, 255));
        potion_jump = createPotion(PotionEffectType.JUMP_BOOST, 30, 1, "<#88ff88>跳跃药水 II", "提升跳跃高度（30秒）", Color.fromRGB(136, 255, 136));
        potion_regeneration = createPotion(PotionEffectType.REGENERATION, 30, 0, "<#ff55ff>生命再生药水", "持续恢复生命值（30秒）", Color.fromRGB(255, 85, 255));
        cooked_beef = createBeef(16);
        emerald = createEmerald(1);

        canspawnitems.add(createArrow(8));
        canspawnitems.add(createSpectralArrow(4));
        canspawnitems.add(createBeef(4));
        canspawnitems.add(potion_speed.clone());
        canspawnitems.add(potion_jump.clone());
        canspawnitems.add(potion_regeneration.clone());
    }

    /** 统一沙子工厂：确保刷新、偷取、掉落、购买的沙子元数据完全一致，可正常堆叠。 */
    public static ItemStack createSand(int amount) {
        ItemStack item = new ItemStack(Material.SAND, Math.max(1, amount));
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><#e6c35c>金沙"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gold>核心胜利物资"),
                    miniMessage.deserialize("<!i><gray>带回己方沙库即可增加数量")
            ));
        });
        return item;
    }

    public static ItemStack createEmerald(int amount) {
        ItemStack item = new ItemStack(Material.EMERALD, Math.max(1, amount));
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><green>绿宝石币"));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>拾取获得 <yellow>" + Sandgame.config.emeraldValue + " <gray>金币")));
        });
        return item;
    }

    public static ItemStack createArrow(int amount) {
        ItemStack item = new ItemStack(Material.ARROW, Math.max(1, amount));
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><white>箭矢"));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>弓/弩的弹药")));
        });
        return item;
    }

    public static ItemStack createSpectralArrow(int amount) {
        ItemStack item = new ItemStack(Material.SPECTRAL_ARROW, Math.max(1, amount));
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><yellow>光灵箭"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>命中使目标发光 10 秒"),
                    miniMessage.deserialize("<!i><dark_gray>克制隐身偷沙")
            ));
        });
        return item;
    }

    public static ItemStack createBeef(int amount) {
        ItemStack item = new ItemStack(Material.COOKED_BEEF, Math.max(1, amount));
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><white>熟牛排"));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>快速补充饥饿值与生命恢复")));
        });
        return item;
    }

    public static ItemStack createPotion(PotionEffectType type, int seconds, int amplifier, String name, String desc, Color color) {
        ItemStack item = new ItemStack(Material.POTION);
        item.editMeta(PotionMeta.class, meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b>" + name));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>" + desc)));
            meta.setColor(color);
            meta.addCustomEffect(new PotionEffect(type, 20 * seconds, amplifier, true, true, true), true);
        });
        return item;
    }

    private static ItemStack createBaseSword() {
        ItemStack item = new ItemStack(Material.WOODEN_SWORD);
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><white>制式木剑"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>基础近战武器（不可丢弃）"),
                    miniMessage.deserialize("<!i><dark_gray>可破坏蜘蛛网")
            ));
            meta.setUnbreakable(true);
            meta.addAttributeModifier(Attribute.ATTACK_DAMAGE,
                    new AttributeModifier(new NamespacedKey(instance, "base_sword_damage"), 3.0,
                            AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.HAND));
            markBaseItem(meta);
        });
        item.setData(DataComponentTypes.CAN_BREAK, buildAdventurePredicate(breakableMaterials()));
        return item;
    }

    private static ItemStack createBaseBow() {
        ItemStack item = new ItemStack(Material.BOW, 1);
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><white>制式长弓"));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>基础远程武器（不可丢弃）")));
            meta.setUnbreakable(true);
            markBaseItem(meta);
        });
        return item;
    }

    private static ItemStack createTeamBadge(int teamId) {
        Material mat = teamId == 1 ? Material.RED_WOOL : Material.BLUE_WOOL;
        String name = teamId == 1 ? "<#ff5555>加入红队" : "<#55aaff>加入蓝队";
        ItemStack item = new ItemStack(mat);
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b>" + name));
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>点击加入该队伍")));
        });
        return item;
    }

    public static ItemStack createTeamHelmet(int teamId) {
        ItemStack item = new ItemStack(Material.LEATHER_HELMET);
        item.editMeta(LeatherArmorMeta.class, meta -> {
            if (teamId == 1) {
                meta.displayName(miniMessage.deserialize("<!i><b><#ff5555>红队战术头盔"));
                meta.setColor(Color.fromRGB(220, 60, 60));
            } else {
                meta.displayName(miniMessage.deserialize("<!i><b><#55aaff>蓝队战术头盔"));
                meta.setColor(Color.fromRGB(60, 115, 240));
            }
            meta.lore(List.of(miniMessage.deserialize("<!i><gray>队伍身份标识与基础护甲（不可脱下）")));
            meta.setUnbreakable(true);
            meta.addAttributeModifier(Attribute.ARMOR,
                    new AttributeModifier(new NamespacedKey(instance, "helmet_" + teamId + "_armor"), 6.0,
                            AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.HEAD));
            markBaseItem(meta);
        });
        return item;
    }

    private static void markBaseItem(org.bukkit.inventory.meta.ItemMeta meta) {
        if (BASE_ITEM_KEY != null) {
            meta.getPersistentDataContainer().set(BASE_ITEM_KEY, PersistentDataType.BYTE, (byte) 1);
        }
    }

    public static boolean isBaseItem(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta() || BASE_ITEM_KEY == null) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(BASE_ITEM_KEY, PersistentDataType.BYTE);
    }

    public static ItemStack createTeamSelectorItem() {
        ItemStack compass = new ItemStack(Material.COMPASS);
        compass.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><#e6c35c>队伍选择指南针"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>右键打开队伍选择菜单"),
                    miniMessage.deserialize("<!i><dark_gray>准备区快捷道具（不可丢弃）")
            ));
            if (TEAM_SELECTOR_KEY != null) {
                meta.getPersistentDataContainer().set(TEAM_SELECTOR_KEY, PersistentDataType.BYTE, (byte) 1);
            }
        });
        return compass;
    }

    public static boolean isTeamSelectorItem(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta() || TEAM_SELECTOR_KEY == null) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(TEAM_SELECTOR_KEY, PersistentDataType.BYTE);
    }

    public static void giveTeamSelector(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (isTeamSelectorItem(item)) return;
        }
        if (player.getInventory().getItem(4) == null || player.getInventory().getItem(4).getType().isAir()) {
            player.getInventory().setItem(4, createTeamSelectorItem());
        } else {
            player.getInventory().addItem(createTeamSelectorItem());
        }
    }

    public static void removeTeamSelector(Player player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (isTeamSelectorItem(inv.getItem(i))) {
                inv.setItem(i, null);
            }
        }
    }

    public static void giveBaseItems(Player player) {
        ensureTeamHelmet(player);
        player.getInventory().setItem(0, baseitem_sword.clone());
        player.getInventory().setItem(1, bow.clone());
        player.getInventory().setItem(2, createBeef(16));
        player.getInventory().setItem(8, createArrow(16));
    }

    /** 复活时兜底补齐基础装备（不覆盖玩家已购买的石剑/强化弓/胸甲）。 */
    public static void ensureBaseItems(Player player) {
        ensureTeamHelmet(player);
        boolean hasSword = false;
        boolean hasBow = false;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null || item.getType().isAir()) continue;
            if (item.getType() == Material.WOODEN_SWORD || item.getType() == Material.STONE_SWORD
                    || item.getType() == Material.IRON_SWORD || item.getType() == Material.DIAMOND_SWORD
                    || item.getType() == Material.NETHERITE_SWORD) {
                hasSword = true;
            }
            if (item.getType() == Material.BOW || item.getType() == Material.CROSSBOW) {
                hasBow = true;
            }
        }
        if (!hasSword) {
            player.getInventory().addItem(baseitem_sword.clone());
        }
        if (!hasBow) {
            player.getInventory().addItem(bow.clone());
        }
    }

    public static void ensureTeamHelmet(Player player) {
        Team team = Teammanager.getPlayerTeam(player);
        if (team == null) return;
        if (team.equals(Teammanager.sandgame_team_1)) {
            player.getInventory().setHelmet(baseitem_helmet_1.clone());
        } else if (team.equals(Teammanager.sandgame_team_2)) {
            player.getInventory().setHelmet(baseitem_helmet_2.clone());
        }
    }

    public static void ensureChunkLoaded(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        int cx = loc.getBlockX() >> 4;
        int cz = loc.getBlockZ() >> 4;
        if (!loc.getWorld().isChunkLoaded(cx, cz)) {
            loc.getWorld().getChunkAt(cx, cz);
        }
    }

    public static Location centerDropLocation(Location loc) {
        Location dropLoc = new Location(loc.getWorld(), loc.getBlockX() + 0.5, loc.getBlockY() + 0.35, loc.getBlockZ() + 0.5);
        // 若点位方块本身是实心方块，上移至上方空气中防止掉落物卡墙/弹飞
        if (!dropLoc.getBlock().isPassable()) {
            dropLoc.add(0, 1.0, 0);
        }
        return dropLoc;
    }

    public static boolean hasUnpickedItemAt(Location loc, double radius) {
        if (loc == null || loc.getWorld() == null || ITEM_SPAWN_TAG_KEY == null) {
            return false;
        }
        ensureChunkLoaded(loc);
        Location center = centerDropLocation(loc);
        for (Item item : center.getWorld().getNearbyEntitiesByType(Item.class, center, radius, radius, radius)) {
            if (!item.isValid() || item.isDead()) continue;
            if (item.getPersistentDataContainer().has(ITEM_SPAWN_TAG_KEY, PersistentDataType.BYTE)) {
                return true;
            }
        }
        return false;
    }

    public static void spawnsand(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        ensureChunkLoaded(loc);
        Location dropLoc = centerDropLocation(loc);
        Item item = dropLoc.getWorld().dropItem(dropLoc, createSand(1));
        item.setVelocity(new Vector(0, 0.05, 0));
        item.setGlowing(true);
        item.customName(miniMessage.deserialize("<b><#e6c35c>金沙"));
        item.setCustomNameVisible(true);
        item.setUnlimitedLifetime(true);
        Sandgame.trackEntity(item);
        dropLoc.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, dropLoc.clone().add(0, 0.4, 0), 20, 0.4, 0.4, 0.4, 0.05);
        for (Player p : Sandgame.getSandgamePlayer()) {
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.2f);
        }
        Sandgame.broadcast(Sandgame.sand_spawn_msg);
    }

    public static void spawnitem(Location loc) {
        spawnitem(loc, "道具生成点");
    }

    /**
     * 在道具生成点尝试生成随机道具：
     * 若范围内已有未拾取的生成器道具，则跳过本轮生成且不发送提示（返回 false）。
     */
    public static boolean spawnitem(Location loc, String pointLabel) {
        if (loc == null || loc.getWorld() == null || canspawnitems.isEmpty()) return false;
        ensureChunkLoaded(loc);
        if (!SandgameRules.shouldSpawnItemAtPoint(hasUnpickedItemAt(loc, Sandgame.config.itemSpawnCheckRadius))) {
            return false;
        }

        Location dropLoc = centerDropLocation(loc);
        ItemStack stack = getrandomItem();
        Item item = dropLoc.getWorld().dropItem(dropLoc, stack);
        item.setVelocity(new Vector(0, 0.03, 0));
        item.setGlowing(true);
        if (ITEM_SPAWN_TAG_KEY != null) {
            // 仅在实体 PDC 打标签，玩家拾取后再丢弃不会误阻塞生成器
            item.getPersistentDataContainer().set(ITEM_SPAWN_TAG_KEY, PersistentDataType.BYTE, (byte) 1);
        }
        String plainName = stack.getType().name();
        if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) {
            Component display = stack.getItemMeta().displayName();
            if (display != null) {
                item.customName(display);
                item.setCustomNameVisible(true);
                plainName = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(display);
            }
        }
        Sandgame.trackEntity(item);
        dropLoc.getWorld().spawnParticle(Particle.END_ROD, dropLoc.clone().add(0, 0.4, 0), 14, 0.3, 0.3, 0.3, 0.04);
        for (Player p : Sandgame.getSandgamePlayer()) {
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.55f, 1.35f);
        }
        Sandgame.broadcast(Sandgame.config.prefixed("item_spawn",
                SandgameConfig.unparsed("point", pointLabel),
                SandgameConfig.unparsed("item", plainName)));
        return true;
    }

    private static @NotNull ItemStack getrandomItem() {
        return canspawnitems.get((int) (Math.random() * canspawnitems.size())).clone();
    }

    public static void spawnmoney(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        ensureChunkLoaded(loc);
        Location dropLoc = centerDropLocation(loc);
        Item item = dropLoc.getWorld().dropItem(dropLoc, createEmerald(1));
        item.setVelocity(new Vector(0, 0.04, 0));
        item.setGlowing(true);
        item.customName(miniMessage.deserialize("<b><green>绿宝石币"));
        item.setCustomNameVisible(true);
        Sandgame.trackEntity(item);
    }

    public static Component stripItalic(Component component) {
        return component;
    }
}
