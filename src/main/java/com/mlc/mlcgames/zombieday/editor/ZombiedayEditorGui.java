package com.mlc.mlcgames.zombieday.editor;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Difficulty;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.editor.ZombiedayEditorWand.PointTarget;
import com.mlc.mlcgames.zombieday.gamephase.End;
import com.mlc.mlcgames.zombieday.gamephase.Init;
import com.mlc.mlcgames.zombieday.gamephase.Start;
import com.mlc.mlcgames.zombieday.inv.BulletInv;
import com.mlc.mlcgames.zombieday.inv.TacticalInv;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.zombiedayConfiguration;

/**
 * 僵尸末日 54 格可视化配置检查菜单（沿用 Clash MapEditorGui 绿/红混凝土状态规范）。
 * 指令入口: /zombieday config
 */
public final class ZombiedayEditorGui {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public static final class EditorHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() { return null; }
    }

    public static final class SkyListHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() { return null; }
    }

    public static final class PriceListHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() { return null; }
    }

    private ZombiedayEditorGui() {}

    public static void open(Player player) {
        EditorHolder holder = new EditorHolder();
        Inventory inv = Bukkit.createInventory(holder, 54,
                MM.deserialize("<gold><bold>僵尸末日配置菜单</bold></gold>"));
        render(inv, player);
        player.openInventory(inv);
    }

    public static void openSkyList(Player player) {
        SkyListHolder holder = new SkyListHolder();
        Inventory inv = Bukkit.createInventory(holder, 54,
                MM.deserialize("<gold><bold>空中刷怪点列表</bold></gold>"));
        renderSkyList(inv);
        player.openInventory(inv);
    }

    public static void openPriceList(Player player) {
        PriceListHolder holder = new PriceListHolder();
        Inventory inv = Bukkit.createInventory(holder, 27,
                MM.deserialize("<gold><bold>战术道具价格配置</bold></gold>"));
        renderPriceList(inv);
        player.openInventory(inv);
    }

    public static void render(Inventory inv, Player viewer) {
        inv.clear();
        ItemStack filler = plain(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray> </dark_gray>", List.of());
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        // ===== 行 1：核心点位 =====
        putPoint(inv, 0, "大厅回传点 (lobby)", Zombiedaygame.lobbyloc, "lobby",
                List.of("prepareloc 无效时的回传兜底"));
        putPoint(inv, 1, "准备大厅 (prepareloc)", Zombiedaygame.prepareloc, "prepare",
                List.of("游戏结束后玩家回传到这里"));
        putPoint(inv, 2, "玩家出生点 (respawnloc)", Zombiedaygame.respawnloc, "respawn",
                List.of("开局传送与局内重生点"));
        putPoint(inv, 3, "僵尸刷怪点 1 (zombieloc1)", Zombiedaygame.zombieloc1, "zombie1",
                List.of("主刷怪点 & BOSS 出生点"));
        putPoint(inv, 4, "僵尸刷怪点 2 (zombieloc2)", Zombiedaygame.zombieloc2, "zombie2",
                List.of("副刷怪点"));

        int skyCount = Zombiedaygame.zombieskylocs != null ? Zombiedaygame.zombieskylocs.size() : 0;
        inv.setItem(6, plain(skyCount > 0 ? Material.LIME_CONCRETE : Material.YELLOW_CONCRETE,
                "<gold><bold>空中刷怪点列表</bold></gold>", List.of(
                        "<gray>当前已录入: <white>" + skyCount + "</white> 个</gray>",
                        "",
                        "<green>[左键] 打开列表管理/传送/删除</green>",
                        "<yellow>[右键] 直接添加当前位置</yellow>"
                )));

        // ===== 行 2：区域门点位 1~4 =====
        putPoint(inv, 9, "区域门 1 (arealoc1)", Zombiedaygame.arealoc1, "area1",
                List.of("开局与结束时在此生成圆石墙门"));
        putPoint(inv, 10, "区域门 2 (arealoc2)", Zombiedaygame.arealoc2, "area2",
                List.of("开局与结束时在此生成圆石墙门"));
        putPoint(inv, 11, "区域门 3 (arealoc3)", Zombiedaygame.arealoc3, "area3",
                List.of("开局与结束时在此生成圆石墙门"));
        putPoint(inv, 12, "区域门 4 (arealoc4)", Zombiedaygame.arealoc4, "area4",
                List.of("开局与结束时在此生成圆石墙门"));
        inv.setItem(16, plain(Material.GOLD_INGOT, "<gold><bold>战术道具价格配置</bold></gold>", List.of(
                "<gray>火防线: <white>" + Zombiedaygame.priceCampfire + "</white> | 铁丝网: <white>" + Zombiedaygame.priceCobweb + "</white></gray>",
                "<gray>地雷: <white>" + Zombiedaygame.priceLandmine + "</white> | 燃烧瓶: <white>" + Zombiedaygame.priceMolotov + "</white></gray>",
                "<gray>石墙×4: <white>" + Zombiedaygame.priceStoneWall + "</white> | 炮台: <white>" + Zombiedaygame.priceTurret + "</white></gray>",
                "",
                "<green>[点击] 打开价格调整子菜单</green>"
        )));

        // ===== 行 3：游戏与经济数值 =====
        inv.setItem(18, plain(Material.NETHER_STAR, "<aqua><bold>默认难度</bold></aqua>", List.of(
                "<gray>当前难度: " + Zombiedaygame.difficulty.withcolor() + "</gray>",
                "",
                "<green>[点击] 循环切换难度并保存</green>"
        )));
        inv.setItem(19, plain(Material.CLOCK, "<aqua><bold>最大波数 (通关条件)</bold></aqua>", List.of(
                "<gray>当前值: <white>" + Zombiedaygame.maxTurns + " 波</white></gray>",
                "",
                "<green>[左键 -1]  [右键 +1]</green>",
                "<yellow>[Shift+左 -5]  [Shift+右 +5]</yellow>"
        )));
        inv.setItem(20, plain(Material.IRON_SWORD, "<aqua><bold>僵尸伤害倍率</bold></aqua>", List.of(
                String.format(Locale.ROOT, "<gray>当前倍率: <white>%.1fx</white></gray>", Zombiedaygame.zombieDamageMultiplier),
                "",
                "<green>[左键 -0.1]  [右键 +0.1]</green>",
                "<yellow>[Shift+左 -0.5]  [Shift+右 +0.5]</yellow>"
        )));
        inv.setItem(21, plain(Material.ROTTEN_FLESH, "<aqua><bold>僵尸生命倍率</bold></aqua>", List.of(
                String.format(Locale.ROOT, "<gray>当前倍率: <white>%.1fx</white></gray>", Zombiedaygame.zombieHealthMultiplier),
                "",
                "<green>[左键 -0.1]  [右键 +0.1]</green>",
                "<yellow>[Shift+左 -0.5]  [Shift+右 +0.5]</yellow>"
        )));
        inv.setItem(22, plain(Material.EMERALD, "<green><bold>区域解锁起始价</bold></green>", List.of(
                "<gray>首个区域需要: <white>" + Zombiedaygame.areaBaseCost + " 货币</white></gray>",
                "<dark_gray>预览: " + previewAreaCosts() + "</dark_gray>",
                "",
                "<green>[左键 -8]  [右键 +8]</green>",
                "<yellow>[Shift+左 -16]  [Shift+右 +16]</yellow>"
        )));
        inv.setItem(23, plain(Material.EMERALD_BLOCK, "<green><bold>区域解锁递增价</bold></green>", List.of(
                "<gray>每解锁一区增加: <white>" + Zombiedaygame.areaStepCost + " 货币</white></gray>",
                "<dark_gray>预览: " + previewAreaCosts() + "</dark_gray>",
                "",
                "<green>[左键 -8]  [右键 +8]</green>",
                "<yellow>[Shift+左 -16]  [Shift+右 +16]</yellow>"
        )));

        // ===== 行 4：战术道具参数 =====
        inv.setItem(27, plain(Material.CAMPFIRE, "<#ff7722><bold>火防线持续时间</bold></#ff7722>", List.of(
                "<gray>当前值: <white>" + Zombiedaygame.campfireDurationSeconds + " 秒</white></gray>",
                "",
                "<green>[左键 -5s]  [右键 +5s]</green>",
                "<yellow>[Shift+左 -10s]  [Shift+右 +10s]</yellow>"
        )));
        inv.setItem(28, plain(Material.DISPENSER, "<#55e6ff><bold>自动炮台持续时间</bold></#55e6ff>", List.of(
                "<gray>当前值: <white>" + Zombiedaygame.turretDurationSeconds + " 秒</white></gray>",
                "",
                "<green>[左键 -5s]  [右键 +5s]</green>",
                "<yellow>[Shift+左 -10s]  [Shift+右 +10s]</yellow>"
        )));
        inv.setItem(29, plain(Material.SPYGLASS, "<#55e6ff><bold>自动炮台射程</bold></#55e6ff>", List.of(
                String.format(Locale.ROOT, "<gray>当前射程: <white>%.1f 格</white></gray>", Zombiedaygame.turretRange),
                "",
                "<green>[左键 -1.0]  [右键 +1.0]</green>",
                "<yellow>[Shift+左 -2.0]  [Shift+右 +2.0]</yellow>"
        )));
        inv.setItem(30, plain(Material.ARROW, "<#55e6ff><bold>自动炮台伤害</bold></#55e6ff>", List.of(
                String.format(Locale.ROOT, "<gray>当前单发伤害: <white>%.1f</white></gray>", Zombiedaygame.turretDamage),
                "",
                "<green>[左键 -1.0]  [右键 +1.0]</green>",
                "<yellow>[Shift+左 -5.0]  [Shift+右 +5.0]</yellow>"
        )));

        // ===== 行 6：工具栏 =====
        inv.setItem(45, plain(Material.GOLDEN_AXE, "<gold><bold>领取选点魔杖</bold></gold>", List.of(
                "<gray>左键方块设定 pos1 / 右键设定 pos2</gray>",
                "<gray>Shift+左键可直接写入当前绑定目标</gray>"
        )));
        PointTarget target = ZombiedayEditorWand.getTarget(viewer.getUniqueId());
        inv.setItem(46, plain(Material.COMPASS, "<yellow><bold>切换魔杖快捷目标</bold></yellow>", List.of(
                "<gray>当前目标: <aqua>" + target.display() + "</aqua></gray>",
                "",
                "<green>[点击] 切换下一个目标</green>"
        )));
        inv.setItem(48, plain(Material.END_ROD, "<aqua><bold>粒子预览所有点位</bold></aqua>", List.of(
                "<gray>持续 10 秒高亮显示全部坐标</gray>"
        )));
        inv.setItem(49, buildHealthCheckItem());
        inv.setItem(50, plain(Material.LIME_DYE, "<green><bold>保存并重载配置</bold></green>", List.of(
                "<gray>写入 zombieday.yml 并刷新商店</gray>"
        )));
        inv.setItem(51, plain(Zombiedaygame.isstart ? Material.REDSTONE_BLOCK : Material.EMERALD_BLOCK,
                Zombiedaygame.isstart ? "<red><bold>结束当前对局</bold></red>" : "<green><bold>开始测试对局</bold></green>",
                List.of(Zombiedaygame.isstart ? "<gray>调用 End.end() 清理并回传</gray>" : "<gray>调用 Start.start() 开局测试</gray>")));
        inv.setItem(53, plain(Material.BARRIER, "<red><bold>关闭菜单</bold></red>", List.of()));
    }

    public static void renderSkyList(Inventory inv) {
        inv.clear();
        ItemStack filler = plain(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray> </dark_gray>", List.of());
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        List<Location> list = Zombiedaygame.zombieskylocs;
        if (list != null) {
            for (int i = 0; i < list.size() && i < 45; i++) {
                Location loc = list.get(i);
                inv.setItem(i, plain(Material.LIME_CONCRETE, "<green>空中刷怪点 #" + (i + 1) + "</green>", List.of(
                        "<gray>坐标: <white>" + formatLoc(loc) + "</white></gray>",
                        "",
                        "<green>[左键] 传送预览</green>",
                        "<red>[右键] 删除此点</red>"
                )));
            }
        }
        inv.setItem(45, plain(Material.EMERALD, "<green><bold>添加当前位置</bold></green>", List.of(
                "<gray>把你站的位置加入空中刷怪点</gray>"
        )));
        inv.setItem(46, plain(Material.GOLDEN_AXE, "<yellow><bold>添加魔杖 pos1</bold></yellow>", List.of(
                "<gray>把选点魔杖的 pos1 加入列表</gray>"
        )));
        inv.setItem(49, plain(Material.TNT, "<red><bold>清空全部空中点</bold></red>", List.of(
                "<gray>当前共 <white>" + (list != null ? list.size() : 0) + "</white> 个</gray>",
                "<red>[Shift+右键] 确认清空</red>"
        )));
        inv.setItem(53, plain(Material.ARROW, "<gold><bold>返回主菜单</bold></gold>", List.of()));
    }

    public static void renderPriceList(Inventory inv) {
        inv.clear();
        ItemStack filler = plain(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray> </dark_gray>", List.of());
        for (int i = 0; i < 27; i++) inv.setItem(i, filler);
        putPriceItem(inv, 10, Material.CAMPFIRE, "<#ff7722><b>火防线价格</b>", Zombiedaygame.priceCampfire, "1~64 货币");
        putPriceItem(inv, 11, Material.COBWEB, "<#d9e6ff><b>减速铁丝网价格</b>", Zombiedaygame.priceCobweb, "1~64 货币");
        putPriceItem(inv, 12, Material.HEAVY_WEIGHTED_PRESSURE_PLATE, "<#ff4444><b>战术地雷价格</b>", Zombiedaygame.priceLandmine, "1~64 货币");
        putPriceItem(inv, 13, Material.FIRE_CHARGE, "<#ff9922><b>燃烧瓶价格</b>", Zombiedaygame.priceMolotov, "1~64 货币");
        putPriceItem(inv, 14, Material.COBBLESTONE_WALL, "<#a8b5c2><b>加固石墙×4价格</b>", Zombiedaygame.priceStoneWall, "1~64 货币");
        putPriceItem(inv, 15, Material.DISPENSER, "<#55e6ff><b>自动炮台价格</b>", Zombiedaygame.priceTurret, "1~128 货币");
        inv.setItem(22, plain(Material.ARROW, "<gold><bold>返回主菜单</bold></gold>", List.of()));
    }

    private static void putPriceItem(Inventory inv, int slot, Material mat, String title, int price, String range) {
        inv.setItem(slot, plain(mat, title, List.of(
                "<gray>当前价格: <green>" + price + " 货币</green></gray>",
                "<dark_gray>范围: " + range + "</dark_gray>",
                "",
                "<green>[左键 -2]  [右键 +2]</green>",
                "<yellow>[Shift+左 -8]  [Shift+右 +8]</yellow>"
        )));
    }

    public static void handleClick(Player player, Inventory inv, int slot, ClickType click) {
        switch (slot) {
            case 0 -> handlePointClick(player, PointTarget.LOBBY, click);
            case 1 -> handlePointClick(player, PointTarget.PREPARE, click);
            case 2 -> handlePointClick(player, PointTarget.RESPAWN, click);
            case 3 -> handlePointClick(player, PointTarget.ZOMBIE1, click);
            case 4 -> handlePointClick(player, PointTarget.ZOMBIE2, click);
            case 6 -> {
                if (click.isRightClick()) {
                    applyPoint(player, PointTarget.ADD_SKY, player.getLocation());
                } else {
                    openSkyList(player);
                    return;
                }
            }
            case 9 -> handlePointClick(player, PointTarget.AREA1, click);
            case 10 -> handlePointClick(player, PointTarget.AREA2, click);
            case 11 -> handlePointClick(player, PointTarget.AREA3, click);
            case 12 -> handlePointClick(player, PointTarget.AREA4, click);
            case 16 -> {
                openPriceList(player);
                return;
            }
            case 18 -> {
                Difficulty[] vals = Difficulty.values();
                Zombiedaygame.difficulty = vals[(Zombiedaygame.difficulty.ordinal() + 1) % vals.length];
                saveConfig();
                playAdjustSound(player, true);
            }
            case 19 -> {
                int delta = click.isShiftClick() ? 5 : 1;
                Zombiedaygame.maxTurns = Math.max(1, Zombiedaygame.maxTurns + (click.isLeftClick() ? -delta : delta));
                saveConfig();
                playAdjustSound(player, !click.isLeftClick());
            }
            case 20 -> {
                double delta = click.isShiftClick() ? 0.5 : 0.1;
                double next = Zombiedaygame.zombieDamageMultiplier + (click.isLeftClick() ? -delta : delta);
                Zombiedaygame.zombieDamageMultiplier = Math.max(0.1, Math.round(next * 10.0) / 10.0);
                saveConfig();
                playAdjustSound(player, !click.isLeftClick());
            }
            case 21 -> {
                double delta = click.isShiftClick() ? 0.5 : 0.1;
                double next = Zombiedaygame.zombieHealthMultiplier + (click.isLeftClick() ? -delta : delta);
                Zombiedaygame.zombieHealthMultiplier = Math.max(0.1, Math.round(next * 10.0) / 10.0);
                saveConfig();
                playAdjustSound(player, !click.isLeftClick());
            }
            case 22 -> {
                int delta = click.isShiftClick() ? 16 : 8;
                Zombiedaygame.areaBaseCost = Math.max(1, Zombiedaygame.areaBaseCost + (click.isLeftClick() ? -delta : delta));
                saveConfig();
                playAdjustSound(player, !click.isLeftClick());
            }
            case 23 -> {
                int delta = click.isShiftClick() ? 16 : 8;
                Zombiedaygame.areaStepCost = Math.max(0, Zombiedaygame.areaStepCost + (click.isLeftClick() ? -delta : delta));
                saveConfig();
                playAdjustSound(player, !click.isLeftClick());
            }
            case 27 -> {
                int delta = click.isShiftClick() ? 10 : 5;
                Zombiedaygame.campfireDurationSeconds = Math.max(5, Zombiedaygame.campfireDurationSeconds + (click.isLeftClick() ? -delta : delta));
                saveConfig();
                playAdjustSound(player, !click.isLeftClick());
            }
            case 28 -> {
                int delta = click.isShiftClick() ? 10 : 5;
                Zombiedaygame.turretDurationSeconds = Math.max(5, Zombiedaygame.turretDurationSeconds + (click.isLeftClick() ? -delta : delta));
                saveConfig();
                playAdjustSound(player, !click.isLeftClick());
            }
            case 29 -> {
                double delta = click.isShiftClick() ? 2.0 : 1.0;
                Zombiedaygame.turretRange = Math.max(4.0, Math.min(40.0, Zombiedaygame.turretRange + (click.isLeftClick() ? -delta : delta)));
                saveConfig();
                playAdjustSound(player, !click.isLeftClick());
            }
            case 30 -> {
                double delta = click.isShiftClick() ? 5.0 : 1.0;
                Zombiedaygame.turretDamage = Math.max(1.0, Zombiedaygame.turretDamage + (click.isLeftClick() ? -delta : delta));
                saveConfig();
                playAdjustSound(player, !click.isLeftClick());
            }
            case 45 -> {
                player.getInventory().addItem(ZombiedayEditorWand.createWand());
                player.sendMessage(MM.deserialize("<green>已发放僵尸末日选点魔杖！</green>"));
            }
            case 46 -> {
                PointTarget next = ZombiedayEditorWand.getTarget(player.getUniqueId()).next();
                ZombiedayEditorWand.setTarget(player.getUniqueId(), next);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.3f);
            }
            case 48 -> {
                previewLocations(player);
                player.closeInventory();
                return;
            }
            case 50 -> {
                saveConfig();
                try {
                    Init.init();
                } catch (IOException e) {
                    player.sendMessage(MM.deserialize("<red>重载失败: " + e.getMessage() + "</red>"));
                    return;
                }
                player.sendMessage(MM.deserialize("<green>配置已保存并重载！</green>"));
            }
            case 51 -> {
                if (Zombiedaygame.isstart) {
                    End.end();
                    player.sendMessage(MM.deserialize("<yellow>已结束当前对局。</yellow>"));
                } else {
                    if (Teammanager.getteamplayer(Teammanager.zombieday_team).isEmpty()) {
                        Teammanager.addPlayerToTeam(Teammanager.zombieday_team, player);
                        player.sendMessage(MM.deserialize("<aqua>队伍为空，已自动将你加入 zombieday_team。</aqua>"));
                    }
                    player.closeInventory();
                    Start.start();
                    if (Zombiedaygame.isstart) {
                        player.sendMessage(MM.deserialize("<green>已开始测试对局。</green>"));
                    } else {
                        player.sendMessage(MM.deserialize("<red>开局失败：请检查队伍人数与出生点配置。</red>"));
                    }
                    return;
                }
            }
            case 53 -> {
                player.closeInventory();
                return;
            }
            default -> {
                return;
            }
        }
        render(inv, player);
    }

    public static void handleSkyListClick(Player player, Inventory inv, int slot, ClickType click) {
        if (slot == 53) {
            open(player);
            return;
        }
        if (slot == 45) {
            applyPoint(player, PointTarget.ADD_SKY, player.getLocation());
            renderSkyList(inv);
            return;
        }
        if (slot == 46) {
            Location pos1 = ZombiedayEditorWand.getPos1(player);
            if (pos1 == null) {
                player.sendMessage(MM.deserialize("<red>请先用选点魔杖左键选择一个方块。</red>"));
                return;
            }
            applyPoint(player, PointTarget.ADD_SKY, pos1);
            renderSkyList(inv);
            return;
        }
        if (slot == 49 && click.isShiftClick() && click.isRightClick()) {
            if (Zombiedaygame.zombieskylocs != null) {
                Zombiedaygame.zombieskylocs.clear();
                saveSkyLocations();
            }
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 0.9f);
            player.sendMessage(MM.deserialize("<yellow>已清空全部空中刷怪点。</yellow>"));
            renderSkyList(inv);
            return;
        }
        List<Location> list = Zombiedaygame.zombieskylocs;
        if (list == null || slot < 0 || slot >= list.size()) return;
        if (click.isRightClick()) {
            list.remove(slot);
            saveSkyLocations();
            player.sendMessage(MM.deserialize("<yellow>已删除空中刷怪点 #" + (slot + 1) + "</yellow>"));
            renderSkyList(inv);
        } else {
            Location loc = list.get(slot);
            if (loc != null && loc.getWorld() != null) {
                player.teleport(loc);
                player.sendMessage(MM.deserialize("<green>已传送至空中刷怪点 #" + (slot + 1) + "</green>"));
            }
        }
    }

    private static void handlePointClick(Player player, PointTarget target, ClickType click) {
        Location current = getPoint(target);
        if (click.isRightClick()) {
            if (current != null && current.getWorld() != null) {
                player.teleport(current);
                player.sendMessage(MM.deserialize("<green>已传送至 " + target.display() + "</green>"));
            } else {
                player.sendMessage(MM.deserialize("<red>该点位尚未有效配置。</red>"));
            }
            return;
        }
        if (click.isShiftClick()) {
            Location pos1 = ZombiedayEditorWand.getPos1(player);
            if (pos1 == null) {
                player.sendMessage(MM.deserialize("<red>请先用选点魔杖左键选取方块作为 pos1。</red>"));
                return;
            }
            applyPoint(player, target, pos1.clone().add(0, 1, 0));
        } else {
            applyPoint(player, target, player.getLocation());
        }
    }

    public static void applyPoint(Player player, PointTarget target, Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        Location saved = loc.clone();
        switch (target) {
            case LOBBY -> Zombiedaygame.lobbyloc = saved;
            case PREPARE -> Zombiedaygame.prepareloc = saved;
            case RESPAWN -> Zombiedaygame.respawnloc = saved;
            case ZOMBIE1 -> Zombiedaygame.zombieloc1 = saved;
            case ZOMBIE2 -> Zombiedaygame.zombieloc2 = saved;
            case AREA1 -> Zombiedaygame.arealoc1 = saved;
            case AREA2 -> Zombiedaygame.arealoc2 = saved;
            case AREA3 -> Zombiedaygame.arealoc3 = saved;
            case AREA4 -> Zombiedaygame.arealoc4 = saved;
            case ADD_SKY -> {
                if (Zombiedaygame.zombieskylocs == null) {
                    Zombiedaygame.zombieskylocs = new ArrayList<>();
                }
                Zombiedaygame.zombieskylocs.add(saved);
                saveSkyLocations();
                player.sendMessage(MM.deserialize("<green>已新增空中刷怪点 #" + Zombiedaygame.zombieskylocs.size()
                        + ": <white>" + formatLoc(saved) + "</white></green>"));
                return;
            }
        }
        saveConfig();
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
        player.sendMessage(MM.deserialize("<green>已设置 <yellow>" + target.display() + "</yellow> 为 <white>"
                + formatLoc(saved) + "</white></green>"));
    }

    public static Location getPoint(PointTarget target) {
        return switch (target) {
            case LOBBY -> Zombiedaygame.lobbyloc;
            case PREPARE -> Zombiedaygame.prepareloc;
            case RESPAWN -> Zombiedaygame.respawnloc;
            case ZOMBIE1 -> Zombiedaygame.zombieloc1;
            case ZOMBIE2 -> Zombiedaygame.zombieloc2;
            case AREA1 -> Zombiedaygame.arealoc1;
            case AREA2 -> Zombiedaygame.arealoc2;
            case AREA3 -> Zombiedaygame.arealoc3;
            case AREA4 -> Zombiedaygame.arealoc4;
            case ADD_SKY -> null;
        };
    }

    public static void handlePriceListClick(Player player, Inventory inv, int slot, ClickType click) {
        if (slot == 22) {
            open(player);
            return;
        }
        int step = click.isShiftClick() ? 8 : 2;
        int delta = click.isLeftClick() ? -step : step;
        switch (slot) {
            case 10 -> Zombiedaygame.priceCampfire = clamp(Zombiedaygame.priceCampfire + delta, 1, 64);
            case 11 -> Zombiedaygame.priceCobweb = clamp(Zombiedaygame.priceCobweb + delta, 1, 64);
            case 12 -> Zombiedaygame.priceLandmine = clamp(Zombiedaygame.priceLandmine + delta, 1, 64);
            case 13 -> Zombiedaygame.priceMolotov = clamp(Zombiedaygame.priceMolotov + delta, 1, 64);
            case 14 -> Zombiedaygame.priceStoneWall = clamp(Zombiedaygame.priceStoneWall + delta, 1, 64);
            case 15 -> Zombiedaygame.priceTurret = clamp(Zombiedaygame.priceTurret + delta, 1, 128);
            default -> {
                return;
            }
        }
        playAdjustSound(player, !click.isLeftClick());
        saveConfig();
        TacticalInv.init();
        BulletInv.init();
        renderPriceList(inv);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static void playAdjustSound(Player player, boolean up) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, up ? 1.3f : 0.9f);
    }

    private static ItemStack buildHealthCheckItem() {
        List<String> missing = new ArrayList<>();
        if (!isConfigured(Zombiedaygame.lobbyloc)) missing.add("大厅回传点 (lobby)");
        if (!isConfigured(Zombiedaygame.prepareloc)) missing.add("准备大厅 (prepareloc)");
        if (!isConfigured(Zombiedaygame.respawnloc)) missing.add("玩家出生点 (respawnloc)");
        if (!isConfigured(Zombiedaygame.zombieloc1)) missing.add("僵尸刷怪点 1 (zombieloc1)");
        if (!isConfigured(Zombiedaygame.zombieloc2)) missing.add("僵尸刷怪点 2 (zombieloc2)");
        if (!isConfigured(Zombiedaygame.arealoc1)) missing.add("区域门 1 (arealoc1)");
        if (!isConfigured(Zombiedaygame.arealoc2)) missing.add("区域门 2 (arealoc2)");
        if (!isConfigured(Zombiedaygame.arealoc3)) missing.add("区域门 3 (arealoc3)");
        if (!isConfigured(Zombiedaygame.arealoc4)) missing.add("区域门 4 (arealoc4)");

        if (missing.isEmpty()) {
            return plain(Material.LIME_CONCRETE, "<green><bold>✔ 配置体检：全部就绪</bold></green>", List.of(
                    "<gray>核心点位与区域门均已有效设置</gray>",
                    "<green>可以直接开局！</green>"
            ));
        }
        List<String> lore = new ArrayList<>();
        lore.add("<red>尚有 <white>" + missing.size() + "</white> 项未设置或位于 (0,0,0):</red>");
        for (String item : missing) {
            lore.add("<gray> - <yellow>" + item + "</yellow></gray>");
        }
        return plain(Material.RED_CONCRETE, "<red><bold>✘ 配置体检：缺少点位</bold></red>", lore);
    }

    public static void saveConfig() {
        if (zombiedayConfiguration == null) return;
        zombiedayConfiguration.set("game.difficulty", Zombiedaygame.difficulty.name());
        zombiedayConfiguration.set("game.max_turns", Zombiedaygame.maxTurns);
        zombiedayConfiguration.set("zombie.damage_multiplier", Zombiedaygame.zombieDamageMultiplier);
        zombiedayConfiguration.set("zombie.health_multiplier", Zombiedaygame.zombieHealthMultiplier);
        zombiedayConfiguration.set("area.base_cost", Zombiedaygame.areaBaseCost);
        zombiedayConfiguration.set("area.step_cost", Zombiedaygame.areaStepCost);
        zombiedayConfiguration.set("tactical.campfire_duration_seconds", Zombiedaygame.campfireDurationSeconds);
        zombiedayConfiguration.set("tactical.turret_duration_seconds", Zombiedaygame.turretDurationSeconds);
        zombiedayConfiguration.set("tactical.turret_range", Zombiedaygame.turretRange);
        zombiedayConfiguration.set("tactical.turret_damage", Zombiedaygame.turretDamage);
        zombiedayConfiguration.set("tactical.price.campfire", Zombiedaygame.priceCampfire);
        zombiedayConfiguration.set("tactical.price.cobweb", Zombiedaygame.priceCobweb);
        zombiedayConfiguration.set("tactical.price.landmine", Zombiedaygame.priceLandmine);
        zombiedayConfiguration.set("tactical.price.molotov", Zombiedaygame.priceMolotov);
        zombiedayConfiguration.set("tactical.price.stone_wall", Zombiedaygame.priceStoneWall);
        zombiedayConfiguration.set("tactical.price.turret", Zombiedaygame.priceTurret);
        zombiedayConfiguration.set("location.lobby", Zombiedaygame.lobbyloc);
        zombiedayConfiguration.set("location.prepareloc", Zombiedaygame.prepareloc);
        zombiedayConfiguration.set("location.respawnloc", Zombiedaygame.respawnloc);
        zombiedayConfiguration.set("location.zombieloc1", Zombiedaygame.zombieloc1);
        zombiedayConfiguration.set("location.zombieloc2", Zombiedaygame.zombieloc2);
        zombiedayConfiguration.set("location.arealoc1", Zombiedaygame.arealoc1);
        zombiedayConfiguration.set("location.arealoc2", Zombiedaygame.arealoc2);
        zombiedayConfiguration.set("location.arealoc3", Zombiedaygame.arealoc3);
        zombiedayConfiguration.set("location.arealoc4", Zombiedaygame.arealoc4);
        writeSkySection();
        flushYaml();
    }

    private static void saveSkyLocations() {
        if (zombiedayConfiguration == null) return;
        writeSkySection();
        flushYaml();
    }

    private static void writeSkySection() {
        int n = 1;
        while (zombiedayConfiguration.contains("location.zombieloc_" + n)) {
            zombiedayConfiguration.set("location.zombieloc_" + n, null);
            n++;
        }
        if (Zombiedaygame.zombieskylocs != null) {
            for (int i = 0; i < Zombiedaygame.zombieskylocs.size(); i++) {
                zombiedayConfiguration.set("location.zombieloc_" + (i + 1), Zombiedaygame.zombieskylocs.get(i));
            }
        }
    }

    private static void flushYaml() {
        try {
            zombiedayConfiguration.save(new File(instance.getDataFolder(), "zombieday.yml"));
        } catch (IOException e) {
            instance.getLogger().warning("保存 zombieday.yml 失败: " + e.getMessage());
        }
    }

    public static void previewLocations(Player player) {
        player.sendMessage(MM.deserialize("<aqua>开始 10 秒点位粒子预览（绿=出生/大厅，红=僵尸点，黄=区域门，紫=空中点）</aqua>"));
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (ticks >= 200 || !player.isOnline()) {
                    cancel();
                    return;
                }
                spawnMarker(player, Zombiedaygame.lobbyloc, Color.AQUA);
                spawnMarker(player, Zombiedaygame.prepareloc, Color.LIME);
                spawnMarker(player, Zombiedaygame.respawnloc, Color.GREEN);
                spawnMarker(player, Zombiedaygame.zombieloc1, Color.RED);
                spawnMarker(player, Zombiedaygame.zombieloc2, Color.MAROON);
                spawnMarker(player, Zombiedaygame.arealoc1, Color.YELLOW);
                spawnMarker(player, Zombiedaygame.arealoc2, Color.YELLOW);
                spawnMarker(player, Zombiedaygame.arealoc3, Color.YELLOW);
                spawnMarker(player, Zombiedaygame.arealoc4, Color.YELLOW);
                if (Zombiedaygame.zombieskylocs != null) {
                    for (Location loc : Zombiedaygame.zombieskylocs) {
                        spawnMarker(player, loc, Color.FUCHSIA);
                    }
                }
                ticks += 10;
            }
        }.runTaskTimer(instance, 0L, 10L);
    }

    private static void spawnMarker(Player player, Location loc, Color color) {
        if (loc == null || loc.getWorld() != player.getWorld()) return;
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.3f);
        for (double y = 0.2; y <= 3.0; y += 0.7) {
            player.spawnParticle(Particle.DUST, loc.clone().add(0.5, y, 0.5), 2, 0.15, 0.05, 0.15, dust);
        }
    }

    private static void putPoint(Inventory inv, int slot, String title, Location loc, String setKey, List<String> notes) {
        boolean ok = isConfigured(loc);
        List<String> lore = new ArrayList<>();
        lore.add("<gray>当前: <white>" + formatLoc(loc) + "</white></gray>");
        lore.add("<gray>指令: <aqua>/zombieday set " + setKey + "</aqua></gray>");
        lore.addAll(notes.stream().map(s -> "<dark_gray>· " + s + "</dark_gray>").toList());
        lore.add("");
        lore.add("<green>[左键] 设为当前位置</green>");
        lore.add("<yellow>[Shift+左键] 设为魔杖 pos1</yellow>");
        lore.add("<aqua>[右键] 传送预览</aqua>");
        inv.setItem(slot, plain(ok ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                (ok ? "<green>" : "<red>") + "<bold>" + title + "</bold>", lore));
    }

    private static boolean isConfigured(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        return !(loc.getBlockX() == 0 && loc.getBlockY() <= 1 && loc.getBlockZ() == 0);
    }

    private static String formatLoc(Location loc) {
        if (loc == null || loc.getWorld() == null) return "未设置";
        return String.format(Locale.ROOT, "%s (%d, %d, %d)",
                loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    private static String previewAreaCosts() {
        int b = Zombiedaygame.areaBaseCost;
        int s = Zombiedaygame.areaStepCost;
        return b + "→" + (b + s) + "→" + (b + 2 * s) + "→" + (b + 3 * s);
    }

    private static ItemStack plain(Material mat, String name, List<String> lore) {
        ItemStack stack = new ItemStack(mat);
        Component nameComp = MM.deserialize(name).decoration(TextDecoration.ITALIC, false);
        stack.setData(DataComponentTypes.ITEM_NAME, nameComp);
        if (!lore.isEmpty()) {
            List<Component> lines = lore.stream()
                    .map(s -> MM.deserialize(s).decoration(TextDecoration.ITALIC, false))
                    .toList();
            stack.setData(DataComponentTypes.LORE, ItemLore.lore(lines));
        }
        return stack;
    }
}
