package com.mlc.mlcgames.sandgame.menus;

import com.mlc.mlcgames.Mlcgames;
import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.gamephase.sandgameinit;
import com.mlc.mlcgames.sandgame.gamephase.start;
import com.mlc.mlcgames.sandgame.items.itemmanager;
import com.mlc.mlcgames.sandgame.items.shopmenuitem;
import com.mlc.mlcgames.sandgame.managers.DeviceManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

/**
 * 仿 Clash MapEditorGui 风格的 54 格沙子游戏可视化配置菜单（/sandgame config）。
 * - LIME_CONCRETE（绿色混凝土）= 配置有效
 * - RED_CONCRETE（红色混凝土）= 缺失/重合/有误
 * - 支持直接点击设置点位、右键传送、左右键实时微调数值并立即保存到 sandgame.yml
 * - 内置商店价格编辑子菜单
 */
public final class SandGameConfigGui {

    private static final String[] LOC_KEYS = {
            "ready_loc", "team_1_loc", "team_2_loc",
            "team_1_sand_loc", "team_2_sand_loc", "spawn_loc",
            "item_spawn_loc_1", "item_spawn_loc_2",
            "money_spawn_loc_1", "money_spawn_loc_2", "money_spawn_loc_3", "money_spawn_loc_4"
    };

    private static final Map<Integer, String> LOC_SLOTS = Map.ofEntries(
            Map.entry(0, "ready_loc"),
            Map.entry(1, "team_1_loc"),
            Map.entry(2, "team_2_loc"),
            Map.entry(3, "team_1_sand_loc"),
            Map.entry(4, "team_2_sand_loc"),
            Map.entry(5, "spawn_loc"),
            Map.entry(6, "item_spawn_loc_1"),
            Map.entry(7, "item_spawn_loc_2"),
            Map.entry(9, "money_spawn_loc_1"),
            Map.entry(10, "money_spawn_loc_2"),
            Map.entry(11, "money_spawn_loc_3"),
            Map.entry(12, "money_spawn_loc_4")
    );

    private static final Map<String, String> LOC_LABELS = Map.ofEntries(
            Map.entry("ready_loc", "准备区出生点"),
            Map.entry("team_1_loc", "红队出生点"),
            Map.entry("team_2_loc", "蓝队出生点"),
            Map.entry("team_1_sand_loc", "红队沙库点"),
            Map.entry("team_2_sand_loc", "蓝队沙库点"),
            Map.entry("spawn_loc", "中央金沙刷新点"),
            Map.entry("item_spawn_loc_1", "道具生成点 1"),
            Map.entry("item_spawn_loc_2", "道具生成点 2"),
            Map.entry("money_spawn_loc_1", "绿宝石币点 1"),
            Map.entry("money_spawn_loc_2", "绿宝石币点 2"),
            Map.entry("money_spawn_loc_3", "绿宝石币点 3"),
            Map.entry("money_spawn_loc_4", "绿宝石币点 4")
    );

    public static final class ConfigHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }

    public static final class PriceHolder implements InventoryHolder {
        private Inventory inventory;
        public final Map<Integer, String> slotToItemId = new HashMap<>();

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }

    private SandGameConfigGui() {}

    public static void open(Player player) {
        ConfigHolder holder = new ConfigHolder();
        Inventory inv = Bukkit.createInventory(holder, 54,
                miniMessage.deserialize("<gold><b>沙子游戏配置菜单</b> <dark_gray>| <gray>sandgame.yml"));
        holder.setInventory(inv);
        render(inv);
        player.openInventory(inv);
    }

    public static void openPrices(Player player) {
        PriceHolder holder = new PriceHolder();
        Inventory inv = Bukkit.createInventory(holder, 54,
                miniMessage.deserialize("<gold><b>商店价格编辑</b> <dark_gray>| <gray>左/右 ±10 · Shift ±100"));
        holder.setInventory(inv);
        renderPrices(inv, holder);
        player.openInventory(inv);
    }

    public static void render(Inventory inv) {
        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        // 第 1 行 & 第 2 行前 4 格：12 个场地核心点位（绿=有效，红=缺失或关键点位重合）
        for (Map.Entry<Integer, String> e : LOC_SLOTS.entrySet()) {
            String key = e.getValue();
            Location loc = getLoc(key);
            String issue = locationIssue(key, loc);
            boolean ok = issue == null;
            List<String> lore = new ArrayList<>();
            lore.add("<gray>配置键: <white>" + key);
            lore.add("<gray>当前位置: " + formatLoc(loc));
            if (!ok) {
                lore.add("<red>⚠ " + issue);
            }
            lore.add("");
            lore.add("<green>[左键 设为当前脚下位置并保存]");
            lore.add("<aqua>[右键 / Shift+左键 传送至该点]");
            inv.setItem(e.getKey(), item(ok ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                    (ok ? "<green><b>" : "<red><b>") + LOC_LABELS.getOrDefault(key, key), lore));
        }

        // 第 2 行右侧：对局节奏
        var c = Sandgame.config;
        inv.setItem(14, item(Material.CLOCK, "<gold><b>补给刷新周期</b>", List.of(
                "<gray>当前: <yellow>" + c.countdown + " 秒",
                "", "<green>[左键 -5s]  [右键 +5s]", "<yellow>[Shift 重置 30s]"
        )));
        inv.setItem(15, item(Material.SAND, "<#e6c35c><b>每队初始沙子</b>", List.of(
                "<gray>当前: <yellow>" + c.initialSand + " 个",
                "", "<green>[左键 -1]  [右键 +1]", "<yellow>[Shift 重置 10]"
        )));
        inv.setItem(16, item(Material.BELL, "<yellow><b>开局倒计时</b>", List.of(
                "<gray>当前: <yellow>" + c.startCountdownSeconds + " 秒",
                "", "<green>[左键 -1s]  [右键 +1s]", "<yellow>[Shift 切换 0/3s]"
        )));
        inv.setItem(17, item(Material.PLAYER_HEAD, "<aqua><b>每队最少人数</b>", List.of(
                "<gray>当前: <white>" + c.minPlayersPerTeam + " 人",
                "", "<green>[左键 -1]  [右键 +1]"
        )));

        // 第 3 行：经济平衡与设备限制
        inv.setItem(18, item(Material.GOLD_NUGGET, "<gold><b>每秒被动金币</b>", List.of(
                "<gray>当前: <yellow>+" + c.incomePerSecond + " /s",
                "", "<green>[左键 -1]  [右键 +1]"
        )));
        inv.setItem(19, item(Material.EMERALD, "<green><b>绿宝石币面值</b>", List.of(
                "<gray>当前: <yellow>" + c.emeraldValue + " 金币",
                "", "<green>[左键 -5]  [右键 +5]"
        )));
        inv.setItem(20, item(Material.IRON_SWORD, "<red><b>击杀赏金</b>", List.of(
                "<gray>当前: <yellow>" + c.killReward + " 金币",
                "", "<green>[左键 -10]  [右键 +10]"
        )));
        inv.setItem(21, item(Material.YELLOW_DYE, "<gold><b>交沙单价奖励</b>", List.of(
                "<gray>当前: <yellow>" + c.deliverRewardPerSand + " 金币/个",
                "", "<green>[左键 -5]  [右键 +5]"
        )));
        inv.setItem(22, item(Material.GOLD_INGOT, "<yellow><b>偷沙奖励</b>", List.of(
                "<gray>当前: <yellow>" + c.stealReward + " 金币",
                "", "<green>[左键 -10]  [右键 +10]"
        )));
        inv.setItem(23, item(Material.EMERALD_BLOCK, "<green><b>金币生成器间隔</b>", List.of(
                "<gray>普通: <yellow>" + c.coinGenInterval + "s <dark_gray>| <gray>加速: <aqua>" + c.coinGenFastInterval + "s",
                "", "<green>[左键 普通 -1s]  [右键 普通 +1s]", "<yellow>[Shift+左 加速 -1s]  [Shift+右 加速 +1s]"
        )));
        inv.setItem(24, item(Material.SANDSTONE, "<#e6c35c><b>沙子生成器每队限额</b>", List.of(
                "<gray>当前: <yellow>" + c.maxSandGenPerTeam + " 台/队",
                "", "<green>[左键 -1]  [右键 +1]"
        )));
        inv.setItem(25, item(Material.OBSIDIAN, "<dark_purple><b>每队设备总上限</b>", List.of(
                "<gray>当前: <yellow>" + c.maxDevicesPerTeam + " 台/队",
                "", "<green>[左键 -1]  [右键 +1]"
        )));
        inv.setItem(26, item(Material.BARRIER, "<red><b>设备禁放区半径</b>", List.of(
                String.format(Locale.ROOT, "<gray>当前: <yellow>%.1f 格", c.deviceNoPlaceRadius),
                "<dark_gray>覆盖出生点/沙库/刷沙点/道具点",
                "", "<green>[左键 -0.5]  [右键 +0.5]"
        )));

        // 第 4 行：偷沙、战斗、重连与规则
        inv.setItem(27, item(Material.HOPPER, "<gold><b>偷沙所需时间</b>", List.of(
                String.format(Locale.ROOT, "<gray>当前: <yellow>%.1f 秒 <dark_gray>(%d tick)", c.stealTicks / 20.0, c.stealTicks),
                "", "<green>[左键 -0.5s]  [右键 +0.5s]"
        )));
        inv.setItem(28, toggleItem("受击打断偷沙", c.stealInterruptOnDamage, "被敌方攻击时立即清空偷沙进度"));
        inv.setItem(29, item(Material.SUGAR, "<aqua><b>多人协同偷沙加速</b>", List.of(
                String.format(Locale.ROOT, "<gray>每多 1 名队友: <yellow>%.2fx <dark_gray>(上限 2.5x)", c.stealCoopMultiplier),
                "", "<green>[左键 -0.25x]  [右键 +0.25x]"
        )));
        inv.setItem(30, item(Material.TOTEM_OF_UNDYING, "<green><b>复活与无敌保护</b>", List.of(
                "<gray>复活等待: <yellow>" + c.respawnSeconds + "s <dark_gray>| <gray>无敌保护: <aqua>" + c.respawnProtectionSeconds + "s",
                "", "<green>[左键 复活 -1s]  [右键 复活 +1s]", "<yellow>[Shift+左 保护 -1s]  [Shift+右 保护 +1s]"
        )));
        inv.setItem(31, item(Material.ENDER_EYE, "<aqua><b>断线重连宽限期</b>", List.of(
                "<gray>当前: <yellow>" + c.reconnectGraceSeconds + " 秒 <dark_gray>(0=掉线即离队)",
                "", "<green>[左键 -5s]  [右键 +5s]", "<yellow>[Shift 重置 20s]"
        )));
        inv.setItem(32, item(Material.POTION, "<#d580ff><b>隐身破除规则</b>", List.of(
                "<gray>攻击破隐: " + onOff(c.invisBreakOnAttack),
                "<gray>受击破隐: " + onOff(c.invisBreakOnDamaged),
                "", "<green>[左键 切换攻击破隐]", "<yellow>[右键 切换受击破隐]"
        )));
        inv.setItem(33, item(Material.TNT, "<red><b>拆迁炸弹规则</b>", List.of(
                String.format(Locale.ROOT, "<gray>爆炸半径: <yellow>%.1f 格", c.bombRadius),
                "<gray>友伤己方设备: " + onOff(c.bombFriendlyFire),
                "<gray>未命中不消耗: " + onOff(c.bombRequireTarget),
                "", "<green>[左键 切换友伤]  [右键 切换未命中保留]"
        )));
        inv.setItem(34, item(Material.BOW, "<gold><b>防御塔数值</b>", List.of(
                String.format(Locale.ROOT, "<gray>射程: <aqua>%.1fm <dark_gray>| <gray>基础伤害: <yellow>%.0f <dark_gray>| <gray>强化: <red>%.0f",
                        c.towerRange, c.towerDamage, c.towerUpgradedDamage),
                "", "<green>[左键 射程 -0.5]  [右键 射程 +0.5]", "<yellow>[Shift+左 基础伤 -1]  [Shift+右 基础伤 +1]"
        )));
        inv.setItem(35, item(Material.EMERALD_ORE, "<green><b>编辑商店价格</b>", List.of(
                "<gray>点击打开全商品价格微调子菜单",
                "<dark_gray>修改后自动保存并重建商店菜单",
                "", "<green>▶ 点击进入"
        )));

        // 第 5 行：建筑涨价与常用开关
        inv.setItem(36, item(Material.GOLD_BLOCK, "<gold><b>建筑递增涨价</b>", List.of(
                String.format(Locale.ROOT, "<gray>每次涨价幅度: <yellow>+%.0f%% <dark_gray>(0%%=关闭)", c.devicePriceStepPercent),
                "<gray>包含升级插件: " + onOff(c.devicePriceIncludeUpgrades),
                "<dark_gray>作用于金沙与金币/沙子生成器（防御塔保持固定价）",
                "<dark_gray>按本队本局购买次数累计计算",
                "", "<green>[左键 -10%]  [右键 +10%]", "<yellow>[Shift+左 切换包含插件]  [Shift+右 重置50%]"
        )));
        inv.setItem(37, toggleItem("死亡掉落金沙", c.dropSandOnDeath, "阵亡时是否把背包金沙掉落地面"));
        inv.setItem(38, toggleItem("死亡保留基础装备", c.keepBaseItemsOnDeath, "复活时自动兜底木剑/弓/队盔"));
        inv.setItem(39, toggleItem("沙子游戏免疫摔落", c.disableFallDamage, "仅取消玩家事件，不改全局 gamerule"));
        inv.setItem(40, toggleItem("开局自动均衡分队", c.autoBalanceOnStart, "将准备区玩家均分至人数较少队伍"));
        inv.setItem(41, toggleItem("允许 /sandgame shop", c.allowShopCommandInGame, "关闭时仅能在场内木桶打开商店"));
        inv.setItem(42, toggleItem("右键投掷器选队", c.dropperOpensTeamMenu, "准备区右键投掷器直接打开选队菜单"));
        inv.setItem(43, item(Material.SPYGLASS, "<yellow><b>道具检测半径</b>", List.of(
                String.format(Locale.ROOT, "<gray>未拾取检测半径: <yellow>%.1f 格", c.itemSpawnCheckRadius),
                "<gray>沙库互动半径: <aqua>" + String.format(Locale.ROOT, "%.1f 格", c.sandBaseRadius),
                "", "<green>[左键 道具检测 -0.5]  [右键 +0.5]"
        )));

        // 第 6 行：底部工具栏（对齐 Clash MapEditorGui）
        inv.setItem(45, item(Material.ENDER_PEARL, "<aqua><b>传送到准备区</b>", List.of("<gray>前往 ready_loc")));
        inv.setItem(47, item(Material.LAVA_BUCKET, "<red><b>清理旧机器与全息</b>", List.of(
                "<gray>扫描当前周围 120 格旧版残留机器",
                "<dark_gray>含无标签悬浮方块可执行 /sandgame clearold all"
        )));

        List<String> issues = collectIssues();
        boolean allOk = issues.isEmpty();
        List<String> statusLore = new ArrayList<>();
        statusLore.add("<gray>当前阶段: <white>" + Sandgame.phase);
        statusLore.add("<gray>红队: <red>" + Teammanager.getteamplayer(Teammanager.sandgame_team_1).size()
                + " <dark_gray>| <gray>蓝队: <blue>" + Teammanager.getteamplayer(Teammanager.sandgame_team_2).size()
                + " <dark_gray>| <gray>待选: <yellow>" + Teammanager.getteamplayer(Teammanager.sandgame_prepareteam).size());
        if (allOk) {
            statusLore.add("<green>✔ 全部核心点位检查通过！");
        } else {
            statusLore.add("<red>⚠ 发现 " + issues.size() + " 个配置问题:");
            for (String s : issues) statusLore.add("<red> • " + s);
        }
        inv.setItem(49, item(allOk ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                allOk ? "<green><b>配置状态：就绪</b>" : "<red><b>配置状态：待完善</b>", statusLore));

        inv.setItem(50, item(Material.SUNFLOWER, "<yellow><b>刷新菜单</b>", List.of("<gray>重新读取当前状态")));
        inv.setItem(51, item(Material.RECOVERY_COMPASS, "<aqua><b>重载配置文件</b>", List.of("<gray>执行 /sandgame reload 并自动补全缺失键")));
        inv.setItem(52, item(Material.EMERALD, "<green><b>立即开始对局</b>", List.of("<gray>左键正常检查开局 | Shift+左键强制开局")));
        inv.setItem(53, item(Material.BARRIER, "<red><b>关闭菜单</b>", List.of()));
    }

    public static void renderPrices(Inventory inv, PriceHolder holder) {
        holder.slotToItemId.clear();
        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        int[] slots = {
                10, 11, 12, 13, 14, 15, 16,
                19, 20, 21, 22, 23, 24, 25,
                28, 29, 30, 31, 32, 33, 34,
                37, 38, 39, 40, 41, 42
        };
        int idx = 0;
        for (shopmenuitem.ShopEntry entry : shopmenuitem.entries) {
            if (idx >= slots.length) break;
            int slot = slots[idx++];
            int price = entry.price();
            ItemStack display = entry.baseItem().clone();
            display.editMeta(meta -> {
                List<Component> lore = new ArrayList<>();
                lore.add(miniMessage.deserialize("<!i><gray>商品 ID: <white>" + entry.id()));
                lore.add(miniMessage.deserialize("<!i><gray>当前价格: <yellow><b>" + price + " <gray>金币"));
                lore.add(Component.empty());
                lore.add(miniMessage.deserialize("<!i><green>[左键 -10]  [右键 +10]"));
                lore.add(miniMessage.deserialize("<!i><yellow>[Shift+左 -100]  [Shift+右 +100]"));
                meta.lore(lore);
            });
            holder.slotToItemId.put(slot, entry.id());
            inv.setItem(slot, display);
        }

        inv.setItem(48, item(Material.ARROW, "<yellow><b>返回主配置菜单</b>", List.of()));
        inv.setItem(49, item(Material.BARRIER, "<red><b>关闭菜单</b>", List.of()));
    }

    public static void handleClick(Player player, Inventory inv, ConfigHolder holder, int slot, ClickType click) {
        boolean right = click.isRightClick();
        boolean shift = click.isShiftClick();
        var c = Sandgame.config;
        boolean changed = false;

        if (LOC_SLOTS.containsKey(slot)) {
            String key = LOC_SLOTS.get(slot);
            if (right || shift) {
                Location target = getLoc(key);
                if (target != null && target.getWorld() != null) {
                    player.closeInventory();
                    player.teleport(target);
                    player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
                    player.sendMessage(miniMessage.deserialize("<green>已传送至点位 <yellow>" + key));
                } else {
                    player.sendMessage(miniMessage.deserialize("<red>该点位尚未有效配置。"));
                }
                return;
            }
            setLoc(key, player.getLocation().clone());
            try {
                sandgameinit.saveLocation(key, player.getLocation().clone());
                player.sendMessage(miniMessage.deserialize("<green>已设置点位 <yellow>" + key + " <gray>("
                        + player.getWorld().getName() + " " + player.getLocation().getBlockX() + ","
                        + player.getLocation().getBlockY() + "," + player.getLocation().getBlockZ() + ")"));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.9f, 1.4f);
            } catch (IOException ex) {
                player.sendMessage(miniMessage.deserialize("<red>保存点位失败: " + ex.getMessage()));
            }
            render(inv);
            return;
        }

        switch (slot) {
            case 14 -> { c.countdown = shift ? 30 : clampInt(c.countdown + (right ? 5 : -5), 5, 300); changed = true; }
            case 15 -> { c.initialSand = shift ? 10 : clampInt(c.initialSand + (right ? 1 : -1), 1, 100); changed = true; }
            case 16 -> { c.startCountdownSeconds = shift ? (c.startCountdownSeconds == 0 ? 3 : 0) : clampInt(c.startCountdownSeconds + (right ? 1 : -1), 0, 15); changed = true; }
            case 17 -> { c.minPlayersPerTeam = clampInt(c.minPlayersPerTeam + (right ? 1 : -1), 0, 20); changed = true; }
            case 18 -> { c.incomePerSecond = clampInt(c.incomePerSecond + (right ? 1 : -1), 0, 100); changed = true; }
            case 19 -> { c.emeraldValue = clampInt(c.emeraldValue + (right ? 5 : -5), 5, 500); changed = true; }
            case 20 -> { c.killReward = clampInt(c.killReward + (right ? 10 : -10), 0, 1000); changed = true; }
            case 21 -> { c.deliverRewardPerSand = clampInt(c.deliverRewardPerSand + (right ? 5 : -5), 0, 500); changed = true; }
            case 22 -> { c.stealReward = clampInt(c.stealReward + (right ? 10 : -10), 0, 1000); changed = true; }
            case 23 -> {
                if (shift) {
                    c.coinGenFastInterval = clampInt(c.coinGenFastInterval + (right ? 1 : -1), 1, 30);
                } else {
                    c.coinGenInterval = clampInt(c.coinGenInterval + (right ? 1 : -1), 1, 60);
                }
                changed = true;
            }
            case 24 -> { c.maxSandGenPerTeam = clampInt(c.maxSandGenPerTeam + (right ? 1 : -1), 1, 10); changed = true; }
            case 25 -> { c.maxDevicesPerTeam = clampInt(c.maxDevicesPerTeam + (right ? 1 : -1), 1, 30); changed = true; }
            case 26 -> { c.deviceNoPlaceRadius = clampDouble(c.deviceNoPlaceRadius + (right ? 0.5 : -0.5), 0.0, 12.0); changed = true; }
            case 27 -> { c.stealTicks = clampInt(c.stealTicks + (right ? 10 : -10), 10, 200); changed = true; }
            case 28 -> { c.stealInterruptOnDamage = !c.stealInterruptOnDamage; changed = true; }
            case 29 -> { c.stealCoopMultiplier = clampDouble(c.stealCoopMultiplier + (right ? 0.25 : -0.25), 1.0, 3.0); changed = true; }
            case 30 -> {
                if (shift) {
                    c.respawnProtectionSeconds = clampInt(c.respawnProtectionSeconds + (right ? 1 : -1), 0, 10);
                } else {
                    c.respawnSeconds = clampInt(c.respawnSeconds + (right ? 1 : -1), 1, 30);
                }
                changed = true;
            }
            case 31 -> { c.reconnectGraceSeconds = shift ? 20 : clampInt(c.reconnectGraceSeconds + (right ? 5 : -5), 0, 120); changed = true; }
            case 32 -> {
                if (right) c.invisBreakOnDamaged = !c.invisBreakOnDamaged;
                else c.invisBreakOnAttack = !c.invisBreakOnAttack;
                changed = true;
            }
            case 33 -> {
                if (right) c.bombRequireTarget = !c.bombRequireTarget;
                else c.bombFriendlyFire = !c.bombFriendlyFire;
                changed = true;
            }
            case 34 -> {
                if (shift) {
                    c.towerDamage = clampDouble(c.towerDamage + (right ? 1.0 : -1.0), 1.0, 30.0);
                    if (c.towerUpgradedDamage < c.towerDamage) c.towerUpgradedDamage = c.towerDamage;
                } else {
                    c.towerRange = clampDouble(c.towerRange + (right ? 0.5 : -0.5), 2.0, 15.0);
                }
                changed = true;
            }
            case 35 -> { openPrices(player); return; }
            case 36 -> {
                if (shift) {
                    if (right) c.devicePriceStepPercent = 50.0;
                    else c.devicePriceIncludeUpgrades = !c.devicePriceIncludeUpgrades;
                } else {
                    c.devicePriceStepPercent = clampDouble(c.devicePriceStepPercent + (right ? 10.0 : -10.0), 0.0, 500.0);
                }
                changed = true;
            }
            case 37 -> { c.dropSandOnDeath = !c.dropSandOnDeath; changed = true; }
            case 38 -> { c.keepBaseItemsOnDeath = !c.keepBaseItemsOnDeath; changed = true; }
            case 39 -> { c.disableFallDamage = !c.disableFallDamage; changed = true; }
            case 40 -> { c.autoBalanceOnStart = !c.autoBalanceOnStart; changed = true; }
            case 41 -> { c.allowShopCommandInGame = !c.allowShopCommandInGame; changed = true; }
            case 42 -> { c.dropperOpensTeamMenu = !c.dropperOpensTeamMenu; changed = true; }
            case 43 -> { c.itemSpawnCheckRadius = clampDouble(c.itemSpawnCheckRadius + (right ? 0.5 : -0.5), 0.8, 6.0); changed = true; }
            case 45 -> {
                player.closeInventory();
                if (Sandgame.ready_loc != null && Sandgame.ready_loc.getWorld() != null) {
                    player.teleport(Sandgame.ready_loc);
                    player.sendMessage(miniMessage.deserialize("<green>已传送至准备区。"));
                }
                return;
            }
            case 47 -> {
                int tagged = DeviceManager.removeTaggedDeviceEntities();
                Sandgame.clearArenaHolograms();
                int legacy = DeviceManager.purgeLegacyDevicesAndHolograms(player.getLocation(), 120.0, false);
                player.sendMessage(miniMessage.deserialize("<green>已清理带标签残留 <yellow>" + tagged + " <green>个，旧版机器/全息 <yellow>" + legacy + " <green>个。"));
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.2f);
                render(inv);
                return;
            }
            case 49, 50 -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
                render(inv);
                return;
            }
            case 51 -> {
                try {
                    int merged = sandgameinit.initWithReport();
                    player.sendMessage(miniMessage.deserialize("<green>配置已重载！" + (merged > 0 ? " 已自动补充 <yellow>" + merged + " <green>个新配置项。" : "")));
                    player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
                } catch (IOException ex) {
                    player.sendMessage(miniMessage.deserialize("<red>重载失败: " + ex.getMessage()));
                }
                render(inv);
                return;
            }
            case 52 -> {
                player.closeInventory();
                start.StartResult res = start.startgame(shift);
                player.sendMessage(switch (res) {
                    case ALREADY_RUNNING -> miniMessage.deserialize("<yellow>沙子游戏已在运行或倒计时中。");
                    case NOT_ENOUGH_PLAYERS -> miniMessage.deserialize("<red>人数不足，无法开局！（可 Shift+点击强制开局）");
                    case COUNTDOWN_STARTED -> miniMessage.deserialize("<green>已启动开局倒计时！");
                    case STARTED -> miniMessage.deserialize("<green>沙子游戏已开始！");
                });
                return;
            }
            case 53 -> { player.closeInventory(); return; }
            default -> { return; }
        }

        if (changed) {
            saveConfigToDisk(player);
            // 设备描述与商店物品里引用了配置数值，实时重建
            shopmenuitem.init();
            ShopMenu.init();
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, right ? 1.3f : 0.9f);
            render(inv);
        }
    }

    public static void handlePriceClick(Player player, Inventory inv, PriceHolder holder, int slot, ClickType click) {
        if (slot == 48) {
            open(player);
            return;
        }
        if (slot == 49) {
            player.closeInventory();
            return;
        }
        String itemId = holder.slotToItemId.get(slot);
        if (itemId == null) return;
        int step = click.isShiftClick() ? 100 : 10;
        int delta = click.isRightClick() ? step : -step;
        int current = Sandgame.config.priceOf(itemId, 100);
        int next = Math.max(0, current + delta);
        Sandgame.config.prices.put(itemId, next);
        saveConfigToDisk(player);
        shopmenuitem.init();
        ShopMenu.init();
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, click.isRightClick() ? 1.3f : 0.9f);
        renderPrices(inv, holder);
    }

    private static void saveConfigToDisk(Player player) {
        try {
            Sandgame.config.saveTo(Mlcgames.sandgameConfiguration);
            Mlcgames.sandgameConfiguration.save(new File(instance.getDataFolder(), "sandgame.yml"));
        } catch (IOException ex) {
            player.sendMessage(miniMessage.deserialize("<red>保存 sandgame.yml 失败: " + ex.getMessage()));
        }
    }

    private static List<String> collectIssues() {
        List<String> issues = new ArrayList<>();
        for (String key : LOC_KEYS) {
            String err = locationIssue(key, getLoc(key));
            if (err != null) issues.add(LOC_LABELS.getOrDefault(key, key) + ": " + err);
        }
        return issues;
    }

    private static String locationIssue(String key, Location loc) {
        if (loc == null || loc.getWorld() == null) return "未配置或世界未加载";
        if (key.equals("team_1_sand_loc") && sameBlock(loc, Sandgame.team_2_sand_loc)) return "与蓝队沙库重合";
        if (key.equals("team_2_sand_loc") && sameBlock(loc, Sandgame.team_1_sand_loc)) return "与红队沙库重合";
        if (key.equals("team_1_loc") && sameBlock(loc, Sandgame.team_2_loc)) return "与蓝队出生点重合";
        if (key.equals("team_2_loc") && sameBlock(loc, Sandgame.team_1_loc)) return "与红队出生点重合";
        if (key.equals("item_spawn_loc_1") && sameBlock(loc, Sandgame.item_spawn_loc_2)) return "与道具点 2 重合";
        if (key.equals("item_spawn_loc_2") && sameBlock(loc, Sandgame.item_spawn_loc_1)) return "与道具点 1 重合";
        return null;
    }

    private static boolean sameBlock(Location a, Location b) {
        if (a == null || b == null || a.getWorld() == null || b.getWorld() == null) return false;
        return a.getWorld().equals(b.getWorld())
                && a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ();
    }

    private static String formatLoc(Location loc) {
        if (loc == null || loc.getWorld() == null) return "<red>未设置";
        return "<white>" + loc.getWorld().getName() + " " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
    }

    private static Location getLoc(String key) {
        return switch (key) {
            case "ready_loc" -> Sandgame.ready_loc;
            case "team_1_loc" -> Sandgame.team_1_loc;
            case "team_2_loc" -> Sandgame.team_2_loc;
            case "team_1_sand_loc" -> Sandgame.team_1_sand_loc;
            case "team_2_sand_loc" -> Sandgame.team_2_sand_loc;
            case "spawn_loc" -> Sandgame.sand_spawn_loc;
            case "item_spawn_loc_1" -> Sandgame.item_spawn_loc_1;
            case "item_spawn_loc_2" -> Sandgame.item_spawn_loc_2;
            case "money_spawn_loc_1" -> Sandgame.money_spawn_loc_1;
            case "money_spawn_loc_2" -> Sandgame.money_spawn_loc_2;
            case "money_spawn_loc_3" -> Sandgame.money_spawn_loc_3;
            case "money_spawn_loc_4" -> Sandgame.money_spawn_loc_4;
            default -> null;
        };
    }

    private static void setLoc(String key, Location loc) {
        switch (key) {
            case "ready_loc" -> Sandgame.ready_loc = loc;
            case "team_1_loc" -> Sandgame.team_1_loc = loc;
            case "team_2_loc" -> Sandgame.team_2_loc = loc;
            case "team_1_sand_loc" -> Sandgame.team_1_sand_loc = loc;
            case "team_2_sand_loc" -> Sandgame.team_2_sand_loc = loc;
            case "spawn_loc" -> Sandgame.sand_spawn_loc = loc;
            case "item_spawn_loc_1" -> Sandgame.item_spawn_loc_1 = loc;
            case "item_spawn_loc_2" -> Sandgame.item_spawn_loc_2 = loc;
            case "money_spawn_loc_1" -> Sandgame.money_spawn_loc_1 = loc;
            case "money_spawn_loc_2" -> Sandgame.money_spawn_loc_2 = loc;
            case "money_spawn_loc_3" -> Sandgame.money_spawn_loc_3 = loc;
            case "money_spawn_loc_4" -> Sandgame.money_spawn_loc_4 = loc;
        }
    }

    private static ItemStack toggleItem(String name, boolean value, String desc) {
        return item(value ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                (value ? "<green><b>" : "<red><b>") + name + ": " + (value ? "开" : "关"),
                List.of("<gray>" + desc, "", "<green>▶ 点击切换"));
    }

    private static String onOff(boolean value) {
        return value ? "<green>开" : "<red>关";
    }

    private static ItemStack item(Material mat, String name, List<String> loreLines) {
        ItemStack stack = new ItemStack(mat);
        stack.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i>" + name));
            if (!loreLines.isEmpty()) {
                meta.lore(loreLines.stream().map(line -> miniMessage.deserialize("<!i>" + line)).toList());
            }
        });
        return stack;
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clampDouble(double v, double min, double max) {
        double rounded = Math.round(v * 100.0) / 100.0;
        return Math.max(min, Math.min(max, rounded));
    }
}
