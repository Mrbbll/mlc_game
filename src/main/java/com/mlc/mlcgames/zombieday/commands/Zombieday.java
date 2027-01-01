package com.mlc.mlcgames.zombieday.commands;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Difficulty;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.editor.ZombiedayEditorGui;
import com.mlc.mlcgames.zombieday.editor.ZombiedayEditorWand;
import com.mlc.mlcgames.zombieday.editor.ZombiedayEditorWand.PointTarget;
import com.mlc.mlcgames.zombieday.gamephase.End;
import com.mlc.mlcgames.zombieday.gamephase.Init;
import com.mlc.mlcgames.zombieday.gamephase.Start;
import com.mlc.mlcgames.zombieday.inv.PotionInv;
import com.mlc.mlcgames.zombieday.inv.TacticalInv;
import com.mlc.mlcgames.zombieday.zombie.Spawner;
import com.mlc.mlcgames.zombieday.zombie.Zombietype;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.List;

import static com.mlc.mlcgames.Mlcgames.miniMessage;
import static com.mlc.mlcgames.Mlcgames.server;
import static com.mlc.mlcgames.zombieday.Item.itemlist;

public class Zombieday implements TabExecutor {
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        if(args.length == 0){
            sender.sendMessage("请输入命令参数");
            return false;
        }
        switch (args[0]){
            case "end":
                End.end();
                sender.sendMessage("结束游戏");
                break;
            case "reload":
                try {
                    Init.init();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                sender.sendMessage("重新加载配置");
                break;
            case "difficulty":
                sender.sendMessage("设置难度等级");
                if(args.length < 2){
                    sender.sendMessage("请输入难度等级");
                    return false;
                }
                int diffIdx = parseNonNegativeInt(args[1]);
                if(diffIdx < 0 || Difficulty.values().length <= diffIdx){
                    sender.sendMessage("请输入正确的难度等级");
                    return false;
                }
                Zombiedaygame.difficulty = Difficulty.values()[diffIdx];
                server.broadcast(miniMessage.deserialize("难度等级已设置为<b> " + Zombiedaygame.difficulty.withcolor()));
                break;
            case "spawn":
                if(!(sender instanceof Player player)){
                    sender.sendMessage("只有玩家可以使用该命令");
                    return false;
                }
                sender.sendMessage("生成测试僵尸");
                if(args.length < 2){
                    sender.sendMessage("请输入僵尸类型");
                    return false;
                }
                int typeIdx = parseNonNegativeInt(args[1]);
                if(typeIdx < 0 || Zombietype.values().length <= typeIdx){
                    sender.sendMessage("请输入正确的僵尸类型");
                    return false;
                }
                Zombietype type = Zombietype.values()[typeIdx];
                Spawner.spawnzombie(player.getLocation(),1,5,20,1, type);
                break;
            case "start":
                if (sender instanceof Player starter && Teammanager.getteamplayer(Teammanager.zombieday_team).isEmpty()) {
                    Teammanager.addPlayerToTeam(Teammanager.zombieday_team, starter);
                    starter.sendMessage("队伍为空，已自动将你加入 zombieday_team");
                }
                Start.start();
                if (Zombiedaygame.isstart) {
                    sender.sendMessage("开始游戏");
                } else {
                    sender.sendMessage("开始失败：zombieday_team 中没有在线玩家，或出生点配置无效");
                }
                break;
            case "join":
                if(!(sender instanceof Player joinPlayer)){
                    sender.sendMessage("只有玩家可以使用该命令");
                    return false;
                }
                Teammanager.addPlayerToTeam(Teammanager.zombieday_team, joinPlayer);
                joinPlayer.sendMessage("已加入僵尸末日队伍");
                break;
            case "leave":
                if(!(sender instanceof Player leavePlayer)){
                    sender.sendMessage("只有玩家可以使用该命令");
                    return false;
                }
                Teammanager.removePlayerFromTeam(leavePlayer);
                leavePlayer.sendMessage("已退出僵尸末日队伍");
                break;
            case "give":
                if(!(sender instanceof Player player1)){
                    sender.sendMessage("只有玩家可以使用该命令");
                    return false;
                }
                sender.sendMessage("调试");
                if(args.length < 2){
                    sender.sendMessage("请输入序号");
                    return false;
                }
                int itemIdx = parseNonNegativeInt(args[1]);
                if(itemIdx < 0 || itemlist.size() <= itemIdx){
                    sender.sendMessage("序号超出范围");
                    return false;
                }
                ItemStack item = itemlist.get(itemIdx);
                player1.getInventory().addItem(item);
                break;
            case "menu":
                if(!(sender instanceof Player menuPlayer)){
                    sender.sendMessage("只有玩家可以使用该命令");
                    return false;
                }
                PotionInv.open(menuPlayer);
                break;
            case "tactical":
                if(!(sender instanceof Player tacticalPlayer)){
                    sender.sendMessage("只有玩家可以使用该命令");
                    return false;
                }
                TacticalInv.open(tacticalPlayer);
                break;
            case "config":
            case "editor":
                if(!(sender instanceof Player editorPlayer)){
                    sender.sendMessage("只有玩家可以使用该命令");
                    return false;
                }
                ZombiedayEditorGui.open(editorPlayer);
                break;
            case "wand":
                if(!(sender instanceof Player wandPlayer)){
                    sender.sendMessage("只有玩家可以使用该命令");
                    return false;
                }
                wandPlayer.getInventory().addItem(ZombiedayEditorWand.createWand());
                wandPlayer.sendMessage("已发放僵尸末日选点魔杖（Shift+左键可直接写入当前绑定目标）");
                break;
            case "set":
                if(!(sender instanceof Player setPlayer)){
                    sender.sendMessage("只有玩家可以使用该命令");
                    return false;
                }
                if(args.length < 2){
                    setPlayer.sendMessage("用法: /zombieday set <lobby|prepare|respawn|zombie1|zombie2|area1|area2|area3|area4|addsky>");
                    return false;
                }
                PointTarget target = PointTarget.fromKey(args[1]);
                if(target == null){
                    setPlayer.sendMessage("未知点位: " + args[1]);
                    return false;
                }
                Location pos1 = ZombiedayEditorWand.getPos1(setPlayer);
                Location useLoc = (args.length >= 3 && "wand".equalsIgnoreCase(args[2]) && pos1 != null)
                        ? pos1.clone().add(0, 1, 0)
                        : setPlayer.getLocation();
                ZombiedayEditorGui.applyPoint(setPlayer, target, useLoc);
                break;
            default:
                sender.sendMessage("请输入正确的命令参数");
                break;
        }

        return false;
    }

    private static int parseNonNegativeInt(String raw) {
        try {
            int value = Integer.parseInt(raw);
            return value >= 0 ? value : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        if (args.length == 1) {
            return List.of("config","editor","wand","set","join","leave","end","reload","start","give","difficulty","spawn","menu","tactical");
        }
        if (args.length == 2 && "set".equalsIgnoreCase(args[0])) {
            return List.of("lobby","prepare","respawn","zombie1","zombie2","area1","area2","area3","area4","addsky");
        }
        if (args.length == 3 && "set".equalsIgnoreCase(args[0])) {
            return List.of("wand");
        }
        return List.of();
    }
}
