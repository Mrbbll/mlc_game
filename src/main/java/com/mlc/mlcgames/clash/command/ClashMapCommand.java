package com.mlc.mlcgames.clash.command;

import com.mlc.mlcgames.clash.map.ArenaWorldManager;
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

    public ClashMapCommand(ArenaWorldManager worldManager, MapRegistry registry,
                           MapEditorWand wand, MapParticlePreviewer previewer) {
        this.worldManager = worldManager;
        this.registry = registry;
        this.wand = wand;
        this.previewer = previewer;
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
                    RelPos origin = new RelPos(Math.floor(loc.getX()) + 0.5, Math.floor(loc.getY()), Math.floor(loc.getZ()) + 0.5);
                    MapTemplate map = new MapTemplate(id, loc.getWorld().getName(), origin);
                    map.setDisplayName(display);
                    registry.registerAndSave(map);
                    wand.setActiveMap(p.getUniqueId(), id);
                    p.sendMessage(MM.deserialize("<green>已创建地图模板 <yellow>" + id + "</yellow>，origin 已设为你当前脚下。</green>"));
                }
                case "setbounds" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 5) throw new IllegalArgumentException("用法: /clash map setbounds <id> <flyMinY> <flyMaxY>");
                    Box3D box = wand.requireSelectionBox3D(p, map.origin());
                    double fMin = Double.parseDouble(args[3]);
                    double fMax = Double.parseDouble(args[4]);
                    map.setBounds(new BoundsSpec(box, fMin, fMax));
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已更新 bounds 与飞行高度区间 [" + fMin + ", " + fMax + "]。</green>"));
                }
                case "setriver" -> {
                    MapTemplate map = requireMap(args, 2);
                    if (args.length < 5) throw new IllegalArgumentException("用法: /clash map setriver <id> <X|Z> <halfWidth>");
                    Axis axis = Axis.parse(args[3]);
                    double halfW = Double.parseDouble(args[4]);
                    map.setRiver(new RiverSpec(axis, 0.0, halfW));
                    registry.save(map);
                    p.sendMessage(MM.deserialize("<green>已设置河道轴 <yellow>" + axis + "</yellow> 半宽 <yellow>" + halfW + "</yellow>。</green>"));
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
                    RelPos center = new RelPos(b.center().x(), 0, b.center().z());
                    RelPos redEntry, blueEntry;
                    if (map.river().axis() == Axis.Z) {
                        redEntry = new RelPos(center.x(), 0, b.minZ() - 1.0);
                        blueEntry = new RelPos(center.x(), 0, b.maxZ() + 1.0);
                    } else {
                        redEntry = new RelPos(b.minX() - 1.0, 0, center.z());
                        blueEntry = new RelPos(b.maxX() + 1.0, 0, center.z());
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
                    Box3D hitbox = new Box3D(struct.minX(), struct.minY(), struct.minZ(),
                            struct.maxX(), Math.max(struct.minY() + 1, struct.maxY() - 1.0), struct.maxZ());
                    RelPos shoot = new RelPos(struct.center().x(), struct.maxY() + 0.2, struct.center().z());
                    RelPos hpDisp = new RelPos(shoot.x(), shoot.y() + 2.0, shoot.z());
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
                        + "<yellow>/clash map wand|list|tp &lt;id&gt;|create &lt;id&gt; &lt;name&gt;</yellow>\n"
                        + "<yellow>/clash map setbounds|setriver|addblock|addbridge|setspawn|addzone|addtower</yellow>\n"
                        + "<yellow>/clash map setplayers|seticon|setweight|setmodifier|mirror|preview|validate</yellow>"));
    }
}
