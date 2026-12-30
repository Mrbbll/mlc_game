package com.mlc.mlcgames.clash.command;

import com.mlc.mlcgames.clash.ClashModule;
import com.mlc.mlcgames.clash.map.MapTemplate;
import com.mlc.mlcgames.clash.map.MapTemplate.BridgeSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.DeployZoneSpec;
import com.mlc.mlcgames.clash.map.MapTemplate.TowerSpec;
import com.mlc.mlcgames.clash.map.MapVoteGui;
import com.mlc.mlcgames.clash.state.TeamSide;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** /clash 总命令分发与上下文感知智能 Tab 补全。 */
public final class ClashCommand implements TabExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final List<String> MAP_SUBCMDS = List.of(
            "menu", "wand", "list", "info", "tp", "create", "delete",
            "setbounds", "setgroundy", "setriver",
            "addblock", "addbridge", "setspawn", "addzone", "addtower",
            "delblock", "delbridge", "delzone", "deltower",
            "setplayers", "seticon", "setweight", "setmodifier", "mirror", "preview", "validate"
    );

    private final ClashModule module;
    private final ClashWorldCommand worldCmd;
    private final ClashMapCommand mapCmd;
    private final ClashAdminCommand adminCmd;

    public ClashCommand(ClashModule module, ClashWorldCommand worldCmd, ClashMapCommand mapCmd, ClashAdminCommand adminCmd) {
        this.module = module;
        this.worldCmd = worldCmd;
        this.mapCmd = mapCmd;
        this.adminCmd = adminCmd;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(MM.deserialize("<gold>ClashMC:</gold> <yellow>/clash prepare | start | leave | deck | vote</yellow>"));
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "prepare" -> {
                int prepared = module.arena().prepareAll();
                if (prepared < 0) {
                    sender.sendMessage(MM.deserialize("<red>当前对局正在进行或结算中，无法重新进入准备状态。</red>"));
                } else if (prepared == 0) {
                    sender.sendMessage(MM.deserialize("<yellow>clash_prepareteam（及 clash_red / clash_blue）中当前没有在线玩家。</yellow>"));
                } else {
                    sender.sendMessage(MM.deserialize("<green>已让 <white>" + prepared + "</white> 名玩家进入准备状态（已发选卡书与投票地图；执行 /clash start 开始）。</green>"));
                }
            }
            case "start" -> {
                String mapId = args.length >= 2 ? args[1] : null;
                boolean ok = module.arena().forceStart(mapId, false);
                sender.sendMessage(MM.deserialize(ok
                        ? "<green>Clash 对局已开始！</green>"
                        : "<red>无法开始：需要至少 2 名玩家且存在已启用地图，且当前无正在进行的对局（单人调试请用 /clash admin start）。</red>"));
            }
            case "leave" -> {
                if (!(sender instanceof Player p)) return true;
                module.arena().leave(p.getUniqueId());
            }
            case "deck" -> {
                if (!(sender instanceof Player p)) return true;
                module.deckGui().open(p);
            }
            case "vote" -> {
                if (!(sender instanceof Player p)) return true;
                MapVoteGui.open(p, module.arena());
            }
            case "world" -> worldCmd.execute(sender, args);
            case "map" -> mapCmd.execute(sender, args);
            case "admin" -> adminCmd.execute(sender, args);
            default -> sender.sendMessage(MM.deserialize("<gold>ClashMC:</gold> <yellow>/clash prepare | start | leave | deck | vote</yellow>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        boolean isAdmin = sender.hasPermission("mlcgames.clash.admin");

        if (args.length == 1) {
            out.addAll(List.of("prepare", "start", "leave", "deck", "vote"));
            if (isAdmin) out.addAll(List.of("world", "map", "admin"));
        } else if (args.length == 2 && "start".equalsIgnoreCase(args[0])) {
            for (MapTemplate m : module.mapRegistry().enabledMaps()) out.add(m.id());
        } else if (isAdmin) {
            String top = args[0].toLowerCase();
            if ("world".equals(top) && args.length == 2) {
                out.add("tp");
            } else if ("admin".equals(top)) {
                if (args.length == 2) {
                    out.addAll(List.of("start", "stop", "reload"));
                } else if (args.length == 3 && "start".equalsIgnoreCase(args[1])) {
                    var enabled = module.mapRegistry().enabledMaps();
                    if (!enabled.isEmpty()) {
                        for (MapTemplate m : enabled) out.add(m.id());
                    } else {
                        for (MapTemplate m : module.mapRegistry().all()) out.add(m.id());
                    }
                }
            } else if ("map".equals(top)) {
                completeMap(args, out);
            }
        }

        String prefix = args[args.length - 1].toLowerCase();
        out.removeIf(s -> !s.toLowerCase().startsWith(prefix));
        return out;
    }

    private void completeMap(String[] args, List<String> out) {
        if (args.length == 2) {
            out.addAll(MAP_SUBCMDS);
            return;
        }
        String sub = args[1].toLowerCase();

        // args[2]: 地图 ID
        if (args.length == 3) {
            if ("create".equals(sub)) {
                out.add("<new_map_id>");
            } else if (!"wand".equals(sub) && !"list".equals(sub)) {
                for (MapTemplate m : module.mapRegistry().all()) out.add(m.id());
            }
            return;
        }

        MapTemplate map = module.mapRegistry().get(args[2]);

        // args[3]
        if (args.length == 4) {
            switch (sub) {
                case "create" -> out.add("<display_name>");
                case "setbounds" -> out.addAll(List.of("4", "6", "8"));
                case "addbridge" -> {
                    out.addAll(List.of("left", "mid", "right"));
                    if (map != null) {
                        for (BridgeSpec br : map.bridges()) {
                            if (!out.contains(br.id())) out.add(br.id());
                        }
                    }
                }
                case "delbridge" -> {
                    if (map != null) {
                        for (BridgeSpec br : map.bridges()) out.add(br.id());
                    }
                    out.add("all");
                }
                case "delblock" -> {
                    if (map != null) {
                        for (int i = 0; i < map.blockedZones().size(); i++) out.add(String.valueOf(i));
                    }
                    out.addAll(List.of("list", "all"));
                }
                case "setspawn", "addzone", "delzone", "addtower", "deltower" -> out.addAll(List.of("RED", "BLUE"));
                case "mirror" -> out.addAll(List.of("RED_TO_BLUE", "BLUE_TO_RED"));
                case "setplayers" -> out.addAll(List.of("1", "2", "4", "6", "8"));
                case "setweight" -> out.addAll(List.of("5", "10", "20"));
                case "setmodifier" -> out.addAll(List.of("1.0", "1.5", "2.0"));
                default -> {}
            }
            return;
        }

        // args[4]
        if (args.length == 5) {
            TeamSide side = TeamSide.parse(args[3]);
            switch (sub) {
                case "setbounds" -> out.addAll(List.of("18", "22", "28"));
                case "setplayers" -> out.addAll(List.of("2", "4", "8", "12", "20"));
                case "setmodifier" -> out.addAll(List.of("true", "false"));
                case "addzone" -> {
                    if (side != null) {
                        String low = side.name().toLowerCase();
                        out.addAll(List.of(low + "_base", low + "_pocket_left", low + "_pocket_right", low + "_pocket_mid"));
                        if (map != null) {
                            for (DeployZoneSpec z : map.team(side).deployZones()) {
                                if (!out.contains(z.id())) out.add(z.id());
                            }
                        }
                    }
                }
                case "delzone" -> {
                    if (map != null && side != null) {
                        for (DeployZoneSpec z : map.team(side).deployZones()) out.add(z.id());
                    }
                    out.add("all");
                }
                case "addtower" -> {
                    if (side != null) {
                        String p = side.towerPrefix();
                        out.addAll(List.of(p + "LEFT_PRINCESS", p + "RIGHT_PRINCESS", p + "MID_PRINCESS", p + "KING"));
                        if (map != null) {
                            for (TowerSpec t : map.team(side).towers()) {
                                if (!out.contains(t.id())) out.add(t.id());
                            }
                        }
                    }
                }
                case "deltower" -> {
                    if (map != null && side != null) {
                        for (TowerSpec t : map.team(side).towers()) out.add(t.id());
                    }
                    out.add("all");
                }
                default -> {}
            }
            return;
        }

        // args[5]
        if (args.length == 6) {
            TeamSide side = TeamSide.parse(args[3]);
            if ("addtower".equals(sub)) {
                out.addAll(List.of("PRINCESS", "KING"));
            } else if ("addzone".equals(sub) && map != null && side != null) {
                // 口袋区优先补全敌方已有塔 ID
                for (TowerSpec t : map.team(side.opposite()).towers()) out.add(t.id());
                for (TowerSpec t : map.team(side).towers()) out.add(t.id());
            }
        }
    }
}
