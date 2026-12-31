package com.mlc.mlcgames.clash.map;

import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapTemplate.BridgeSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.DeployZoneSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.TeamLayout;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.TowerRole;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 54 格地图配置检查菜单（/clash map menu <id>）。
 * - LIME_CONCRETE（绿色混凝土）= 配置有效完毕
 * - RED_CONCRETE（红色混凝土）= 缺少配置或校验有误
 * 每个配置项均在 Lore 中标明对应指令、当前数值与注意事项；点击可把指令模板发到聊天栏一键填入。
 */
public final class MapEditorGui {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final int SLOT_TOWER_RANGE = 5;
    private static final int SLOT_MODIFIERS = 8;
    private static final int SLOT_PRINCESS_HP = 27;
    private static final int SLOT_PRINCESS_DMG = 28;
    private static final int SLOT_PRINCESS_SPD = 29;
    private static final int SLOT_KING_DMG = 33;
    private static final int SLOT_KING_SPD = 34;
    private static final int SLOT_KING_HP = 35;
    private static final int SLOT_STATUS = 40;
    private static final int SLOT_TP = 45;
    private static final int SLOT_WAND = 46;
    private static final int SLOT_PREVIEW = 48;
    private static final int SLOT_REFRESH = 50;
    private static final int SLOT_VALIDATE = 52;
    private static final int SLOT_CLOSE = 53;
    private static final int SLOT_MIRROR_R2B = 15;
    private static final int SLOT_MIRROR_B2R = 24;

    public enum ListCategory {
        BRIDGES("桥梁列表", null),
        BLOCKS("禁放区列表", null),
        RED_ZONES("红方部署区列表", TeamSide.RED),
        BLUE_ZONES("蓝方部署区列表", TeamSide.BLUE),
        RED_TOWERS("红方防御塔列表", TeamSide.RED),
        BLUE_TOWERS("蓝方防御塔列表", TeamSide.BLUE);

        private final String title;
        private final TeamSide side;

        ListCategory(String title, TeamSide side) {
            this.title = title;
            this.side = side;
        }

        public String title() { return title; }
        public TeamSide side() { return side; }
    }

    public static final class EditorHolder implements InventoryHolder {
        private final String mapId;
        private final Map<Integer, String> commandHints = new HashMap<>();
        private final Map<Integer, ListCategory> listLinks = new HashMap<>();

        public EditorHolder(String mapId) {
            this.mapId = mapId;
        }

        public String mapId() { return mapId; }
        public Map<Integer, String> commandHints() { return commandHints; }
        public Map<Integer, ListCategory> listLinks() { return listLinks; }

        @Override
        public Inventory getInventory() { return null; }
    }

    public static final class ListHolder implements InventoryHolder {
        private final String mapId;
        private final ListCategory category;
        private final Map<Integer, String> itemKeys = new HashMap<>();
        private final Map<Integer, RelPos> itemCenters = new HashMap<>();

        public ListHolder(String mapId, ListCategory category) {
            this.mapId = mapId;
            this.category = category;
        }

        public String mapId() { return mapId; }
        public ListCategory category() { return category; }
        public Map<Integer, String> itemKeys() { return itemKeys; }
        public Map<Integer, RelPos> itemCenters() { return itemCenters; }

        @Override
        public Inventory getInventory() { return null; }
    }

    private final ArenaWorldManager worldManager;
    private final MapRegistry registry;
    private final MapEditorWand wand;
    private final MapParticlePreviewer previewer;

    public MapEditorGui(ArenaWorldManager worldManager, MapRegistry registry,
                        MapEditorWand wand, MapParticlePreviewer previewer) {
        this.worldManager = worldManager;
        this.registry = registry;
        this.wand = wand;
        this.previewer = previewer;
    }

    public void open(Player player, MapTemplate map) {
        EditorHolder holder = new EditorHolder(map.id());
        Inventory inv = Bukkit.createInventory(holder, 54,
                MM.deserialize("<gold><bold>地图配置:</bold></gold> <yellow>" + map.id() + "</yellow>"));
        render(inv, holder, map);
        player.openInventory(inv);
    }

    public void render(Inventory inv, EditorHolder holder, MapTemplate map) {
        inv.clear();
        holder.commandHints().clear();
        holder.listLinks().clear();
        String id = map.id();

        ItemStack filler = plain(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray> </dark_gray>", List.of());
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        // ==================== 第 1 行：通用与几何配置 ====================
        boolean boundsOk = map.bounds().flyMinY() < map.bounds().flyMaxY()
                && (map.bounds().box().maxX() - map.bounds().box().minX()) >= 4
                && (map.bounds().box().maxZ() - map.bounds().box().minZ()) >= 4;
        var b = map.bounds().box();
        int sizeX = (int) Math.round(b.maxX() - b.minX());
        int sizeZ = (int) Math.round(b.maxZ() - b.minZ());
        putStatus(inv, holder, 0, boundsOk, "地图边界与自动中心",
                List.of(
                        String.format(Locale.ROOT, "<gray>尺寸: <white>%d×%d 格</white> | 飞行 Y: <white>[%.1f, %.1f]</white></gray>",
                                sizeX, sizeZ, map.bounds().flyMinY(), map.bounds().flyMaxY()),
                        String.format(Locale.ROOT, "<gray>中心 origin: <aqua>(%.1f, %.1f, %.1f)</aqua></gray>",
                                map.origin().x(), map.origin().y(), map.origin().z())
                ),
                "/clash map setbounds " + id + " 4 22",
                List.of("先用魔杖框选整个大地图边界", "会自动推算精确中心（兼容奇/偶数格）", "修改边界会自动平移已有元素相对坐标"));

        putStatus(inv, holder, 1, true, "地面基准高度 (origin.y)",
                List.of(String.format(Locale.ROOT, "<gray>当前地面 Y: <aqua>%.1f</aqua></gray>", map.origin().y())),
                "/clash map setgroundy " + id,
                List.of("用于准星射线落点与单位行走高度", "请站在实际桥面/地面高度执行"));

        boolean riverOk = map.river().halfWidth() > 0;
        putStatus(inv, holder, 2, riverOk, "河流区域 (river)",
                List.of(String.format(Locale.ROOT, "<gray>自动推算轴: <white>%s</white> | 中心: <white>%.1f</white> | 半宽: <white>%.1f</white></gray>",
                        map.river().axis(), map.river().center(), map.river().halfWidth())),
                "/clash map setriver " + id,
                List.of("用魔杖框选整个河流区域后执行（无需填数值）", "自动识别宽/窄方向推算对抗轴、中心与半宽", "如需河道禁放，同选区再执行 addblock"));

        List<String> bridgeIssues = new ArrayList<>();
        for (BridgeSpec br : map.bridges()) {
            double rC = map.river().coord(br.redEntry().x(), br.redEntry().z());
            double bC = map.river().coord(br.blueEntry().x(), br.blueEntry().z());
            if (!map.river().crosses(rC, bC)) bridgeIssues.add("未跨河: " + br.id());
        }
        boolean bridgesOk = !map.bridges().isEmpty() && bridgeIssues.isEmpty();
        List<String> bridgeCur = new ArrayList<>();
        bridgeCur.add("<gray>已配置桥梁: <white>" + map.bridges().size() + "</white> 座</gray>");
        for (BridgeSpec br : map.bridges()) bridgeCur.add("<gray> - <yellow>" + br.id() + "</yellow></gray>");
        for (String err : bridgeIssues) bridgeCur.add("<red> ! " + err + "</red>");
        putStatus(inv, holder, 3, bridgesOk, "桥梁拓扑 (bridges)", bridgeCur,
                "/clash map addbridge " + id + " left",
                List.of("至少需要 1 座桥（支持 1/2/3 桥）", "选区必须完整跨越河道区间"),
                ListCategory.BRIDGES);

        putStatus(inv, holder, 4, true, "全局禁放障碍区 (可选)",
                List.of("<gray>手动禁放区: <white>" + map.blockedZones().size() + "</white> 个</gray>",
                        "<gray>主塔 hitbox 已<green>自动并入禁放区</green></gray>"),
                "/clash map addblock " + id,
                List.of("通常用于河道与障碍物（河道建议录入）"),
                ListCategory.BLOCKS);

        inv.setItem(SLOT_TOWER_RANGE, plain(Material.BOW, "<gold><bold>防御塔攻击范围</bold></gold>", List.of(
                String.format(Locale.ROOT, "<gray>公主塔 (副塔) 射程: <aqua>%.1f 格</aqua></gray>", map.modifiers().princessRange()),
                String.format(Locale.ROOT, "<gray>国王塔 (主塔) 射程: <aqua>%.1f 格</aqua></gray>", map.modifiers().kingRange()),
                "",
                "<green>[左键 公主塔 -0.5]  [右键 公主塔 +0.5]</green>",
                "<yellow>[Shift+左键 国王塔 -0.5]  [Shift+右键 国王塔 +0.5]</yellow>",
                "<dark_gray>范围限制 3.0 ~ 16.0 格，调整后立即保存</dark_gray>"
        )));

        boolean playersOk = map.matchmaking().minPlayers() >= 1
                && map.matchmaking().maxPlayers() >= map.matchmaking().minPlayers()
                && map.matchmaking().maxPlayers() <= 20;
        putStatus(inv, holder, 6, playersOk, "适用人数范围",
                List.of("<gray>当前范围: <white>" + map.matchmaking().minPlayers() + " ~ " + map.matchmaking().maxPlayers() + " 人</white></gray>"),
                "/clash map setplayers " + id + " 2 20",
                List.of("需满足 1 <= min <= max <= 20", "大厅投票会按房间人数自动筛选"));

        putStatus(inv, holder, 7, map.icon() != null && !map.icon().isAir(), "投票图标与权重",
                List.of("<gray>图标: <white>" + map.icon().name() + "</white> | 权重: <white>" + map.matchmaking().weight() + "</white></gray>"),
                "/clash map seticon " + id,
                List.of("主手拿着原版物品执行 seticon", "设权重: /clash map setweight " + id + " 10"));

        double mult = map.modifiers().elixirMultiplier();
        double s1 = 2.8 / Math.max(0.1, mult);
        double s5 = com.mlc.mlcgames.clash.scaling.DynamicScalingPolicy.baseElixirIntervalSeconds(5) / Math.max(0.1, mult);
        double s10 = com.mlc.mlcgames.clash.scaling.DynamicScalingPolicy.baseElixirIntervalSeconds(10) / Math.max(0.1, mult);
        inv.setItem(SLOT_MODIFIERS, plain(Material.EXPERIENCE_BOTTLE, "<gold><bold>回费速率与单图规则</bold></gold>", List.of(
                String.format(Locale.ROOT, "<gray>当前回费倍率: <aqua>%.1fx</aqua>  |  允许跳河: %s</gray>",
                        mult, map.modifiers().allowRiverJump() ? "<green>是</green>" : "<red>否</red>"),
                String.format(Locale.ROOT, "<gray>折算 1x 周期: <white>1v1=%.2fs | 5v5=%.2fs | 10v10=%.2fs</white></gray>",
                        s1, s5, s10),
                "",
                "<green>[左键 倍率 -0.1x]  [右键 倍率 +0.1x]</green>",
                "<yellow>[Shift+左键 切换允许跳河]  [Shift+右键 重置 1.0x]</yellow>",
                "<dark_gray>范围 0.2x ~ 5.0x，调整后立即保存</dark_gray>"
        )));

        // ==================== 第 2 行：红方 (RED) ====================
        renderTeamRow(inv, holder, map, TeamSide.RED, 9, SLOT_MIRROR_R2B);

        // ==================== 第 3 行：蓝方 (BLUE) ====================
        renderTeamRow(inv, holder, map, TeamSide.BLUE, 18, SLOT_MIRROR_B2R);

        // ==================== 第 4 行：塔属性数值调整 + 管理提示 ====================
        var mod = map.modifiers();
        double pDps = mod.princessDamage() / Math.max(0.05, mod.princessIntervalTicks() / 20.0);
        double kDps = mod.kingDamage() / Math.max(0.05, mod.kingIntervalTicks() / 20.0);
        inv.setItem(SLOT_PRINCESS_HP, plain(Material.GOLDEN_APPLE, "<aqua><bold>公主塔基础血量</bold></aqua>", List.of(
                String.format(Locale.ROOT, "<gray>1v1 基础血量: <green>%.0f</green></gray>", mod.princessBaseHp()),
                String.format(Locale.ROOT, "<dark_gray>5v5: %.0f | 10v10: %.0f</dark_gray>",
                        Math.round(mod.princessBaseHp() * com.mlc.mlcgames.clash.scaling.DynamicScalingPolicy.towerHpMultiplier(5)),
                        Math.round(mod.princessBaseHp() * com.mlc.mlcgames.clash.scaling.DynamicScalingPolicy.towerHpMultiplier(10))),
                "",
                "<green>[左键 -100]  [右键 +100]</green>",
                "<yellow>[Shift+左/右 步长 ×5]</yellow>"
        )));
        inv.setItem(SLOT_PRINCESS_DMG, plain(Material.IRON_SWORD, "<aqua><bold>公主塔单发伤害</bold></aqua>", List.of(
                String.format(Locale.ROOT, "<gray>当前伤害: <red>%.0f</red>  <dark_gray>(1v1 DPS %.0f)</dark_gray></gray>", mod.princessDamage(), pDps),
                "",
                "<green>[左键 -10]  [右键 +10]</green>",
                "<yellow>[Shift+左/右 步长 ×5]</yellow>"
        )));
        inv.setItem(SLOT_PRINCESS_SPD, plain(Material.CLOCK, "<aqua><bold>公主塔攻击间隔</bold></aqua>", List.of(
                String.format(Locale.ROOT, "<gray>基础间隔: <white>%d ticks (%.2fs)</white></gray>", mod.princessIntervalTicks(), mod.princessIntervalTicks() / 20.0),
                String.format(Locale.ROOT, "<gray>1v1 DPS: <red>%.0f</red> <dark_gray>(多人自动加速)</dark_gray></gray>", pDps),
                "",
                "<green>[左键 -1t 加快]  [右键 +1t 减慢]</green>",
                "<yellow>[Shift+左/右 步长 ×4]</yellow>"
        )));
        inv.setItem(31, plain(Material.WRITABLE_BOOK, "<gold><bold>管理已有区域（右键子菜单）</bold></gold>", List.of(
                "<aqua>右键</aqua> <gray>上方带列表的项（桥/禁放/部署区/塔）</gray>",
                "<gray>即可在菜单里直接：</gray>",
                "<green> · 左键传送过去查看位置</green>",
                "<red> · 右键立即删除并自动保存</red>",
                "",
                "<dark_gray>整图删除指令: /clash map delete " + id + "</dark_gray>"
        )));
        inv.setItem(SLOT_KING_DMG, plain(Material.GOLDEN_SWORD, "<gold><bold>国王塔单发伤害</bold></gold>", List.of(
                String.format(Locale.ROOT, "<gray>当前伤害: <red>%.0f</red>  <dark_gray>(1v1 DPS %.0f)</dark_gray></gray>", mod.kingDamage(), kDps),
                "",
                "<green>[左键 -10]  [右键 +10]</green>",
                "<yellow>[Shift+左/右 步长 ×5]</yellow>"
        )));
        inv.setItem(SLOT_KING_SPD, plain(Material.CLOCK, "<gold><bold>国王塔攻击间隔</bold></gold>", List.of(
                String.format(Locale.ROOT, "<gray>基础间隔: <white>%d ticks (%.2fs)</white></gray>", mod.kingIntervalTicks(), mod.kingIntervalTicks() / 20.0),
                String.format(Locale.ROOT, "<gray>1v1 DPS: <red>%.0f</red> <dark_gray>(多人自动加速)</dark_gray></gray>", kDps),
                "",
                "<green>[左键 -1t 加快]  [右键 +1t 减慢]</green>",
                "<yellow>[Shift+左/右 步长 ×4]</yellow>"
        )));
        inv.setItem(SLOT_KING_HP, plain(Material.ENCHANTED_GOLDEN_APPLE, "<gold><bold>国王塔基础血量</bold></gold>", List.of(
                String.format(Locale.ROOT, "<gray>1v1 基础血量: <green>%.0f</green></gray>", mod.kingBaseHp()),
                String.format(Locale.ROOT, "<dark_gray>5v5: %.0f | 10v10: %.0f</dark_gray>",
                        Math.round(mod.kingBaseHp() * com.mlc.mlcgames.clash.scaling.DynamicScalingPolicy.towerHpMultiplier(5)),
                        Math.round(mod.kingBaseHp() * com.mlc.mlcgames.clash.scaling.DynamicScalingPolicy.towerHpMultiplier(10))),
                "",
                "<green>[左键 -200]  [右键 +200]</green>",
                "<yellow>[Shift+左/右 步长 ×5]</yellow>"
        )));

        // ==================== 第 5~6 行：总校验与快捷按钮 ====================
        List<String> errors = MapValidator.validate(map);
        boolean allValid = errors.isEmpty();
        List<String> statusLore = new ArrayList<>();
        statusLore.add(allValid ? "<green>✔ 全部校验通过！</green>" : "<red>✖ 尚有 " + errors.size() + " 项未完成/有误：</red>");
        if (allValid) {
            statusLore.add("<gray>当前启用状态: " + (map.enabled() ? "<green>已上线启用</green>" : "<yellow>待点击右下角校验启用</yellow>") + "</gray>");
        } else {
            for (String err : errors) statusLore.add("<red> - " + err + "</red>");
        }
        inv.setItem(SLOT_STATUS, plain(allValid ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                allValid ? "<green><bold>总状态: 配置完整</bold></green>" : "<red><bold>总状态: 缺少配置</bold></red>",
                statusLore));

        inv.setItem(SLOT_TP, plain(Material.ENDER_PEARL, "<aqua>传送到地图上空</aqua>",
                List.of("<gray>点击执行: /clash map tp " + id + "</gray>")));
        inv.setItem(SLOT_WAND, plain(Material.GOLDEN_AXE, "<gold>获取选区魔杖</gold>",
                List.of("<gray>左键 pos1 / 右键 pos2</gray>")));
        inv.setItem(SLOT_PREVIEW, plain(Material.ENDER_EYE, "<light_purple>开关粒子预览</light_purple>",
                List.of("<gray>绿=红部署 青=蓝部署 红=禁放 金=桥 紫=塔</gray>")));
        inv.setItem(SLOT_REFRESH, plain(Material.SUNFLOWER, "<yellow>刷新检查状态</yellow>",
                List.of("<gray>录入新配置后点击刷新红/绿混凝土</gray>")));
        inv.setItem(SLOT_VALIDATE, plain(Material.EMERALD_BLOCK, "<green><bold>执行校验并上线</bold></green>",
                List.of("<gray>全部通过后自动设为 enabled: true</gray>")));
        inv.setItem(SLOT_CLOSE, plain(Material.BARRIER, "<red>关闭菜单</red>", List.of()));
    }

    private void renderTeamRow(Inventory inv, EditorHolder holder, MapTemplate map, TeamSide side, int startSlot, int mirrorSlot) {
        String id = map.id();
        String s = side.name();
        TeamLayout layout = map.team(side);

        inv.setItem(startSlot, plain(side == TeamSide.RED ? Material.RED_TERRACOTTA : Material.BLUE_TERRACOTTA,
                side.miniMessageTag() + "<bold>" + side.displayName() + " (" + s + ")</bold>",
                List.of("<gray>右侧列出了" + side.displayName() + "全部必填与可选配置</gray>")));

        // 出生点
        boolean spawnOk = layout.commanderSpawn() != null
                && map.bounds().box().containsXZ(layout.commanderSpawn().x(), layout.commanderSpawn().z(), 0.0);
        List<String> spawnCur = layout.commanderSpawn() == null
                ? List.of("<red>尚未设置出生点</red>")
                : List.of(
                        String.format(Locale.ROOT, "<gray>位置: <white>(%.1f, %.1f, %.1f)</white></gray>",
                                layout.commanderSpawn().x(), layout.commanderSpawn().y(), layout.commanderSpawn().z()),
                        spawnOk ? "<green>位于边界 bounds 内</green>" : "<red>警告: 超出边界 bounds!</red>"
                );
        putStatus(inv, holder, startSlot + 1, spawnOk, side.displayName() + " 指挥官出生点", spawnCur,
                "/clash map setspawn " + id + " " + s,
                List.of("飞到指挥官理想视角与高度后执行", "必须位于地图 bounds 边界内"));

        // 默认部署区
        List<DeployZoneSpec> defaultZones = layout.deployZones().stream()
                .filter(z -> z.unlockedByDefault() && !z.boxes().isEmpty()).toList();
        boolean baseZoneOk = !defaultZones.isEmpty();
        List<String> baseCur = new ArrayList<>();
        baseCur.add("<gray>默认解锁区: <white>" + defaultZones.size() + "</white> 个</gray>");
        for (DeployZoneSpec z : defaultZones) {
            baseCur.add("<gray> - <yellow>" + z.id() + "</yellow> (" + z.boxes().size() + "框)</gray>");
        }
        ListCategory zoneListCat = side == TeamSide.RED ? ListCategory.RED_ZONES : ListCategory.BLUE_ZONES;
        ListCategory towerListCat = side == TeamSide.RED ? ListCategory.RED_TOWERS : ListCategory.BLUE_TOWERS;

        putStatus(inv, holder, startSlot + 2, baseZoneOk, side.displayName() + " 默认部署区", baseCur,
                "/clash map addzone " + id + " " + s + " " + s.toLowerCase() + "_base",
                List.of("至少需要 1 个默认解锁的部署区", "同 zoneId 可多次添加矩形框拼接不规则区域"),
                zoneListCat);

        // 口袋区（可选，但引用的塔必须存在）
        List<DeployZoneSpec> pockets = layout.deployZones().stream()
                .filter(z -> z.unlockedByTower() != null && !z.unlockedByTower().isBlank()).toList();
        List<String> badPockets = new ArrayList<>();
        for (DeployZoneSpec z : pockets) {
            if (map.findTower(z.unlockedByTower()) == null) badPockets.add(z.id() + " → " + z.unlockedByTower());
        }
        boolean pocketOk = badPockets.isEmpty();
        List<String> pocketCur = new ArrayList<>();
        pocketCur.add("<gray>口袋区数量: <white>" + pockets.size() + "</white> 个（可选）</gray>");
        for (DeployZoneSpec z : pockets) {
            pocketCur.add("<gray> - " + z.id() + " 依赖 <yellow>" + z.unlockedByTower() + "</yellow></gray>");
        }
        for (String bad : badPockets) pocketCur.add("<red> ! 塔不存在: " + bad + "</red>");
        putStatus(inv, holder, startSlot + 3, pocketOk, side.displayName() + " 口袋部署区 (可选)", pocketCur,
                "/clash map addzone " + id + " " + s + " " + s.toLowerCase() + "_pocket " + side.opposite().towerPrefix() + "LEFT_PRINCESS",
                List.of("拆掉指定敌方副塔后才解锁", "mirror 会自动翻转 unlocked-by-tower 依赖"),
                zoneListCat);

        // 国王主塔
        List<TowerSpec> kings = layout.towers().stream().filter(t -> t.role() == TowerRole.KING).toList();
        boolean kingPrefixOk = kings.stream().allMatch(t -> t.id().startsWith(side.towerPrefix()));
        boolean kingOk = kings.size() == 1 && kingPrefixOk;
        List<String> kingCur = new ArrayList<>();
        kingCur.add("<gray>当前数量: <white>" + kings.size() + " / 1</white></gray>");
        for (TowerSpec t : kings) {
            kingCur.add("<gray> - " + t.id() + (t.id().startsWith(side.towerPrefix()) ? "" : " <red>[前缀错误]</red>") + "</gray>");
        }
        putStatus(inv, holder, startSlot + 4, kingOk, side.displayName() + " 国王主塔 (KING)", kingCur,
                "/clash map addtower " + id + " " + s + " " + side.towerPrefix() + "KING KING",
                List.of("必须且只能有 1 座", "塔 ID 必须以 " + side.towerPrefix() + " 开头", "框选整座塔方块，自动生成 hitbox 与废墟快照区"),
                towerListCat);

        // 副塔（不设上限，适配 10v10 多路大图）
        List<TowerSpec> princesses = layout.towers().stream().filter(t -> t.role() == TowerRole.PRINCESS).toList();
        boolean pPrefixOk = princesses.stream().allMatch(t -> t.id().startsWith(side.towerPrefix()));
        boolean princessOk = !princesses.isEmpty() && pPrefixOk;
        List<String> pCur = new ArrayList<>();
        pCur.add("<gray>当前数量: <white>" + princesses.size() + "</white>（至少 1 座，不设上限）</gray>");
        for (TowerSpec t : princesses) {
            pCur.add("<gray> - " + t.id() + (t.id().startsWith(side.towerPrefix()) ? "" : " <red>[前缀错误]</red>") + "</gray>");
        }
        putStatus(inv, holder, startSlot + 5, princessOk, side.displayName() + " 副塔 (PRINCESS)", pCur,
                "/clash map addtower " + id + " " + s + " " + side.towerPrefix() + "LEFT_PRINCESS PRINCESS",
                List.of("每队至少 1 座副塔，不设上限（适配 10v10）", "塔 ID 必须以 " + side.towerPrefix() + " 开头", "hitbox 会自动并入禁放区"),
                towerListCat);

        // 镜像快捷按钮
        String dir = side == TeamSide.RED ? "RED_TO_BLUE" : "BLUE_TO_RED";
        inv.setItem(mirrorSlot, plain(Material.AMETHYST_SHARD,
                "<light_purple>一键镜像: " + side.displayName() + " → " + side.opposite().displayName() + "</light_purple>",
                List.of(
                        "<gray>沿精确中心自动翻转出生点/部署区/口袋区/塔</gray>",
                        "<gray>并自动翻转 <yellow>RED_ ↔ BLUE_</yellow> 前缀</gray>",
                        "<aqua>[点击立即执行镜像]</aqua>"
                )));
    }

    public void handleClick(Player player, Inventory inv, EditorHolder holder, int slot, ClickType click) {
        MapTemplate map = registry.get(holder.mapId());
        if (map == null) {
            player.closeInventory();
            player.sendMessage(MM.deserialize("<red>该地图已不存在。</red>"));
            return;
        }
        if (slot == SLOT_MODIFIERS) {
            var m = map.modifiers();
            double mult = m.elixirMultiplier();
            boolean jump = m.allowRiverJump();
            if (click.isShiftClick()) {
                if (click.isRightClick()) mult = 1.0;
                else jump = !jump;
            } else {
                double delta = click.isRightClick() ? 0.1 : -0.1;
                mult = Math.round(Math.clamp(mult + delta, 0.2, 5.0) * 10.0) / 10.0;
            }
            map.setModifiers(new MapTemplate.ModifiersSpec(mult, jump, m.princessRange(), m.kingRange(),
                    m.princessDamage(), m.princessIntervalTicks(), m.kingDamage(), m.kingIntervalTicks(),
                    m.princessBaseHp(), m.kingBaseHp()));
            registry.save(map);
            render(inv, holder, map);
            return;
        }
        if (slot == SLOT_TOWER_RANGE) {
            var m = map.modifiers();
            double pRange = m.princessRange();
            double kRange = m.kingRange();
            double delta = click.isRightClick() ? 0.5 : -0.5;
            if (click.isShiftClick()) {
                kRange = Math.clamp(kRange + delta, 3.0, 16.0);
            } else {
                pRange = Math.clamp(pRange + delta, 3.0, 16.0);
            }
            map.setModifiers(new MapTemplate.ModifiersSpec(m.elixirMultiplier(), m.allowRiverJump(), pRange, kRange,
                    m.princessDamage(), m.princessIntervalTicks(), m.kingDamage(), m.kingIntervalTicks(),
                    m.princessBaseHp(), m.kingBaseHp()));
            registry.save(map);
            render(inv, holder, map);
            return;
        }
        if (slot == SLOT_PRINCESS_HP || slot == SLOT_KING_HP) {
            var m = map.modifiers();
            double baseStep = slot == SLOT_PRINCESS_HP ? 100.0 : 200.0;
            double step = (click.isRightClick() ? baseStep : -baseStep) * (click.isShiftClick() ? 5.0 : 1.0);
            double pHp = slot == SLOT_PRINCESS_HP ? Math.clamp(m.princessBaseHp() + step, 200.0, 50000.0) : m.princessBaseHp();
            double kHp = slot == SLOT_KING_HP ? Math.clamp(m.kingBaseHp() + step, 200.0, 50000.0) : m.kingBaseHp();
            map.setModifiers(new MapTemplate.ModifiersSpec(m.elixirMultiplier(), m.allowRiverJump(),
                    m.princessRange(), m.kingRange(), m.princessDamage(), m.princessIntervalTicks(),
                    m.kingDamage(), m.kingIntervalTicks(), pHp, kHp));
            registry.save(map);
            render(inv, holder, map);
            return;
        }
        if (slot == SLOT_PRINCESS_DMG || slot == SLOT_KING_DMG) {
            var m = map.modifiers();
            double step = (click.isRightClick() ? 10.0 : -10.0) * (click.isShiftClick() ? 5.0 : 1.0);
            double pDmg = slot == SLOT_PRINCESS_DMG ? Math.clamp(m.princessDamage() + step, 10.0, 2000.0) : m.princessDamage();
            double kDmg = slot == SLOT_KING_DMG ? Math.clamp(m.kingDamage() + step, 10.0, 2000.0) : m.kingDamage();
            map.setModifiers(new MapTemplate.ModifiersSpec(m.elixirMultiplier(), m.allowRiverJump(),
                    m.princessRange(), m.kingRange(), pDmg, m.princessIntervalTicks(), kDmg, m.kingIntervalTicks(),
                    m.princessBaseHp(), m.kingBaseHp()));
            registry.save(map);
            render(inv, holder, map);
            return;
        }
        if (slot == SLOT_PRINCESS_SPD || slot == SLOT_KING_SPD) {
            var m = map.modifiers();
            int step = (click.isRightClick() ? 1 : -1) * (click.isShiftClick() ? 4 : 1);
            int pIv = slot == SLOT_PRINCESS_SPD ? Math.clamp(m.princessIntervalTicks() + step, 4, 60) : m.princessIntervalTicks();
            int kIv = slot == SLOT_KING_SPD ? Math.clamp(m.kingIntervalTicks() + step, 4, 60) : m.kingIntervalTicks();
            map.setModifiers(new MapTemplate.ModifiersSpec(m.elixirMultiplier(), m.allowRiverJump(),
                    m.princessRange(), m.kingRange(), m.princessDamage(), pIv, m.kingDamage(), kIv,
                    m.princessBaseHp(), m.kingBaseHp()));
            registry.save(map);
            render(inv, holder, map);
            return;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return;
        }
        if (slot == SLOT_REFRESH) {
            render(inv, holder, map);
            return;
        }
        if (slot == SLOT_WAND) {
            player.getInventory().addItem(wand.createWand());
            wand.setActiveMap(player.getUniqueId(), map.id());
            player.sendMessage(MM.deserialize("<green>已发放选区魔杖并绑定地图 <yellow>" + map.id() + "</yellow>。</green>"));
            return;
        }
        if (slot == SLOT_TP) {
            World w = worldManager.resolveWorld(map.worldName());
            if (w == null) {
                player.sendMessage(MM.deserialize("<red>世界未加载: " + map.worldName() + "</red>"));
                return;
            }
            player.closeInventory();
            player.setAllowFlight(true);
            player.setFlying(true);
            player.teleport(map.origin().add(0, 12, 0).toWorld(w, new MapGeometry.RelPos(0, 0, 0)));
            wand.setActiveMap(player.getUniqueId(), map.id());
            player.sendMessage(MM.deserialize("<green>已传送至 <yellow>" + map.id() + "</yellow> 上空。</green>"));
            return;
        }
        if (slot == SLOT_PREVIEW) {
            previewer.toggle(player, map);
            return;
        }
        if (slot == SLOT_MIRROR_R2B) {
            MapMirrorService.mirror(map, TeamSide.RED, TeamSide.BLUE);
            registry.save(map);
            player.sendMessage(MM.deserialize("<green>已执行 RED → BLUE 一键镜像。</green>"));
            render(inv, holder, map);
            return;
        }
        if (slot == SLOT_MIRROR_B2R) {
            MapMirrorService.mirror(map, TeamSide.BLUE, TeamSide.RED);
            registry.save(map);
            player.sendMessage(MM.deserialize("<green>已执行 BLUE → RED 一键镜像。</green>"));
            render(inv, holder, map);
            return;
        }
        if (slot == SLOT_VALIDATE) {
            List<String> errors = MapValidator.validate(map);
            if (errors.isEmpty()) {
                map.setEnabled(true);
                registry.save(map);
                player.sendMessage(MM.deserialize("<green><bold>✔ 校验通过！地图 [" + map.id() + "] 已自动启用上线。</bold></green>"));
            } else {
                map.setEnabled(false);
                registry.save(map);
                player.sendMessage(MM.deserialize("<red>校验未通过（" + errors.size() + " 项）：</red>"));
                for (String e : errors) player.sendMessage(MM.deserialize(" <red>-</red> <gray>" + e + "</gray>"));
            }
            render(inv, holder, map);
            return;
        }

        // 右键带列表项 → 打开可视化查看/删除子菜单
        ListCategory listCat = holder.listLinks().get(slot);
        if (listCat != null && click.isRightClick()) {
            openList(player, map, listCat);
            return;
        }

        // 左键普通配置项：在聊天栏发一条可一键填入的指令建议
        String cmd = holder.commandHints().get(slot);
        if (cmd != null) {
            player.closeInventory();
            Component msg = MM.deserialize("<gold>指令模板:</gold> <aqua><underlined>" + cmd + "</underlined></aqua> <gray>(点击聊天栏自动填入)</gray>")
                    .clickEvent(ClickEvent.suggestCommand(cmd));
            player.sendMessage(msg);
        }
    }

    public void openList(Player player, MapTemplate map, ListCategory category) {
        ListHolder holder = new ListHolder(map.id(), category);
        Inventory inv = Bukkit.createInventory(holder, 54,
                MM.deserialize("<gold>" + category.title() + "</gold> <gray>(" + map.id() + ")</gray>"));
        renderList(inv, holder, map);
        player.openInventory(inv);
    }

    public void renderList(Inventory inv, ListHolder holder, MapTemplate map) {
        inv.clear();
        holder.itemKeys().clear();
        holder.itemCenters().clear();
        int slot = 0;

        switch (holder.category()) {
            case BRIDGES -> {
                for (BridgeSpec br : map.bridges()) {
                    if (slot >= 45) break;
                    holder.itemKeys().put(slot, br.id());
                    holder.itemCenters().put(slot, br.center());
                    inv.setItem(slot++, plain(Material.OAK_PLANKS, "<gold>桥梁: " + br.id() + "</gold>", List.of(
                            String.format(Locale.ROOT, "<gray>中心: (%.1f, %.1f)</gray>", br.center().x(), br.center().z()),
                            String.format(Locale.ROOT, "<gray>红口: (%.1f, %.1f) | 蓝口: (%.1f, %.1f)</gray>",
                                    br.redEntry().x(), br.redEntry().z(), br.blueEntry().x(), br.blueEntry().z()),
                            "",
                            "<green>[左键 传送查看]</green>",
                            "<red>[右键 直接删除]</red>"
                    )));
                }
            }
            case BLOCKS -> {
                for (int i = 0; i < map.blockedZones().size() && slot < 45; i++) {
                    Box2D b = map.blockedZones().get(i);
                    holder.itemKeys().put(slot, String.valueOf(i));
                    holder.itemCenters().put(slot, new RelPos((b.minX() + b.maxX()) * 0.5, 0, (b.minZ() + b.maxZ()) * 0.5));
                    inv.setItem(slot++, plain(Material.BARRIER, "<red>禁放区 #" + i + "</red>", List.of(
                            String.format(Locale.ROOT, "<gray>范围: (%.1f, %.1f) ~ (%.1f, %.1f)</gray>",
                                    b.minX(), b.minZ(), b.maxX(), b.maxZ()),
                            String.format(Locale.ROOT, "<gray>尺寸: %.0f×%.0f 格</gray>", b.maxX() - b.minX(), b.maxZ() - b.minZ()),
                            "",
                            "<green>[左键 传送查看]</green>",
                            "<red>[右键 直接删除]</red>"
                    )));
                }
            }
            case RED_ZONES, BLUE_ZONES -> {
                TeamSide side = holder.category().side();
                Material mat = side == TeamSide.RED ? Material.LIME_WOOL : Material.CYAN_WOOL;
                for (DeployZoneSpec z : map.team(side).deployZones()) {
                    if (slot >= 45) break;
                    holder.itemKeys().put(slot, z.id());
                    if (!z.boxes().isEmpty()) {
                        Box2D fb = z.boxes().getFirst();
                        holder.itemCenters().put(slot, new RelPos((fb.minX() + fb.maxX()) * 0.5, 0, (fb.minZ() + fb.maxZ()) * 0.5));
                    }
                    List<String> lore = new ArrayList<>();
                    lore.add("<gray>矩形框数: <white>" + z.boxes().size() + "</white></gray>");
                    lore.add(z.unlockedByTower() != null && !z.unlockedByTower().isBlank()
                            ? "<yellow>解锁依赖: " + z.unlockedByTower() + "</yellow>"
                            : "<green>默认解锁</green>");
                    for (int bi = 0; bi < Math.min(3, z.boxes().size()); bi++) {
                        Box2D b = z.boxes().get(bi);
                        lore.add(String.format(Locale.ROOT, "<dark_gray>#%d (%.1f, %.1f)~(%.1f, %.1f)</dark_gray>",
                                bi, b.minX(), b.minZ(), b.maxX(), b.maxZ()));
                    }
                    lore.add("");
                    lore.add("<green>[左键 传送查看]</green>");
                    lore.add("<red>[右键 直接删除整个区域]</red>");
                    inv.setItem(slot++, plain(mat, side.miniMessageTag() + "部署区: " + z.id(), lore));
                }
            }
            case RED_TOWERS, BLUE_TOWERS -> {
                TeamSide side = holder.category().side();
                for (TowerSpec t : map.team(side).towers()) {
                    if (slot >= 45) break;
                    holder.itemKeys().put(slot, t.id());
                    holder.itemCenters().put(slot, t.hitbox().center());
                    Material mat = t.role() == TowerRole.KING ? Material.GOLD_BLOCK : Material.STONE_BRICKS;
                    inv.setItem(slot++, plain(mat, side.miniMessageTag() + t.id() + " <gray>(" + t.role().displayName() + ")</gray>", List.of(
                            String.format(Locale.ROOT, "<gray>中心: (%.1f, %.1f, %.1f)</gray>",
                                    t.hitbox().center().x(), t.hitbox().center().y(), t.hitbox().center().z()),
                            String.format(Locale.ROOT, "<gray>尺寸: %.0f×%.0f×%.0f 格</gray>",
                                    t.structureBounds().maxX() - t.structureBounds().minX(),
                                    t.structureBounds().maxY() - t.structureBounds().minY(),
                                    t.structureBounds().maxZ() - t.structureBounds().minZ()),
                            "",
                            "<green>[左键 传送查看]</green>",
                            "<red>[右键 直接删除]</red>"
                    )));
                }
            }
        }

        if (slot == 0) {
            inv.setItem(22, plain(Material.GRAY_DYE, "<gray>当前没有任何条目</gray>", List.of()));
        }

        ItemStack filler = plain(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray> </dark_gray>", List.of());
        for (int s = 45; s < 54; s++) inv.setItem(s, filler);
        inv.setItem(45, plain(Material.ARROW, "<yellow>返回地图配置主菜单</yellow>", List.of()));
        inv.setItem(49, plain(Material.ENDER_EYE, "<light_purple>开关粒子+文本预览</light_purple>",
                List.of("<gray>对照世界里的位置与编号</gray>")));
        inv.setItem(53, plain(Material.TNT, "<red><bold>清空当前全部条目</bold></red>",
                List.of("<yellow>请使用右键点击确认清空</yellow>")));
    }

    public void handleListClick(Player player, Inventory inv, ListHolder holder, int slot, ClickType click) {
        MapTemplate map = registry.get(holder.mapId());
        if (map == null) {
            player.closeInventory();
            return;
        }
        if (slot == 45) {
            open(player, map);
            return;
        }
        if (slot == 49) {
            previewer.toggle(player, map);
            return;
        }
        if (slot == 53 && click.isRightClick()) {
            switch (holder.category()) {
                case BRIDGES -> map.bridges().clear();
                case BLOCKS -> map.blockedZones().clear();
                case RED_ZONES -> map.team(TeamSide.RED).deployZones().clear();
                case BLUE_ZONES -> map.team(TeamSide.BLUE).deployZones().clear();
                case RED_TOWERS -> map.team(TeamSide.RED).towers().clear();
                case BLUE_TOWERS -> map.team(TeamSide.BLUE).towers().clear();
            }
            registry.save(map);
            player.sendMessage(MM.deserialize("<yellow>已清空 " + holder.category().title() + "。</yellow>"));
            renderList(inv, holder, map);
            return;
        }

        String key = holder.itemKeys().get(slot);
        if (key == null) return;

        if (click.isRightClick()) {
            switch (holder.category()) {
                case BRIDGES -> map.bridges().removeIf(br -> br.id().equalsIgnoreCase(key));
                case BLOCKS -> {
                    int idx = Integer.parseInt(key);
                    if (idx >= 0 && idx < map.blockedZones().size()) map.blockedZones().remove(idx);
                }
                case RED_ZONES -> map.team(TeamSide.RED).deployZones().removeIf(z -> z.id().equalsIgnoreCase(key));
                case BLUE_ZONES -> map.team(TeamSide.BLUE).deployZones().removeIf(z -> z.id().equalsIgnoreCase(key));
                case RED_TOWERS -> map.team(TeamSide.RED).towers().removeIf(t -> t.id().equalsIgnoreCase(key));
                case BLUE_TOWERS -> map.team(TeamSide.BLUE).towers().removeIf(t -> t.id().equalsIgnoreCase(key));
            }
            registry.save(map);
            player.sendMessage(MM.deserialize("<yellow>已删除条目 <white>" + key + "</white> 并自动保存。</yellow>"));
            renderList(inv, holder, map);
        } else {
            RelPos rel = holder.itemCenters().get(slot);
            World w = worldManager.resolveWorld(map.worldName());
            if (rel != null && w != null) {
                player.closeInventory();
                player.setAllowFlight(true);
                player.setFlying(true);
                player.teleport(rel.add(0, 8.0, 0).toWorld(w, map.origin()));
                player.sendMessage(MM.deserialize("<green>已传送至 <yellow>" + key + "</yellow> 上方。</green>"));
            }
        }
    }

    private static void putStatus(Inventory inv, EditorHolder holder, int slot, boolean valid, String title,
                                  List<String> currentLines, String command, List<String> notes) {
        putStatus(inv, holder, slot, valid, title, currentLines, command, notes, null);
    }

    private static void putStatus(Inventory inv, EditorHolder holder, int slot, boolean valid, String title,
                                  List<String> currentLines, String command, List<String> notes, ListCategory listCat) {
        inv.setItem(slot, statusItem(valid, title, currentLines, command, notes, listCat != null));
        if (command != null) holder.commandHints().put(slot, command);
        if (listCat != null) holder.listLinks().put(slot, listCat);
    }

    private static ItemStack statusItem(boolean valid, String title, List<String> currentLines,
                                        String command, List<String> notes, boolean hasSubMenu) {
        Material mat = valid ? Material.LIME_CONCRETE : Material.RED_CONCRETE;
        String name = (valid ? "<green>✔ " : "<red>✖ ") + title + (valid ? " [有效]" : " [缺少/有误]");
        List<String> lore = new ArrayList<>(currentLines);
        lore.add("");
        lore.add("<gold>指令:</gold>");
        lore.add("<aqua>" + command + "</aqua>");
        if (!notes.isEmpty()) {
            lore.add("");
            lore.add("<yellow>注意事项:</yellow>");
            for (String n : notes) lore.add("<gray> · " + n + "</gray>");
        }
        lore.add("");
        lore.add("<green>[左键 聊天栏填入指令模板]</green>");
        if (hasSubMenu) {
            lore.add("<light_purple>[右键 打开已有列表 / 传送查看 / 点击删除]</light_purple>");
        }
        return plain(mat, name, lore);
    }

    private static ItemStack plain(Material mat, String miniName, List<String> miniLore) {
        ItemStack item = new ItemStack(mat);
        item.setData(DataComponentTypes.ITEM_NAME, MM.deserialize(miniName).decoration(TextDecoration.ITALIC, false));
        if (!miniLore.isEmpty()) {
            List<Component> lore = new ArrayList<>(miniLore.size());
            for (String s : miniLore) {
                lore.add(s.isEmpty() ? Component.empty() : MM.deserialize(s).decoration(TextDecoration.ITALIC, false));
            }
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        }
        return item;
    }
}
