package com.mlc.mlcgames.clash.command;

import com.mlc.mlcgames.clash.ClashModule;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;

/** /clash admin start [mapId] | stop | reload */
public final class ClashAdminCommand {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final ClashModule module;

    public ClashAdminCommand(ClashModule module) {
        this.module = module;
    }

    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mlcgames.clash.admin")) {
            sender.sendMessage(MM.deserialize("<red>你没有权限执行此指令。</red>"));
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(MM.deserialize("<gray>用法: <yellow>/clash admin &lt;start [mapId]|stop|reload&gt;</yellow></gray>"));
            return true;
        }
        switch (args[1].toLowerCase()) {
            case "start" -> {
                String mapId = args.length >= 3 ? args[2] : null;
                boolean ok = module.arena().forceStart(mapId, true);
                sender.sendMessage(MM.deserialize(ok
                        ? "<green>已强制开始 Clash 对局（支持 1v0 单人调试）。</green>"
                        : "<red>无法启动：请确保队列有玩家且存在已启用地图。</red>"));
            }
            case "stop" -> {
                module.arena().forceStop();
                sender.sendMessage(MM.deserialize("<yellow>已强制结束并回滚当前 Clash 对局。</yellow>"));
            }
            case "reload" -> {
                module.reloadAll();
                sender.sendMessage(MM.deserialize("<green>已重载 Clash 配置、44 张卡牌、贴图与地图模板。</green>"));
            }
            default -> sender.sendMessage(MM.deserialize("<gray>用法: <yellow>/clash admin &lt;start [mapId]|stop|reload&gt;</yellow></gray>"));
        }
        return true;
    }
}
