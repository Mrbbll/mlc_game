package com.mlc.mlcgames.clash.command;

import com.mlc.mlcgames.clash.map.ArenaWorldManager;
import com.mlc.mlcgames.clash.map.MapEditorGui;
import com.mlc.mlcgames.clash.map.MapEditorWand;
import com.mlc.mlcgames.clash.map.MapGeometry.Axis;
import com.mlc.mlcgames.clash.map.MapGeometry.Box2D;
import com.mlc.mlcgames.clash.map.MapGeometry.Box3D;
import com.mlc.mlcgames.clash.map.MapGeometry.RelPos;
import com.mlc.mlcgames.clash.map.MapGeometry.SpawnPos;
import com.mlc.mlcgames.clash.map.MapMirrorService;
import com.mlc.mlcgames.clash.map.MapParticlePreviewer;
import com.mlc.mlcgames.clash.map.MapRegistry;
import com.mlc.mlcgames.clash.map.MapTemplate;
import com.mlc.mlcgames.clash.map.MapTemplate.BoundsSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.BridgeSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.DeployZoneSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.MatchmakingSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.ModifiersSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.RiverSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.map.MapValidator;
import com.mlc.mlcgames.clash.state.TeamSide;
import com.mlc.mlcgames.clash.tower.TowerRole;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;

/** 全流程纯游戏内建图与配置指令 (/clash map ...)。 */
public final class ClashMapCommand {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final ArenaWorldManager worldManager;
    private final MapRegistry registry;
    private final MapEditorWand wand;
    private final MapParticlePreviewer previewer;
    private final MapEditorGui editorGui;

    public ClashMapCommand(ArenaWorldManager worldManager, MapRegistry registry,
                           MapEditorWand wand, MapParticlePreviewer previewer, MapEditorGui editorGui) {
        this.worldManager = worldManager;
        this.registry = registry;
        this.wand = wand;
        this.previewer = previewer;
        this.editorGui = editorGui;
    }

    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mlcgames.clash.admin")) {
            sender.sendMessage(MM.deserialize("<red>你没有权限执行此指令。</red>"));
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage(MM.deserialize("<red>仅玩家可执行此指令。</red>"));
            return true;
        }
        if (args.length < 2) {
            sendHelp(p);
            return true;
        }
        try {
            String sub = args[1].toLowerCase();
            switch (sub) {
                case "menu" -> {
                    MapTemplate map = requireMap(args, 2);
                    wand.setActiveMap(p.getUniqueId(), map.id());
                    editorGui.open(p, map);
                }
                case "wand" -> {
                    p.getInventory().addItem(wand.createWand());
                    p.sendMessage(MM.deserialize("<green>已发放 Clash 建图选区魔杖（左键 pos1 / 右键 pos2）。</green>"));
                }
                case "list" -> {
                    p.sendMessage(MM.deserialize("<gold>已注册地图 (" + registry.all().size() + "):</gold>"));
                    for (MapTemplate m : registry.all()) {
                        p.sendMessage(MM.deserialize(" <gray>-</gray> <yellow>" + m.id() + "</yellow> "
                                + (m.enabled() ? "<green>[启用]</green>" : "<red>[未校验]</red>")
                                + " <gray>(" + m.matchmaking().minPlayers() + "-" + m.matchmaking().maxPlayers()
                                + "人, 桥=" + m.bridges().size() + ", 世界=" + m.worldName() + ")</gray>"));
                    }
                }
                case "tp" -> {
                    MapTemplate map = requireMap(args, 2);
                    World w = worldManager.resolveWorld(map.worldName());
                    if (w == null) throw new IllegalStateException("世界未加载: " + map.worldName());
                    p.setAllowFlight(true);
                    p.setFlying(true);
                    p.teleport(map.origin().add(0, 12, 0).toWorld(w, new RelPos(0, 0, 0)));
                    wand.setActiveMap(p.getUniqueId(), map.id());
                    p.sendMessage(MM.deserialize("<green>已传送至地图 <yellow>" + map.id() + "</yellow> 上空。</green>"));
                }
                case "create" -> {
                    if (args.length < 4) throw new IllegalArgumentException("用法: /clash map create <id> <displayName>");
                    String id = args[2].toLowerCase();
                    if (registry.get(id) != null) throw new IllegalStateException("地图 ID 已存在: " + id);
                    String display = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                    Location loc = p.getLocation();
                    double groundY = Math.floor(loc.getY());
                    RelPos origin;
                    MapTemplate map;
                    if (wand.hasSelection(p)) {
                        Box3D wb = wand.requireWorldSelectionBox3D(p);
                        origin = new RelPos((wb.minX() + wb.maxX()) * 0.5, groundY, (wb.minZ() + wb.maxZ()) * 0.5);
                        map = new MapTemplate(id, loc.getWorld().getName(), origin);
                        map.setBounds(new BoundsSpec(
                                new Box3D(wb.minX() - origin.x(), wb.minY() - groundY, wb.minZ() - origin.z(),
                                        wb.maxX() - origin.x(), wb.maxY() - groundY, wb.maxZ() - origin.z()),
                                4, 22
                        ));
                        map.setDisplayName(display);
                        registry.registerAndSave(map);
                        wand.setActiveMap(p.getUniqueId(), id);
                        p.sendMessage(MM.deserialize(String.format(
                                "<green>已按选区创建地图 <yellow>%s</yellow>！自动推算几何中心: <aqua>(%.1f, %.1f, %.1f)</aqua>（兼容奇/偶数格）。</green>",
                                id, origin.x(), origin.y(), origin.z())));
                    } else {
                        origin = new RelPos(Math.floor(loc.getX()) + 0.5, groundY, Math.floor(loc.getZ()) + 0.5);
                        map = new MapTemplate(id, loc.getWorld().getName(), origin);
                        map.setDisplayName(display);
                        registry.registerAndSave(map);
                        wand.setActiveMap(p.getUniqueId(), id);
                        p.sendMessage(MM.deserialize("<green>已创建地图模板 <yellow>" + id
                                + "</yellow>；接下来用魔杖框选大边界并执行 <aqua>/clash map setbounds " + id
                                + " &lt;flyMinY&gt; &lt;flyMaxY&gt;</aqua> 即可自动推算精确中心。</green>"));
                    }
                }
                case "setbounds" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 5) throw new IllegalArgumentException("用法: /clash map setbounds <id> <flyMinY> <flyMaxY>");
                    Box3D wb = wand.requireWorldSelectionBox3D(p);
                    double fMin = Double.parseDouble(args[3]);
                    double fMax = Double.parseDouble(args[4]);
                    // 自动推算整个大边界的精确 X/Z 几何中心（偶数格落在整数线，奇数格落在 .5）
                    RelPos newOrigin = new RelPos((wb.minX() + wb.maxX()) * 0.5, map.origin().y(), (wb.minZ() + wb.maxZ()) * 0.5);
                    map.recenterOrigin(newOrigin);
                    Box3D relBounds = new Box3D(
                            wb.minX() - newOrigin.x(), wb.minY() - newOrigin.y(), wb.minZ() - newOrigin.z(),
                            wb.maxX() - newOrigin.x(), wb.maxY() - newOrigin.y(), wb.maxZ() - newOrigin.z()
                    );
                    map.setBounds(new BoundsSpec(relBounds, fMin, fMax));
                    registry.save(map);
                    int sizeX = (int) Math.round(wb.maxX() - wb.minX());
                    int sizeZ = (int) Math.round(wb.maxZ() - wb.minZ());
                    p.sendMessage(MM.deserialize(String.format(
                            "<green>已更新 bounds（%d×%d 格）与飞行高度 [%s, %s]！</green>\n<gray>已自动推算对称中心 origin: <aqua>(%.1f, %.1f, %.1f)</aqua>，并同步平移已有元素坐标。</gray>",
                            sizeX, sizeZ, fMin, fMax, newOrigin.x(), newOrigin.y(), newOrigin.z())));
                }
                case "setgroundy" -> {
                    MapTemplate map = requireMap(args, 2);
                    double newY = Math.floor(p.getLocation().getY());
                    RelPos newOrigin = new RelPos(map.origin().x(), newY, map.origin().z());
                    map.recenterOrigin(newOrigin);
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已将地面基准高度 origin.y 更新为 <aqua>" + newY + "</aqua>（已自动平移已有相对 Y）。</green>"));
                }
                case "info" -> {
                    MapTemplate map = requireMap(args, 2);
                    p.sendMessage(MM.deserialize(String.format(
                            "<gold>══ 地图详情: %s (%s) ══</gold>\n"
                                    + "<gray>世界: <white>%s</white> | 中心 origin: <aqua>(%.1f, %.1f, %.1f)</aqua> | 河道轴: <yellow>%s</yellow> 半宽 %.1f</gray>\n"
                                    + "<gray>禁放区: <white>%d</white> 个 | 桥梁: <white>%d</white> 座 | 红塔: <white>%d</white> | 蓝塔: <white>%d</white></gray>",
                            map.id(), map.enabled() ? "<green>启用</green>" : "<red>未校验</red>",
                            map.worldName(), map.origin().x(), map.origin().y(), map.origin().z(),
                            map.river().axis(), map.river().halfWidth(),
                            map.blockedZones().size(), map.bridges().size(),
                            map.team(TeamSide.RED).towers().size(), map.team(TeamSide.BLUE).towers().size())));
                    for (int i = 0; i < map.blockedZones().size(); i++) {
                        Box2D b = map.blockedZones().get(i);
                        p.sendMessage(MM.deserialize(String.format(" <red>block[%d]</red> <gray>(%.1f, %.1f) ~ (%.1f, %.1f)</gray>",
                                i, b.minX(), b.minZ(), b.maxX(), b.maxZ())));
                    }
                    for (BridgeSpec br : map.bridges()) {
                        p.sendMessage(MM.deserialize(String.format(" <gold>bridge %s</gold> <gray>center=(%.1f, %.1f)</gray>",
                                br.id(), br.center().x(), br.center().z())));
                    }
                    for (TeamSide side : TeamSide.values()) {
                        for (DeployZoneSpec z : map.team(side).deployZones()) {
                            p.sendMessage(MM.deserialize(" " + side.miniMessageTag() + "zone " + z.id()
                                    + "</" + side.name().toLowerCase() + "> <gray>(" + z.boxes().size() + "框"
                                    + (z.unlockedByTower() != null ? ", 依赖=" + z.unlockedByTower() : ", 默认") + ")</gray>"));
                        }
                        for (TowerSpec t : map.team(side).towers()) {
                            p.sendMessage(MM.deserialize(" " + side.miniMessageTag() + "tower " + t.id()
                                    + "</" + side.name().toLowerCase() + "> <gray>(" + t.role() + ")</gray>"));
                        }
                    }
                }
                case "delete" -> {
                    MapTemplate map = requireMap(args, 2);
                    previewer.stopAll();
                    registry.delete(map.id());
                    p.sendMessage(MM.deserialize("<yellow>已删除地图模板 <white>" + map.id() + "</white> 及其配置文件。</yellow>"));
                }
                case "delblock" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 4 || "list".equalsIgnoreCase(args[3])) {
                        p.sendMessage(MM.deserialize("<gold>禁放区列表 (" + map.blockedZones().size() + "):</gold>"));
                        for (int i = 0; i < map.blockedZones().size(); i++) {
                            Box2D b = map.blockedZones().get(i);
                            p.sendMessage(MM.deserialize(String.format(" <yellow>[%d]</yellow> <gray>(%.1f, %.1f) ~ (%.1f, %.1f)</gray>",
                                    i, b.minX(), b.minZ(), b.maxX(), b.maxZ())));
                        }
                        p.sendMessage(MM.deserialize("<gray>删除用法: /clash map delblock " + map.id() + " &lt;编号|all&gt;</gray>"));
                    } else if ("all".equalsIgnoreCase(args[3])) {
                        int n = map.blockedZones().size();
                        map.blockedZones().clear();
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<yellow>已清空 " + n + " 个禁放区。</yellow>"));
                    } else {
                        int idx = Integer.parseInt(args[3]);
                        if (idx < 0 || idx >= map.blockedZones().size()) {
                            throw new IllegalArgumentException("编号越界（有效范围 0~" + (map.blockedZones().size() - 1) + "）");
                        }
                        map.blockedZones().remove(idx);
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<yellow>已删除禁放区 #" + idx + "（剩余 " + map.blockedZones().size() + " 个）。</yellow>"));
                    }
                }
                case "delbridge" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 4) throw new IllegalArgumentException("用法: /clash map delbridge <id> <bridgeId|all>");
                    if ("all".equalsIgnoreCase(args[3])) {
                        int n = map.bridges().size();
                        map.bridges().clear();
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<yellow>已清空 " + n + " 座桥梁。</yellow>"));
                    } else {
                        boolean removed = map.bridges().removeIf(br -> br.id().equalsIgnoreCase(args[3]));
                        if (!removed) throw new IllegalStateException("找不到桥梁: " + args[3]);
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<yellow>已删除桥梁 " + args[3] + "。</yellow>"));
                    }
                }
                case "delzone" -> {
                    MapTemplate map = requireMap(args, 2);
                    TeamSide side = requireSide(args, 3);
                    if (args.length < 5) throw new IllegalArgumentException("用法: /clash map delzone <id> <RED|BLUE> <zoneId|all>");
                    if ("all".equalsIgnoreCase(args[4])) {
                        int n = map.team(side).deployZones().size();
                        map.team(side).deployZones().clear();
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<yellow>已清空 " + side.displayName() + " 的 " + n + " 个部署区。</yellow>"));
                    } else {
                        boolean removed = map.team(side).deployZones().removeIf(z -> z.id().equalsIgnoreCase(args[4]));
                        if (!removed) throw new IllegalStateException("找不到部署区: " + args[4]);
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<yellow>已删除 " + side.displayName() + " 部署区 " + args[4] + "。</yellow>"));
                    }
                }
                case "deltower" -> {
                    MapTemplate map = requireMap(args, 2);
                    TeamSide side = requireSide(args, 3);
                    if (args.length < 5) throw new IllegalArgumentException("用法: /clash map deltower <id> <RED|BLUE> <towerId|all>");
                    if ("all".equalsIgnoreCase(args[4])) {
                        int n = map.team(side).towers().size();
                        map.team(side).towers().clear();
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<yellow>已清空 " + side.displayName() + " 的 " + n + " 座防御塔。</yellow>"));
                    } else {
                        boolean removed = map.team(side).towers().removeIf(t -> t.id().equalsIgnoreCase(args[4]));
                        if (!removed) throw new IllegalStateException("找不到防御塔: " + args[4]);
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<yellow>已删除 " + side.displayName() + " 防御塔 " + args[4] + "。</yellow>"));
                    }
                }
                case "setriver" -> {
                    MapTemplate map = requireMap(args, 2);
                    Box3D wb = wand.requireWorldSelectionBox3D(p);
                    double widthX = wb.maxX() - wb.minX();
                    double widthZ = wb.maxZ() - wb.minZ();
                    Axis axis;
                    double center;
                    double halfW;
                    if (widthX >= widthZ) {
                        // 河流沿 X 方向延伸、沿 Z 方向较窄 → 红蓝沿 Z 轴对抗
                        axis = Axis.Z;
                        center = (wb.minZ() + wb.maxZ()) * 0.5 - map.origin().z();
                        halfW = widthZ * 0.5;
                    } else {
                        // 河流沿 Z 方向延伸、沿 X 方向较窄 → 红蓝沿 X 轴对抗
                        axis = Axis.X;
                        center = (wb.minX() + wb.maxX()) * 0.5 - map.origin().x();
                        halfW = widthX * 0.5;
                    }
                    map.setRiver(new RiverSpec(axis, center, halfW));
                    registry.save(map);
                    p.sendMessage(MM.deserialize(String.format(
                            "<green>已按选区（%d×%d 格）设置河流！</green>\n<gray>自动推算对抗轴: <yellow>%s</yellow> | 中心: <aqua>%.1f</aqua> | 半宽: <aqua>%.1f</aqua></gray>\n<gray>提示: 若需要河道禁止放兵/盖建筑，保持当前选区再执行 <aqua>/clash map addblock %s</aqua></gray>",
                            (int) Math.round(widthX), (int) Math.round(widthZ), axis, center, halfW, map.id())));
                }
                case "addblock" -> {
                    MapTemplate map = requireMap(args, 2);
                    Box2D box = wand.requireSelectionBox2D(p, map.origin());
                    map.blockedZones().add(box);
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已添加禁放区矩形（当前共 " + map.blockedZones().size() + " 个）。</green>"));
                }
                case "addbridge" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 4) throw new IllegalArgumentException("用法: /clash map addbridge <id> <bridgeId>");
                    String bridgeId = args[3];
                    Box3D b = wand.requireSelectionBox3D(p, map.origin());
                    double surfaceY = b.maxY();
                    RelPos center = new RelPos(b.center().x(), surfaceY, b.center().z());
                    RelPos redEntry, blueEntry;
                    if (map.river().axis() == Axis.Z) {
                        redEntry = new RelPos(center.x(), surfaceY, b.minZ() - 1.0);
                        blueEntry = new RelPos(center.x(), surfaceY, b.maxZ() + 1.0);
                    } else {
                        redEntry = new RelPos(b.minX() - 1.0, surfaceY, center.z());
                        blueEntry = new RelPos(b.maxX() + 1.0, surfaceY, center.z());
                    }
                    map.bridges().removeIf(br -> br.id().equalsIgnoreCase(bridgeId));
                    map.bridges().add(new BridgeSpec(bridgeId, redEntry, center, blueEntry));
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已录入桥梁 <yellow>" + bridgeId + "</yellow>（已自动推导三路点）。</green>"));
                }
                case "setspawn" -> {
                    MapTemplate map = requireMap(args, 2);
                    TeamSide side = requireSide(args, 3);
                    RelPos rel = RelPos.fromWorld(p.getLocation(), map.origin());
                    map.team(side).setCommanderSpawn(new SpawnPos(rel.x(), rel.y(), rel.z(), p.getLocation().getYaw(), p.getLocation().getPitch()));
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已设置 " + side.displayName() + " 指挥官出生点。</green>"));
                }
                case "addzone" -> {
                    MapTemplate map = requireMap(args, 2);
                    TeamSide side = requireSide(args, 3);
                    if (args.length < 5) throw new IllegalArgumentException("用法: /clash map addzone <id> <RED|BLUE> <zoneId> [unlockByTowerId]");
                    String zoneId = args[4];
                    String unlockBy = args.length >= 6 ? args[5].toUpperCase() : null;
                    Box2D box = wand.requireSelectionBox2D(p, map.origin());
                    DeployZoneSpec existing = map.team(side).deployZones().stream()
                            .filter(z -> z.id().equalsIgnoreCase(zoneId)).findFirst().orElse(null);
                    if (existing != null) {
                        existing.boxes().add(box);
                    } else {
                        map.team(side).deployZones().add(new DeployZoneSpec(zoneId, unlockBy == null, unlockBy, List.of(box)));
                    }
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已添加部署区 <yellow>" + zoneId + "</yellow> 矩形框"
                            + (unlockBy != null ? "（解锁依赖: " + unlockBy + "）" : "（默认解锁）") + "。</green>"));
                }
                case "addtower" -> {
                    MapTemplate map = requireMap(args, 2);
                    TeamSide side = requireSide(args, 3);
                    if (args.length < 6) throw new IllegalArgumentException("用法: /clash map addtower <id> <RED|BLUE> <towerId> <PRINCESS|KING>");
                    String towerId = args[4].toUpperCase();
                    if (!towerId.startsWith(side.towerPrefix())) {
                        throw new IllegalArgumentException(side.displayName() + " 塔 ID 必须以 " + side.towerPrefix() + " 开头！");
                    }
                    TowerRole role = TowerRole.parse(args[5]);
                    if (role == null) throw new IllegalArgumentException("塔角色只能是 PRINCESS 或 KING");
                    Box3D struct = wand.requireSelectionBox3D(p, map.origin());
                    // hitbox 严格使用完整选区最低点到最高点，shootOrigin 贴合塔顶面（不再多加 +0.2）
                    Box3D hitbox = struct;
                    RelPos shoot = new RelPos(struct.center().x(), struct.maxY(), struct.center().z());
                    RelPos hpDisp = new RelPos(shoot.x(), shoot.y() + 2.2, shoot.z());
                    map.team(side).towers().removeIf(t -> t.id().equalsIgnoreCase(towerId));
                    map.team(side).towers().add(new TowerSpec(towerId, role, hitbox, struct, shoot, hpDisp));
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已录入 " + side.displayName() + " " + role.displayName()
                            + " <yellow>" + towerId + "</yellow>（hitbox 已自动并入禁放区）。</green>"));
                }
                case "setplayers" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 5) throw new IllegalArgumentException("用法: /clash map setplayers <id> <min> <max>");
                    int min = Integer.parseInt(args[3]);
                    int max = Integer.parseInt(args[4]);
                    map.setMatchmaking(new MatchmakingSpec(min, max, map.matchmaking().weight()));
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已更新人数范围: " + min + " ~ " + max + "</green>"));
                }
                case "seticon" -> {
                    MapTemplate map = requireMap(args, 2);
                    Material mat = p.getInventory().getItemInMainHand().getType();
                    if (mat.isAir()) throw new IllegalArgumentException("请先主手拿一个原版物品作为投票图标。");
                    map.setIcon(mat);
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已将投票图标设为 <yellow>" + mat.name() + "</yellow>。</green>"));
                }
                case "setweight" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 4) throw new IllegalArgumentException("用法: /clash map setweight <id> <weight>");
                    int w = Math.max(1, Integer.parseInt(args[3]));
                    map.setMatchmaking(new MatchmakingSpec(map.matchmaking().minPlayers(), map.matchmaking().maxPlayers(), w));
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已设置地图权重: " + w + "</green>"));
                }
                case "setmodifier" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 5) throw new IllegalArgumentException("用法: /clash map setmodifier <id> <elixirMultiplier> <allowRiverJump>");
                    double mult = Double.parseDouble(args[3]);
                    boolean jump = Boolean.parseBoolean(args[4]);
                    map.setModifiers(new ModifiersSpec(mult, jump));
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已设置地图规则: 回费倍率=" + mult + "x, 跳河=" + jump + "</green>"));
                }
                case "mirror" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 4) throw new IllegalArgumentException("用法: /clash map mirror <id> <RED_TO_BLUE|BLUE_TO_RED>");
                    String dir = args[3].toUpperCase();
                    if ("RED_TO_BLUE".equals(dir)) MapMirrorService.mirror(map, TeamSide.RED, TeamSide.BLUE);
                    else if ("BLUE_TO_RED".equals(dir)) MapMirrorService.mirror(map, TeamSide.BLUE, TeamSide.RED);
                    else throw new IllegalArgumentException("方向只能是 RED_TO_BLUE 或 BLUE_TO_RED");
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>镜像完成！已自动翻转 RED_ ↔ BLUE_ 前缀与依赖。</green>"));
                }
                case "preview" -> {
                    MapTemplate map = requireMap(args, 2);
                    previewer.toggle(p, map);
                }
                case "validate" -> {
                    MapTemplate map = requireMap(args, 2);
                    List<String> errors = MapValidator.validate(map);
                    if (errors.isEmpty()) {
                        map.setEnabled(true);
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<green><bold>✔ 校验通过！地图 [" + map.id() + "] 已自动启用上线。</bold></green>"));
                    } else {
                        map.setEnabled(false);
                        registry.save(map);
                        p.sendMessage(MM.deserialize("<red>校验未通过（共 " + errors.size() + " 项）：</red>"));
                        for (String e : errors) p.sendMessage(MM.deserialize(" <red>-</red> <gray>" + e + "</gray>"));
                    }
                }
                default -> sendHelp(p);
            }
        } catch (Exception e) {
            p.sendMessage(MM.deserialize("<red>操作失败: " + e.getMessage() + "</red>"));
        }
        return true;
    }

    private MapTemplate requireMap(String[] args, int idx) {
        if (args.length <= idx) throw new IllegalArgumentException("缺少地图 ID 参数。");
        MapTemplate map = registry.get(args[idx]);
        if (map == null) throw new IllegalStateException("找不到地图: " + args[idx]);
        return map;
    }

    private TeamSide requireSide(String[] args, int idx) {
        if (args.length <= idx) throw new IllegalArgumentException("缺少阵营参数 RED/BLUE。");
        TeamSide side = TeamSide.parse(args[idx]);
        if (side == null) throw new IllegalArgumentException("阵营只能是 RED 或 BLUE。");
        return side;
    }

    private void sendHelp(Player p) {
        p.sendMessage(MM.deserialize(
                "<gold>Clash 建图指令:</gold>\n"
                        + "<yellow>/clash map menu &lt;id&gt;|wand|list|info &lt;id&gt;|tp &lt;id&gt;|create &lt;id&gt; &lt;name&gt;|delete &lt;id&gt;</yellow>\n"
                        + "<yellow>/clash map setbounds|setgroundy|setriver|addblock|addbridge|setspawn|addzone|addtower</yellow>\n"
                        + "<yellow>/clash map delblock|delbridge|delzone|deltower</yellow>\n"
                        + "<yellow>/clash map setplayers|seticon|setweight|setmodifier|mirror|preview|validate</yellow>"));
    }
}
