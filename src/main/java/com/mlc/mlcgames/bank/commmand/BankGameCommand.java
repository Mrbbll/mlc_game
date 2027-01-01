package com.mlc.mlcgames.bank.commmand;

import com.mlc.mlcgames.bank.Bankgamesidebar;
import com.mlc.mlcgames.bank.menus.BankConfigMenu;
import com.mlc.mlcgames.bank.menus.bankmenus;
import com.mlc.mlcgames.bank.utils.Bankgameinit;
import com.mlc.mlcgames.bank.utils.Gamemode;
import com.mlc.mlcgames.bank.utils.end.Endgame;
import com.mlc.mlcgames.bank.utils.prepare.Gameprepare;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.fileConfiguration;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class BankGameCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of("prepare", "end", "reload", "config", "help");
    private static final List<String> MODES = List.of("thiefvspolice", "thiefvsthief");
    private static final List<String> CONFIG_PAGES = List.of("main", "locations");

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        if (!sender.isOp() && !sender.hasPermission("mlcgames.bankgame.admin")) {
            sender.sendMessage(Component.text("你没有权限使用抢银行管理命令。", NamedTextColor.RED));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "prepare" -> handlePrepare(sender, args);
            case "end" -> handleEnd(sender);
            case "reload" -> handleReload(sender);
            case "config" -> handleConfig(sender, args);
            case "help" -> sendHelp(sender, label);
            default -> {
                sender.sendMessage(miniMessage.deserialize("<red>未知子命令：<yellow>" + args[0]));
                sendHelp(sender, label);
            }
        }
        return true;
    }

    private void handlePrepare(CommandSender sender, String[] args) {
        if (bankgame.isStart || bankgame.gameprepared) {
            sender.sendMessage(Component.text("游戏已准备或已开始，不能重复准备。", NamedTextColor.RED));
            return;
        }

        if (args.length >= 2) {
            switch (args[1].toLowerCase(Locale.ROOT)) {
                case "thiefvsthief" -> bankgame.gamemode = Gamemode.thiefvsthief;
                case "thiefvspolice" -> bankgame.gamemode = Gamemode.thiefvspolice;
                default -> {
                    sender.sendMessage(Component.text("无效模式，请使用 thiefvspolice 或 thiefvsthief。", NamedTextColor.RED));
                    return;
                }
            }
        }

        bankmenus.init();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Bankgamesidebar.showsidebar(player);
            player.setGameMode(GameMode.ADVENTURE);
            Gameprepare.prepare(player, bankgame.gamemode);
        }
        sender.sendMessage(miniMessage.deserialize("<green>[抢银行] 已开启 <yellow>" + bankgame.gamemode.getChineseName() + " <green>准备阶段。"));
    }

    private void handleEnd(CommandSender sender) {
        Endgame.endgame();
        sender.sendMessage(Component.text("[抢银行] 已结束当前对局并清理场地。", NamedTextColor.GREEN));
    }

    private void handleReload(CommandSender sender) {
        if (bankgame.isStart) {
            sender.sendMessage(Component.text("对局正在进行中，请先使用 /bankgame end 结束对局再重载。", NamedTextColor.RED));
            return;
        }
        instance.reloadConfig();
        fileConfiguration = instance.getConfig();
        Bankgameinit.init();
        sender.sendMessage(Component.text("[抢银行] 配置已重载完成。", NamedTextColor.GREEN));
    }

    private void handleConfig(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("只有游戏内玩家才能打开配置菜单。", NamedTextColor.RED));
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("locations")) {
            BankConfigMenu.openLocationsMenu(player);
        } else {
            BankConfigMenu.openMainMenu(player);
        }
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage(miniMessage.deserialize("<gold><b>===== 抢银行指令帮助 ====="));
        sender.sendMessage(miniMessage.deserialize("<yellow>/" + label + " prepare [thiefvspolice|thiefvsthief] <gray>- 开启游戏准备阶段"));
        sender.sendMessage(miniMessage.deserialize("<yellow>/" + label + " end <gray>- 强制结束当前对局并清理场地"));
        sender.sendMessage(miniMessage.deserialize("<yellow>/" + label + " reload <gray>- 重载配置文件并重扫光源区"));
        sender.sendMessage(miniMessage.deserialize("<yellow>/" + label + " config [main|locations] <gray>- 打开游戏内可视化配置菜单"));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String @NotNull [] args) {
        if (!sender.isOp() && !sender.hasPermission("mlcgames.bankgame.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return filterPrefix(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("prepare")) {
                return filterPrefix(MODES, args[1]);
            }
            if (sub.equals("config")) {
                return filterPrefix(CONFIG_PAGES, args[1]);
            }
        }
        return List.of();
    }

    private List<String> filterPrefix(List<String> candidates, String input) {
        String lower = input.toLowerCase(Locale.ROOT);
        return candidates.stream()
                .filter(s -> s.startsWith(lower))
                .toList();
    }
}
