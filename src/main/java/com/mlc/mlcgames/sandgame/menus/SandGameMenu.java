package com.mlc.mlcgames.sandgame.menus;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.mlc.mlcgames.Mlcgames.miniMessage;

/**
 * 选队界面：实时展示两队人数与成员名单，支持一键随机平衡分配与退出准备区。
 */
public class SandGameMenu {

    public static final int SLOT_RED = 11;
    public static final int SLOT_AUTO = 13;
    public static final int SLOT_BLUE = 15;
    public static final int SLOT_LEAVE = 22;

    // 保留旧字段兼容
    public static Inventory gamemenu;

    public static class TeamSelectHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }

    public static void init() {
        TeamSelectHolder holder = new TeamSelectHolder();
        gamemenu = Bukkit.createInventory(holder, 27, miniMessage.deserialize("<dark_gray><b>沙子游戏 · 选择队伍"));
        holder.setInventory(gamemenu);
        refresh(gamemenu, null);
    }

    public static void open(Player player) {
        TeamSelectHolder holder = new TeamSelectHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, miniMessage.deserialize("<dark_gray><b>沙子游戏 · 选择队伍"));
        holder.setInventory(inv);
        refresh(inv, player);
        player.openInventory(inv);
    }

    public static void refresh(Inventory inv, Player viewer) {
        ItemStack filler = pane(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, filler);
        }

        Set<Player> redPlayers = Teammanager.getteamplayer(Teammanager.sandgame_team_1);
        Set<Player> bluePlayers = Teammanager.getteamplayer(Teammanager.sandgame_team_2);
        int viewerTeam = viewer == null ? 0 : Sandgame.getTeamId(viewer);

        inv.setItem(SLOT_RED, buildTeamItem(
                Material.RED_WOOL,
                "<#ff5555><b>加入红队",
                redPlayers,
                viewerTeam == 1
        ));

        ItemStack auto = new ItemStack(Material.COMPASS);
        auto.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><gold>随机均衡分配"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>自动加入当前人数较少的一队"),
                    miniMessage.deserialize("<!i><dark_gray>红队：" + redPlayers.size() + " 人 | 蓝队：" + bluePlayers.size() + " 人"),
                    miniMessage.deserialize("<!i><green>▶ 点击自动分队")
            ));
        });
        inv.setItem(SLOT_AUTO, auto);

        inv.setItem(SLOT_BLUE, buildTeamItem(
                Material.BLUE_WOOL,
                "<#55aaff><b>加入蓝队",
                bluePlayers,
                viewerTeam == 2
        ));

        ItemStack leave = new ItemStack(Material.BARRIER);
        leave.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i><b><red>退出沙子游戏"));
            meta.lore(List.of(
                    miniMessage.deserialize("<!i><gray>离开准备区并移除当前队伍"),
                    miniMessage.deserialize("<!i><red>▶ 点击退出")
            ));
        });
        inv.setItem(SLOT_LEAVE, leave);
    }

    private static ItemStack buildTeamItem(Material mat, String title, Set<Player> members, boolean isCurrent) {
        ItemStack item = new ItemStack(mat);
        item.editMeta(meta -> {
            meta.displayName(miniMessage.deserialize("<!i>" + title + (isCurrent ? " <green>(当前)" : "")));
            List<Component> lore = new ArrayList<>();
            lore.add(miniMessage.deserialize("<!i><gray>当前人数：<white><b>" + members.size()));
            if (!members.isEmpty()) {
                lore.add(miniMessage.deserialize("<!i><gray>队伍成员："));
                int shown = 0;
                for (Player p : members) {
                    if (shown >= 5) {
                        lore.add(miniMessage.deserialize("<!i><dark_gray>  … 以及另外 " + (members.size() - shown) + " 人"));
                        break;
                    }
                    lore.add(miniMessage.deserialize("<!i><white>  • " + p.getName()));
                    shown++;
                }
            } else {
                lore.add(miniMessage.deserialize("<!i><dark_gray>  暂无成员"));
            }
            lore.add(Component.empty());
            lore.add(miniMessage.deserialize(isCurrent ? "<!i><yellow>你已在当前队伍" : "<!i><green>▶ 点击加入"));
            meta.lore(lore);
        });
        return item;
    }

    private static ItemStack pane(Material mat, String name) {
        ItemStack item = new ItemStack(mat);
        item.editMeta(meta -> meta.displayName(miniMessage.deserialize("<!i>" + name)));
        return item;
    }
}
