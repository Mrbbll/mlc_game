package com.mlc.mlcgames.clash.command;

import com.mlc.mlcgames.clash.ClashModule;
import com.mlc.mlcgames.clash.map.MapTemplate;
import com.mlc.mlcgames.clash.map.MapVoteGui;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** /clash 总命令分发与 Tab 补全。 */
public final class ClashCommand implements TabExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();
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
            sender.sendMessage(MM.deserialize("<gold>ClashMC:</gold> <yellow>/clash join | leave | deck | vote</yellow>"));
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "join" -> {
                if (!(sender instanceof Player p)) return true;
                module.arena().join(p);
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
                MapVoteGui.open(p, module.arena().mapSelector());
            }
            case "world" -> worldCmd.execute(sender, args);
            case "map" -> mapCmd.execute(sender, args);
            case "admin" -> adminCmd.execute(sender, args);
            default -> sender.sendMessage(MM.deserialize("<gold>ClashMC:</gold> <yellow>/clash join | leave | deck | vote</yellow>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of("join", "leave", "deck", "vote"));
            if (sender.hasPermission("mlcgames.clash.admin")) out.addAll(List.of("world", "map", "admin"));
        } else if (args.length == 2 && sender.hasPermission("mlcgames.clash.admin")) {
            switch (args[0].toLowerCase()) {
                case "world" -> out.add("tp");
                case "admin" -> out.addAll(List.of("start", "stop", "reload"));
                case "map" -> out.addAll(List.of("wand", "list", "tp", "create", "setbounds", "setriver",
                        "addblock", "addbridge", "setspawn", "addzone", "addtower",
                        "setplayers", "seticon", "setweight", "setmodifier", "mirror", "preview", "validate"));
                default -> {}
            }
        } else if (args.length == 3 && sender.hasPermission("mlcgames.clash.admin")) {
            if ("map".equalsIgnoreCase(args[0]) || ("admin".equalsIgnoreCase(args[0]) && "start".equalsIgnoreCase(args[1]))) {
                for (MapTemplate m : module.mapRegistry().all()) out.add(m.id());
            }
        }
        String prefix = args[args.length - 1].toLowerCase();
        out.removeIf(s -> !s.toLowerCase().startsWith(prefix));
        return out;
    }
}
