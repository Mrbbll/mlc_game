package com.mlc.mlcgames.sandgame.commands;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import com.mlc.mlcgames.sandgame.gamephase.end;
import com.mlc.mlcgames.sandgame.gamephase.sandgameinit;
import com.mlc.mlcgames.sandgame.gamephase.start;
import com.mlc.mlcgames.sandgame.items.itemmanager;
import com.mlc.mlcgames.sandgame.listener.Sand_Game_Teamselect_Listener;
import com.mlc.mlcgames.sandgame.managers.Bossbarmanager;
import com.mlc.mlcgames.sandgame.managers.DeviceManager;
import com.mlc.mlcgames.sandgame.managers.Sidebarmanager;
import com.mlc.mlcgames.sandgame.menus.SandGameConfigGui;
import com.mlc.mlcgames.sandgame.menus.SandGameMenu;
import com.mlc.mlcgames.sandgame.menus.ShopMenu;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class SandGame implements TabExecutor {

    private static final String ADMIN_PERM = "mlcgames.sandgame.admin";

    private static final List<String> LOCATION_KEYS = List.of(
            "ready_loc",
            "team_1_loc",
            "team_2_loc",
            "team_1_sand_loc",
            "team_2_sand_loc",
            "spawn_loc",
            "item_spawn_loc_1",
            "item_spawn_loc_2",
            "money_spawn_loc_1",
            "money_spawn_loc_2",
            "money_spawn_loc_3",
            "money_spawn_loc_4"
    );

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "join" -> handleJoin(sender);
            case "leave" -> handleLeave(sender);
            case "team", "menu" -> handleTeamMenu(sender);
            case "shop" -> handleShop(sender);
            case "stats" -> handleStats(sender);
            case "status" -> {
                if (!requireAdmin(sender)) return true;
                sendStatus(sender);
            }
            case "start" -> {
                if (!requireAdmin(sender)) return true;
                boolean force = args.length >= 2 && args[1].equalsIgnoreCase("force");
                start.StartResult result = start.startgame(force);
                switch (result) {
                    case ALREADY_RUNNING -> sender.sendMessage(miniMessage.deserialize("<yellow>沙子游戏已在运行或倒计时中。"));
                    case NOT_ENOUGH_PLAYERS -> sender.sendMessage(miniMessage.deserialize("<red>人数不足，无法开局！（每队至少需要 " + Sandgame.config.minPlayersPerTeam + " 人，或使用 <yellow>/sandgame start force<red>）"));
                    case COUNTDOWN_STARTED -> sender.sendMessage(miniMessage.deserialize("<green>已启动开局倒计时（" + Sandgame.config.startCountdownSeconds + " 秒）。"));
                    case STARTED -> sender.sendMessage(miniMessage.deserialize("<green>沙子游戏已开始！"));
                }
            }
            case "end", "stop" -> {
                if (!requireAdmin(sender)) return true;
                if (!Sandgame.isstart && Sandgame.phase != Sandgame.Phase.STARTING) {
                    sender.sendMessage(miniMessage.deserialize("<yellow>当前没有进行中的沙子游戏。"));
                    return true;
                }
                end.endgame();
                sender.sendMessage(miniMessage.deserialize("<green>已强制结束沙子游戏并清理场地。"));
            }
            case "reload" -> {
                if (!requireAdmin(sender)) return true;
                try {
                    int merged = sandgameinit.initWithReport();
                    if (merged > 0) {
                        sender.sendMessage(miniMessage.deserialize("<green>沙子游戏配置已重载，并自动补充了 <yellow>" + merged + " <green>个新配置项！"));
                    } else {
                        sender.sendMessage(miniMessage.deserialize("<green>沙子游戏配置、消息、价格与菜单已重载！"));
                    }
                } catch (IOException e) {
                    sender.sendMessage(miniMessage.deserialize("<red>重载失败：" + e.getMessage()));
                }
            }
            case "setloc" -> {
                if (!requireAdmin(sender)) return true;
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(miniMessage.deserialize("<red>只有玩家可执行此命令。"));
                    return true;
                }
                if (args.length < 2 || !LOCATION_KEYS.contains(args[1])) {
                    sender.sendMessage(miniMessage.deserialize("<red>用法：/sandgame setloc <" + String.join("|", LOCATION_KEYS) + ">"));
                    return true;
                }
                setLocation(player, args[1]);
            }
            case "tpto" -> {
                if (!requireAdmin(sender)) return true;
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(miniMessage.deserialize("<red>只有玩家可执行此命令。"));
                    return true;
                }
                if (args.length < 2 || !LOCATION_KEYS.contains(args[1])) {
                    sender.sendMessage(miniMessage.deserialize("<red>用法：/sandgame tpto <" + String.join("|", LOCATION_KEYS) + ">"));
                    return true;
                }
                Location loc = getLocationByKey(args[1]);
                if (loc == null || loc.getWorld() == null) {
                    sender.sendMessage(miniMessage.deserialize("<red>该点位尚未有效配置。"));
                    return true;
                }
                player.teleport(loc);
                sender.sendMessage(miniMessage.deserialize("<green>已传送至点位 <yellow>" + args[1]));
            }
            case "give" -> {
                if (!requireAdmin(sender)) return true;
                handleGive(sender, args);
            }
            case "clearold" -> {
                if (!requireAdmin(sender)) return true;
                handleClearOld(sender, args);
            }
            case "config", "editor" -> {
                if (!requireAdmin(sender)) return true;
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(miniMessage.deserialize("<red>只有玩家可打开配置菜单。"));
                    return true;
                }
                SandGameConfigGui.open(player);
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void handleJoin(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(miniMessage.deserialize("<red>只有玩家可加入游戏。"));
            return;
        }
        if (Sandgame.isstart) {
            player.sendMessage(miniMessage.deserialize("<red>当前对局正在进行中，请等待本局结束后加入。"));
            return;
        }
        if (!Sandgame.isSandgamePlayer(player)) {
            Teammanager.addPlayerToTeam(Teammanager.sandgame_prepareteam, player);
        }
        if (Sandgame.phase == Sandgame.Phase.IDLE) {
            Sandgame.phase = Sandgame.Phase.PREPARING;
        }
        if (Sandgame.ready_loc != null && Sandgame.ready_loc.getWorld() != null) {
            player.teleport(Sandgame.ready_loc);
        }
        itemmanager.giveTeamSelector(player);
        player.sendMessage(Sandgame.config.prefixed("team_join_prepare"));
        Bossbarmanager.updateBossBar();
        Sidebarmanager.updatesidebar();
        SandGameMenu.open(player);
    }

    private void handleLeave(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(miniMessage.deserialize("<red>只有玩家可执行此命令。"));
            return;
        }
        if (!Sandgame.isSandgamePlayer(player)) {
            player.sendMessage(miniMessage.deserialize("<yellow>你当前不在沙子游戏中。"));
            return;
        }
        if (Sandgame.isstart) {
            player.sendMessage(miniMessage.deserialize("<red>对局进行中无法直接退队，请联系管理员结束或等待结算。"));
            return;
        }
        Sand_Game_Teamselect_Listener.leaveGame(player);
    }

    private void handleTeamMenu(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(miniMessage.deserialize("<red>只有玩家可打开选队菜单。"));
            return;
        }
        if (Sandgame.isstart) {
            player.sendMessage(miniMessage.deserialize("<red>对局已开始，无法更换队伍。"));
            return;
        }
        if (!Sandgame.isSandgamePlayer(player)) {
            Teammanager.addPlayerToTeam(Teammanager.sandgame_prepareteam, player);
        }
        SandGameMenu.open(player);
    }

    private void handleShop(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(miniMessage.deserialize("<red>只有玩家可打开商店。"));
            return;
        }
        if (!Sandgame.isstart) {
            player.sendMessage(miniMessage.deserialize("<yellow>对局尚未开始，无法打开商店。"));
            return;
        }
        if (!Sandgame.config.allowShopCommandInGame && !player.hasPermission(ADMIN_PERM)) {
            player.sendMessage(miniMessage.deserialize("<yellow>请前往场内<white>木桶<yellow>处右键打开商店！"));
            return;
        }
        ShopMenu.open(player);
    }

    private void handleStats(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(miniMessage.deserialize("<red>只有玩家可查看个人战绩。"));
            return;
        }
        var uuid = player.getUniqueId();
        player.sendMessage(miniMessage.deserialize("<gold><b>=== 沙子游戏本场数据 ==="));
        player.sendMessage(miniMessage.deserialize("<gray>金币：<yellow>" + Sandgame.stats.getMoney(uuid)
                + " <dark_gray>| <gray>击杀：<white>" + Sandgame.stats.getKills(uuid)
                + " <dark_gray>| <gray>死亡：<white>" + Sandgame.stats.getDeaths(uuid)));
        player.sendMessage(miniMessage.deserialize("<gray>交沙：<yellow>" + Sandgame.stats.getSandDelivered(uuid)
                + " <dark_gray>| <gray>偷沙：<gold>" + Sandgame.stats.getSandStolen(uuid)));
    }

    private void handleClearOld(CommandSender sender, String[] args) {
        boolean includeCubes = args.length >= 2 && args[1].equalsIgnoreCase("all");
        double radius = 120.0;
        int radiusIdx = includeCubes ? 2 : 1;
        if (args.length > radiusIdx) {
            try {
                radius = Math.max(5.0, Double.parseDouble(args[radiusIdx]));
            } catch (NumberFormatException e) {
                sender.sendMessage(miniMessage.deserialize("<red>半径必须是数字。用法：/sandgame clearold [all] [半径]"));
                return;
            }
        }
        Location center = (sender instanceof Player p) ? p.getLocation() : Sandgame.sand_spawn_loc;
        int tagged = DeviceManager.removeTaggedDeviceEntities();
        Sandgame.clearArenaHolograms();
        int legacy = DeviceManager.purgeLegacyDevicesAndHolograms(center, radius, includeCubes);
        sender.sendMessage(miniMessage.deserialize("<green>清理完成！已移除带标签设备 <yellow>" + tagged
                + " <green>个，旧版残留机器/全息 <yellow>" + legacy + " <green>个（半径 " + (int) radius + " 格）。"));
        if (!includeCubes) {
            sender.sendMessage(miniMessage.deserialize("<dark_gray>若仍有失去文字标签的悬浮旧机器方块，可执行 <yellow>/sandgame clearold all " + (int) radius));
        }
    }

    private void handleGive(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage(miniMessage.deserialize("<red>用法：/sandgame give <money|sand> <玩家> <数量>"));
            return;
        }
        Player target = Bukkit.getPlayer(args[2]);
        if (target == null) {
            sender.sendMessage(miniMessage.deserialize("<red>未找到在线玩家：" + args[2]));
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(args[3]);
        } catch (NumberFormatException e) {
            sender.sendMessage(miniMessage.deserialize("<red>数量必须是整数。"));
            return;
        }
        if (amount <= 0) {
            sender.sendMessage(miniMessage.deserialize("<red>数量必须大于 0。"));
            return;
        }
        if (args[1].equalsIgnoreCase("money")) {
            int next = Sandgame.stats.addMoney(target.getUniqueId(), amount);
            sender.sendMessage(miniMessage.deserialize("<green>已给予 " + target.getName() + " <yellow>" + amount + " <green>金币（当前 " + next + "）。"));
        } else if (args[1].equalsIgnoreCase("sand")) {
            target.getInventory().addItem(itemmanager.createSand(amount));
            sender.sendMessage(miniMessage.deserialize("<green>已给予 " + target.getName() + " <yellow>" + amount + " <green>份金沙。"));
        } else {
            sender.sendMessage(miniMessage.deserialize("<red>未知类型：" + args[1] + "（仅支持 money / sand）"));
        }
    }

    private void setLocation(Player player, String key) {
        Location loc = player.getLocation().clone();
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
        try {
            sandgameinit.saveLocation(key, loc);
            player.sendMessage(miniMessage.deserialize("<green>已设置点位 <yellow>" + key
                    + " <gray>(" + loc.getWorld().getName() + " " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")"));
        } catch (IOException e) {
            player.sendMessage(miniMessage.deserialize("<red>保存点位失败：" + e.getMessage()));
        }
    }

    private Location getLocationByKey(String key) {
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

    private void sendStatus(CommandSender sender) {
        sender.sendMessage(miniMessage.deserialize("<gold><b>=== 沙子游戏状态 ==="));
        sender.sendMessage(miniMessage.deserialize("<gray>阶段：<white>" + Sandgame.phase
                + " <dark_gray>| <gray>时长：<white>" + SandgameRules.formatDuration(Sandgame.elapsedSeconds())
                + " <dark_gray>| <gray>倒计时：<yellow>" + Sandgame.countdown + "s"));
        sender.sendMessage(miniMessage.deserialize("<red>红队：<white>" + Teammanager.getteamplayer(Teammanager.sandgame_team_1).size()
                + " 人 / 沙 " + Sandgame.team_1_sand_count + " / 设备 " + DeviceManager.countDevicesForTeam(1)));
        sender.sendMessage(miniMessage.deserialize("<blue>蓝队：<white>" + Teammanager.getteamplayer(Teammanager.sandgame_team_2).size()
                + " 人 / 沙 " + Sandgame.team_2_sand_count + " / 设备 " + DeviceManager.countDevicesForTeam(2)));
        sender.sendMessage(miniMessage.deserialize("<yellow>准备区：<white>" + Teammanager.getteamplayer(Teammanager.sandgame_prepareteam).size() + " 人"
                + " <dark_gray>| <gray>追踪实体：<white>" + Sandgame.trackedEntities.size()));
        if (sameBlock(Sandgame.team_1_sand_loc, Sandgame.team_2_sand_loc)) {
            sender.sendMessage(miniMessage.deserialize("<red>⚠ 警告：红/蓝队沙库点位重合，请使用 <yellow>/sandgame setloc team_1_sand_loc<red> 与 <yellow>team_2_sand_loc<red> 设置！"));
        }
        if (sameBlock(Sandgame.team_1_loc, Sandgame.team_2_loc)) {
            sender.sendMessage(miniMessage.deserialize("<red>⚠ 警告：红/蓝队出生点重合，请使用 <yellow>/sandgame setloc team_1_loc<red> 与 <yellow>team_2_loc<red> 设置！"));
        }
        if (sameBlock(Sandgame.item_spawn_loc_1, Sandgame.item_spawn_loc_2)) {
            sender.sendMessage(miniMessage.deserialize("<red>⚠ 警告：两个道具生成点重合，会导致看起来只刷一边！请用 <yellow>/sandgame setloc item_spawn_loc_1<red> 与 <yellow>item_spawn_loc_2<red> 分别设置。"));
        }
        sender.sendMessage(miniMessage.deserialize("<gray>道具点1：<white>" + formatLoc(Sandgame.item_spawn_loc_1)
                + (Sandgame.itemSpawn1Waiting ? " <gold>(待拾取)" : "")));
        sender.sendMessage(miniMessage.deserialize("<gray>道具点2：<white>" + formatLoc(Sandgame.item_spawn_loc_2)
                + (Sandgame.itemSpawn2Waiting ? " <gold>(待拾取)" : "")));
    }

    private String formatLoc(Location loc) {
        if (loc == null || loc.getWorld() == null) return "<red>未设置";
        boolean loaded = loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
        return loc.getWorld().getName() + " " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ()
                + (loaded ? " <green>[已加载]" : " <yellow>[未加载]");
    }

    private boolean sameBlock(Location a, Location b) {
        if (a == null || b == null || a.getWorld() == null || b.getWorld() == null) return false;
        return a.getWorld().equals(b.getWorld())
                && a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ();
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(miniMessage.deserialize("<gold><b>=== 沙子游戏指令 ==="));
        sender.sendMessage(miniMessage.deserialize("<yellow>/sandgame join <gray>- 进入准备区并选队"));
        sender.sendMessage(miniMessage.deserialize("<yellow>/sandgame team <gray>- 打开队伍选择菜单"));
        sender.sendMessage(miniMessage.deserialize("<yellow>/sandgame leave <gray>- 离开准备区"));
        sender.sendMessage(miniMessage.deserialize("<yellow>/sandgame stats <gray>- 查看本场个人战绩"));
        if (sender.hasPermission(ADMIN_PERM)) {
            sender.sendMessage(miniMessage.deserialize("<red>/sandgame start [force] <gray>- 开始对局"));
            sender.sendMessage(miniMessage.deserialize("<red>/sandgame end <gray>- 强制结束并清理"));
            sender.sendMessage(miniMessage.deserialize("<red>/sandgame reload <gray>- 重载配置文件"));
            sender.sendMessage(miniMessage.deserialize("<red>/sandgame status <gray>- 查看对局与实体状态"));
            sender.sendMessage(miniMessage.deserialize("<red>/sandgame setloc <点位> <gray>- 设置脚下为指定点位"));
            sender.sendMessage(miniMessage.deserialize("<red>/sandgame tpto <点位> <gray>- 传送至指定点位"));
            sender.sendMessage(miniMessage.deserialize("<red>/sandgame give <money|sand> <玩家> <数量>"));
            sender.sendMessage(miniMessage.deserialize("<red>/sandgame clearold [all] [半径] <gray>- 清理旧地图残留机器与全息"));
            sender.sendMessage(miniMessage.deserialize("<red>/sandgame config <gray>- 打开可视化配置菜单（点位/数值/价格）"));
        }
    }

    private boolean requireAdmin(CommandSender sender) {
        if (sender.hasPermission(ADMIN_PERM)) return true;
        sender.sendMessage(miniMessage.deserialize("<red>你没有权限执行此管理命令。"));
        return false;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String @NotNull [] args) {
        if (args.length == 1) {
            List<String> list = new ArrayList<>(List.of("join", "leave", "team", "stats", "shop", "help"));
            if (sender.hasPermission(ADMIN_PERM)) {
                list.addAll(List.of("start", "end", "reload", "status", "setloc", "tpto", "give", "clearold", "config"));
            }
            return filterPrefix(list, args[0]);
        }
        if (args.length == 2 && sender.hasPermission(ADMIN_PERM)) {
            return switch (args[0].toLowerCase(Locale.ROOT)) {
                case "start" -> filterPrefix(List.of("force"), args[1]);
                case "setloc", "tpto" -> filterPrefix(LOCATION_KEYS, args[1]);
                case "give" -> filterPrefix(List.of("money", "sand"), args[1]);
                case "clearold" -> filterPrefix(List.of("all"), args[1]);
                default -> List.of();
            };
        }
        if (args.length == 3 && sender.hasPermission(ADMIN_PERM) && args[0].equalsIgnoreCase("give")) {
            return null; // 默认在线玩家补全
        }
        return List.of();
    }

    private List<String> filterPrefix(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String opt : options) {
            if (opt.toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.add(opt);
            }
        }
        return out;
    }
}
