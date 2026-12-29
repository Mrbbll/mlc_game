package com.mlc.mlcgames.clash.command;

import com.mlc.mlcgames.clash.map.ArenaWorldManager;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /clash world tp */
public final class ClashWorldCommand {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final ArenaWorldManager worldManager;

    public ClashWorldCommand(ArenaWorldManager worldManager) {
        this.worldManager = worldManager;
    }

    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mlcgames.clash.admin")) {
            sender.sendMessage(MM.deserialize("<red>你没有权限执行此指令。</red>"));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(MM.deserialize("<red>仅玩家可执行此指令。</red>"));
            return true;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("tp")) {
            worldManager.teleportForBuilding(player);
            return true;
        }
        sender.sendMessage(MM.deserialize("<gray>用法: <yellow>/clash world tp</yellow></gray>"));
        return true;
    }
}
