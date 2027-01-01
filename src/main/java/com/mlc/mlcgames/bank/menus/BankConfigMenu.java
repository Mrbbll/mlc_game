package com.mlc.mlcgames.bank.menus;

import com.mlc.mlcgames.bank.Bankgamesidebar;
import com.mlc.mlcgames.bank.utils.Bankgameinit;
import com.mlc.mlcgames.bank.utils.Fillutils;
import com.mlc.mlcgames.bank.utils.Gamemode;
import com.mlc.mlcgames.bank.utils.end.Endgame;
import com.mlc.mlcgames.bank.utils.prepare.Gameprepare;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.fileConfiguration;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class BankConfigMenu {

    public enum Page {
        MAIN,
        LOCATIONS
    }

    public static class BankConfigHolder implements InventoryHolder {
        private final Page page;
        private Inventory inventory;

        public BankConfigHolder(Page page) {
            this.page = page;
        }

        public Page getPage() {
            return page;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    public static boolean hasAdminPermission(Player player) {
        return player.isOp() || player.hasPermission("mlcgames.bankgame.admin");
    }

    public static void openMainMenu(Player player) {
        if (!hasAdminPermission(player)) {
            player.sendMessage(miniMessage.deserialize("<red>你没有权限打开抢银行配置菜单！"));
            return;
        }
        BankConfigHolder holder = new BankConfigHolder(Page.MAIN);
        Inventory inv = Bukkit.createInventory(holder, 54, miniMessage.deserialize("<b><#ffd24c>抢银行 · 游戏内配置中心"));
        holder.setInventory(inv);

        fillBorder(inv);

        String stateText = bankgame.isStart ? "<red>进行中" : (bankgame.gameprepared ? "<yellow>选职业中" : "<green>空闲");

        // 第一行：对局控制
        inv.setItem(1, item(Material.IRON_SWORD, "<bold><#33beff>准备对局：小偷 vs 警察",
                List.of("<gray>当前状态：" + stateText,
                        "<yellow>左键点击：拉起全体在线玩家进入准备大厅")));
        inv.setItem(2, item(Material.GOLDEN_SWORD, "<bold><#ff5340>准备对局：小偷 vs 小偷",
                List.of("<gray>当前状态：" + stateText,
                        "<yellow>左键点击：拉起全体在线玩家进入准备大厅")));
        inv.setItem(4, item(Material.BARRIER, "<bold><red>立即结束当前对局",
                List.of("<gray>当前状态：" + stateText,
                        "<yellow>左键点击：强制结算并清理场地")));
        inv.setItem(6, item(Material.RECOVERY_COMPASS, "<bold><green>重载配置 & 扫描光源区",
                List.of("<gray>当前已缓存光源方块：<white>" + Fillutils.replaceblocks.size() + " 个",
                        "<yellow>左键点击：重载 config.yml 并重新扫描光源")));
        inv.setItem(7, item(bankgame.broadcastEnemyJobs ? Material.LIME_DYE : Material.GRAY_DYE,
                "<bold><#ffd24c>公开敌方职业阵容：" + (bankgame.broadcastEnemyJobs ? "<green>开启" : "<red>关闭"),
                List.of("<gray>选职业时是否将对方队伍的职业广播给本队",
                        "<yellow>左键点击：切换开关")));

        // 第二、三行：核心数值参数
        inv.setItem(19, item(Material.EMERALD_BLOCK, "<bold><#ff9500>小偷目标分数：<white>" + bankgame.requirescore,
                List.of("<gray>小偷达到此分数即直接获胜",
                        "<green>左键 +100 <gray>| <red>右键 -100",
                        "<green>Shift+左键 +500 <gray>| <red>Shift+右键 -500")));
        inv.setItem(20, item(Material.CLOCK, "<bold><#33beff>警匪模式时长：<white>" + bankgame.tvpgametimeConfig + "s",
                List.of("<gray>thiefvspolice 对局总时间",
                        "<green>左键 +30s <gray>| <red>右键 -30s",
                        "<green>Shift+左键 +60s <gray>| <red>Shift+右键 -60s")));
        inv.setItem(21, item(Material.CLOCK, "<bold><#ff5340>贼战模式时长：<white>" + bankgame.tvtgametimeConfig + "s",
                List.of("<gray>thiefvsthief 对局总时间",
                        "<green>左键 +30s <gray>| <red>右键 -30s",
                        "<green>Shift+左键 +60s <gray>| <red>Shift+右键 -60s")));
        inv.setItem(22, item(Material.TRIPWIRE_HOOK, "<bold><#ffd24c>破解金库时间：<white>" + bankgame.breaklocktimeConfig + "s",
                List.of("<gray>电机全毁后破解金库所需秒数",
                        "<green>左键 +1s <gray>| <red>右键 -1s",
                        "<green>Shift+左键 +5s <gray>| <red>Shift+右键 -5s")));
        inv.setItem(23, item(Material.REDSTONE_LAMP, "<bold><#ff672b>破坏电机时间：<white>" + bankgame.lightbreaktimeConfig + "s",
                List.of("<gray>小偷破坏单个电机所需秒数",
                        "<green>左键 +1s <gray>| <red>右键 -1s",
                        "<green>Shift+左键 +5s <gray>| <red>Shift+右键 -5s")));
        inv.setItem(24, item(Material.COPPER_INGOT, "<bold><#0de3ff>修复电机时间：<white>" + bankgame.lightfixtimeConfig + "s",
                List.of("<gray>警察修复单个电机所需秒数",
                        "<green>左键 +1s <gray>| <red>右键 -1s",
                        "<green>Shift+左键 +5s <gray>| <red>Shift+右键 -5s")));
        inv.setItem(25, item(Material.GOLDEN_APPLE, "<bold><#0dff0d>倒地救援时间：<white>" + bankgame.savetimeConfig + "s",
                List.of("<gray>队友扶起倒地玩家所需秒数",
                        "<green>左键 +1s <gray>| <red>右键 -1s",
                        "<green>Shift+左键 +5s <gray>| <red>Shift+右键 -5s")));

        inv.setItem(28, item(Material.DIAMOND, "<bold><aqua>钻石单价：<white>" + bankgame.diamondScore + " 分",
                List.of("<gray>小偷每带回 1 个钻石获得的分数",
                        "<green>左键 +10 <gray>| <red>右键 -10",
                        "<green>Shift+左键 +50 <gray>| <red>Shift+右键 -50")));
        inv.setItem(29, item(Material.EMERALD, "<bold><green>绿宝石单价：<white>" + bankgame.emeraldScore + " 分",
                List.of("<gray>小偷每带回 1 个绿宝石获得的分数",
                        "<green>左键 +10 <gray>| <red>右键 -10",
                        "<green>Shift+左键 +50 <gray>| <red>Shift+右键 -50")));
        inv.setItem(30, item(Material.OMINOUS_TRIAL_KEY, "<bold><#ffc403>钥匙保底木桶数：<white>" + bankgame.keyGuaranteeBarrels,
                List.of("<gray>每局搜刮到第 N 个木桶时必出枪械库钥匙",
                        "<green>左键 +1 <gray>| <red>右键 -1",
                        "<green>Shift+左键 +5 <gray>| <red>Shift+右键 -5")));
        inv.setItem(31, item(Material.ENDER_PEARL, "<bold><#d16eff>交互判定半径：<white>" + String.format(Locale.ROOT, "%.1f", bankgame.interactRadius) + " 格",
                List.of("<gray>电机/金库/撤离点/救援的触发半径",
                        "<green>左键 +0.5 <gray>| <red>右键 -0.5 <gray>(范围 0.5~5.0)")));
        inv.setItem(32, item(Material.GOLD_INGOT, "<bold><gold>金条撤离加分：<white>" + bankgame.goldScore + " 分",
                List.of("<gray>携带金条成功撤离时增加的分数",
                        "<green>左键 +500 <gray>| <red>右键 -500",
                        "<green>Shift+左键 +1000 <gray>| <red>Shift+右键 -1000")));

        // 底部导航
        inv.setItem(49, item(Material.COMPASS, "<bold><#33beff>进入点位坐标配置 →",
                List.of("<gray>一键将当前位置设为出生点/电机/金库/出口/光源角点",
                        "<yellow>左键点击打开点位子菜单")));
        inv.setItem(53, item(Material.OAK_DOOR, "<bold><red>关闭菜单", List.of("<gray>所有修改均已自动保存")));

        player.openInventory(inv);
    }

    public static void openLocationsMenu(Player player) {
        if (!hasAdminPermission(player)) {
            player.sendMessage(miniMessage.deserialize("<red>你没有权限打开点位配置菜单！"));
            return;
        }
        BankConfigHolder holder = new BankConfigHolder(Page.LOCATIONS);
        Inventory inv = Bukkit.createInventory(holder, 54, miniMessage.deserialize("<b><#33beff>抢银行 · 点位坐标配置"));
        holder.setInventory(inv);

        fillBorder(inv);

        inv.setItem(10, locItem(Material.BEACON, "<bold><yellow>等待 / 中场大厅", "bankgameLocation", bankgame.bankgameLocation));
        inv.setItem(11, locItem(Material.BLUE_WOOL, "<bold><#33beff>警察出生点 (TVP)", "policeteamLocation", bankgame.policeteamLocation));
        inv.setItem(12, locItem(Material.RED_WOOL, "<bold><#ff5340>小偷出生点 (TVP)", "thiefteamLocation", bankgame.thiefteamLocation));
        inv.setItem(13, locItem(Material.GOLD_BLOCK, "<bold><gold>金库 / 观战点", "spectatelocation", bankgame.spectatelocation));
        inv.setItem(14, locItem(Material.NETHER_STAR, "<bold><white>服务器总大厅", "lobby", bankgame.lobbyLocation));
        inv.setItem(15, locItem(Material.REDSTONE_TORCH, "<bold><#ff672b>电机位置 1", "powerLocation1", bankgame.powerLocation1));
        inv.setItem(16, locItem(Material.REDSTONE_TORCH, "<bold><#ff672b>电机位置 2", "powerLocation2", bankgame.powerLocation2));

        inv.setItem(19, locItem(Material.IRON_DOOR, "<bold><green>撤离出口 1", "leaveLocation1", bankgame.leaveLocation1));
        inv.setItem(20, locItem(Material.IRON_DOOR, "<bold><green>撤离出口 2", "leaveLocation2", bankgame.leaveLocation2));
        inv.setItem(21, locItem(Material.GLOWSTONE, "<bold><#fffb00>光源区域角点 1", "cornerLocation1", bankgame.cornerLocation1));
        inv.setItem(22, locItem(Material.GLOWSTONE, "<bold><#fffb00>光源区域角点 2", "cornerLocation2", bankgame.cornerLocation2));
        inv.setItem(23, locItem(Material.RED_CONCRETE, "<bold><red>TVT 红队出生点", "thiefteamLocation1", bankgame.thiefteamLocation1));
        inv.setItem(24, locItem(Material.LIGHT_BLUE_CONCRETE, "<bold><aqua>TVT 蓝队出生点", "thiefteamLocation2", bankgame.thiefteamLocation2));

        inv.setItem(45, item(Material.ARROW, "<bold><yellow>← 返回主配置菜单", List.of("<gray>回到数值与对局控制界面")));
        inv.setItem(49, item(Material.LANTERN, "<bold><green>立即重新扫描光源区",
                List.of("<gray>当前已缓存光源方块：<white>" + Fillutils.replaceblocks.size() + " 个",
                        "<yellow>左键点击：按角点1~角点2重新扫描")));
        inv.setItem(53, item(Material.OAK_DOOR, "<bold><red>关闭菜单", List.of("<gray>所有点位均已自动保存")));

        player.openInventory(inv);
    }

    public static void handleClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof BankConfigHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!hasAdminPermission(player)) {
            player.closeInventory();
            return;
        }
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getInventory())) {
            return;
        }

        int slot = event.getSlot();
        ClickType click = event.getClick();
        if (holder.getPage() == Page.MAIN) {
            handleMainClick(player, slot, click);
        } else {
            handleLocationClick(player, slot, click);
        }
    }

    private static void handleMainClick(Player player, int slot, ClickType click) {
        boolean isRight = click.isRightClick();
        boolean isShift = click.isShiftClick();
        int dir = isRight ? -1 : 1;

        switch (slot) {
            case 1 -> {
                prepareFromMenu(player, Gamemode.thiefvspolice);
                return;
            }
            case 2 -> {
                prepareFromMenu(player, Gamemode.thiefvsthief);
                return;
            }
            case 4 -> {
                Endgame.endgame();
                player.sendMessage(miniMessage.deserialize("<green>[抢银行] 已强制结束当前对局并清理场地。"));
                player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
                openMainMenu(player);
                return;
            }
            case 6 -> {
                if (bankgame.isStart) {
                    player.sendMessage(miniMessage.deserialize("<red>[抢银行] 对局进行中无法重载，请先结束对局！"));
                    return;
                }
                instance.reloadConfig();
                fileConfiguration = instance.getConfig();
                Bankgameinit.loadConfigValues();
                int count = Fillutils.getreplaceblock(bankgame.cornerLocation1, bankgame.cornerLocation2, Material.LIGHT, Material.CAVE_AIR);
                player.sendMessage(miniMessage.deserialize("<green>[抢银行] 配置已重载，共扫描到 <yellow>" + count + " <green>个光源方块。"));
                player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
                openMainMenu(player);
                return;
            }
            case 7 -> {
                bankgame.broadcastEnemyJobs = !bankgame.broadcastEnemyJobs;
                saveAndRefreshMain(player);
                return;
            }
            case 19 -> {
                int step = isShift ? 500 : 100;
                bankgame.requirescore = Math.max(100, bankgame.requirescore + dir * step);
                saveAndRefreshMain(player);
                return;
            }
            case 20 -> {
                int step = isShift ? 60 : 30;
                bankgame.tvpgametimeConfig = Math.max(30, bankgame.tvpgametimeConfig + dir * step);
                saveAndRefreshMain(player);
                return;
            }
            case 21 -> {
                int step = isShift ? 60 : 30;
                bankgame.tvtgametimeConfig = Math.max(30, bankgame.tvtgametimeConfig + dir * step);
                saveAndRefreshMain(player);
                return;
            }
            case 22 -> {
                int step = isShift ? 5 : 1;
                bankgame.breaklocktimeConfig = Math.max(1, bankgame.breaklocktimeConfig + dir * step);
                bankgame.breaklocktime = bankgame.breaklocktimeConfig;
                saveAndRefreshMain(player);
                return;
            }
            case 23 -> {
                int step = isShift ? 5 : 1;
                bankgame.lightbreaktimeConfig = Math.max(1, bankgame.lightbreaktimeConfig + dir * step);
                bankgame.lightbreaktime1 = bankgame.lightbreaktimeConfig;
                bankgame.lightbreaktime2 = bankgame.lightbreaktimeConfig;
                saveAndRefreshMain(player);
                return;
            }
            case 24 -> {
                int step = isShift ? 5 : 1;
                bankgame.lightfixtimeConfig = Math.max(1, bankgame.lightfixtimeConfig + dir * step);
                bankgame.lightfixtime1 = bankgame.lightfixtimeConfig;
                bankgame.lightfixtime2 = bankgame.lightfixtimeConfig;
                saveAndRefreshMain(player);
                return;
            }
            case 25 -> {
                int step = isShift ? 5 : 1;
                bankgame.savetimeConfig = Math.max(1, bankgame.savetimeConfig + dir * step);
                saveAndRefreshMain(player);
                return;
            }
            case 28 -> {
                int step = isShift ? 50 : 10;
                bankgame.diamondScore = Math.max(1, bankgame.diamondScore + dir * step);
                saveAndRefreshMain(player);
                return;
            }
            case 29 -> {
                int step = isShift ? 50 : 10;
                bankgame.emeraldScore = Math.max(1, bankgame.emeraldScore + dir * step);
                saveAndRefreshMain(player);
                return;
            }
            case 30 -> {
                int step = isShift ? 5 : 1;
                bankgame.keyGuaranteeBarrels = Math.max(1, bankgame.keyGuaranteeBarrels + dir * step);
                saveAndRefreshMain(player);
                return;
            }
            case 31 -> {
                double next = Math.round((bankgame.interactRadius + dir * 0.5) * 10.0) / 10.0;
                bankgame.interactRadius = Math.max(0.5, Math.min(5.0, next));
                bankgame.interactHeight = Math.max(1.0, bankgame.interactRadius);
                saveAndRefreshMain(player);
                return;
            }
            case 32 -> {
                int step = isShift ? 1000 : 500;
                bankgame.goldScore = Math.max(100, bankgame.goldScore + dir * step);
                saveAndRefreshMain(player);
                return;
            }
            case 49 -> {
                player.playSound(player, Sound.UI_BUTTON_CLICK, 1f, 1.2f);
                openLocationsMenu(player);
                return;
            }
            case 53 -> player.closeInventory();
            default -> {}
        }
    }

    private static void handleLocationClick(Player player, int slot, ClickType click) {
        if (slot == 45) {
            player.playSound(player, Sound.UI_BUTTON_CLICK, 1f, 1f);
            openMainMenu(player);
            return;
        }
        if (slot == 49) {
            int count = Fillutils.getreplaceblock(bankgame.cornerLocation1, bankgame.cornerLocation2, Material.LIGHT, Material.CAVE_AIR);
            player.sendMessage(miniMessage.deserialize("<green>[抢银行] 光源区扫描完成，共找到 <yellow>" + count + " <green>个光源方块。"));
            player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
            openLocationsMenu(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }

        boolean isRight = click.isRightClick();
        Location playerLoc = player.getLocation();

        switch (slot) {
            case 10 -> handleSingleLocation(player, "等待/中场大厅", bankgame.bankgameLocation, isRight, () -> bankgame.bankgameLocation = playerLoc, false);
            case 11 -> handleSingleLocation(player, "警察出生点", bankgame.policeteamLocation, isRight, () -> bankgame.policeteamLocation = playerLoc, false);
            case 12 -> handleSingleLocation(player, "小偷出生点", bankgame.thiefteamLocation, isRight, () -> bankgame.thiefteamLocation = playerLoc, false);
            case 13 -> handleSingleLocation(player, "金库/观战点", bankgame.spectatelocation, isRight, () -> bankgame.spectatelocation = playerLoc, false);
            case 14 -> handleSingleLocation(player, "服务器总大厅", bankgame.lobbyLocation, isRight, () -> bankgame.lobbyLocation = playerLoc, false);
            case 15 -> handleSingleLocation(player, "电机位置 1", bankgame.powerLocation1, isRight, () -> bankgame.powerLocation1 = playerLoc, false);
            case 16 -> handleSingleLocation(player, "电机位置 2", bankgame.powerLocation2, isRight, () -> bankgame.powerLocation2 = playerLoc, false);
            case 19 -> handleSingleLocation(player, "撤离出口 1", bankgame.leaveLocation1, isRight, () -> bankgame.leaveLocation1 = playerLoc, false);
            case 20 -> handleSingleLocation(player, "撤离出口 2", bankgame.leaveLocation2, isRight, () -> bankgame.leaveLocation2 = playerLoc, false);
            case 21 -> handleSingleLocation(player, "光源区域角点 1", bankgame.cornerLocation1, isRight, () -> bankgame.cornerLocation1 = playerLoc, true);
            case 22 -> handleSingleLocation(player, "光源区域角点 2", bankgame.cornerLocation2, isRight, () -> bankgame.cornerLocation2 = playerLoc, true);
            case 23 -> handleSingleLocation(player, "TVT 红队出生点", bankgame.thiefteamLocation1, isRight, () -> bankgame.thiefteamLocation1 = playerLoc, false);
            case 24 -> handleSingleLocation(player, "TVT 蓝队出生点", bankgame.thiefteamLocation2, isRight, () -> bankgame.thiefteamLocation2 = playerLoc, false);
            default -> {}
        }
    }

    private static void handleSingleLocation(Player player, String label, Location current, boolean teleport, Runnable setter, boolean rescanLights) {
        if (teleport) {
            if (current == null || current.getWorld() == null) {
                player.sendMessage(miniMessage.deserialize("<red>[抢银行] " + label + " 尚未配置有效坐标！"));
                return;
            }
            player.closeInventory();
            player.teleport(current);
            player.sendMessage(miniMessage.deserialize("<green>[抢银行] 已传送至 <yellow>" + label));
            player.playSound(player, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.2f);
            return;
        }
        setter.run();
        Bankgameinit.saveConfigValues();
        player.sendMessage(miniMessage.deserialize("<green>[抢银行] 已将当前位置设为 <yellow>" + label + " <gray>(" + formatLoc(player.getLocation()) + ")"));
        if (rescanLights) {
            int count = Fillutils.getreplaceblock(bankgame.cornerLocation1, bankgame.cornerLocation2, Material.LIGHT, Material.CAVE_AIR);
            player.sendMessage(miniMessage.deserialize("<green>[抢银行] 已自动重扫光源区域，共找到 <yellow>" + count + " <green>个光源方块。"));
        }
        player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
        openLocationsMenu(player);
    }

    private static void prepareFromMenu(Player player, Gamemode mode) {
        if (bankgame.isStart || bankgame.gameprepared) {
            player.sendMessage(miniMessage.deserialize("<red>[抢银行] 游戏已准备或已开始，请先结束当前对局！"));
            return;
        }
        bankgame.gamemode = mode;
        bankmenus.init();
        player.closeInventory();
        for (Player online : Bukkit.getOnlinePlayers()) {
            Bankgamesidebar.showsidebar(online);
            online.setGameMode(GameMode.ADVENTURE);
            Gameprepare.prepare(online, bankgame.gamemode);
        }
        instance.getServer().broadcast(miniMessage.deserialize("<green><b>[抢银行] 已开启 " + mode.getChineseName() + " 准备阶段！"));
    }

    private static void saveAndRefreshMain(Player player) {
        Bankgameinit.saveConfigValues();
        player.playSound(player, Sound.UI_BUTTON_CLICK, 1f, 1.3f);
        openMainMenu(player);
    }

    private static void fillBorder(Inventory inv) {
        ItemStack pane = item(Material.GRAY_STAINED_GLASS_PANE, " ", null);
        for (int i = 0; i < inv.getSize(); i++) {
            int row = i / 9;
            int col = i % 9;
            if (row == 0 || row == 5 || col == 0 || col == 8) {
                inv.setItem(i, pane);
            }
        }
    }

    private static ItemStack locItem(Material material, String name, String key, Location loc) {
        return item(material, name, List.of(
                "<gray>配置键：<white>" + key,
                "<gray>当前坐标：<yellow>" + formatLoc(loc),
                "<green>左键：设为当前脚下位置",
                "<aqua>右键：传送到该点位检查"
        ));
    }

    private static String formatLoc(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return "未配置";
        }
        return loc.getWorld().getName() + " (" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")";
    }

    private static ItemStack item(Material material, String name, List<String> loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(miniMessage.deserialize("<!i>" + name));
        if (loreLines != null && !loreLines.isEmpty()) {
            List<Component> lore = loreLines.stream()
                    .map(line -> miniMessage.deserialize("<!i>" + line))
                    .toList();
            meta.lore(lore);
        }
        stack.setItemMeta(meta);
        return stack;
    }
}
