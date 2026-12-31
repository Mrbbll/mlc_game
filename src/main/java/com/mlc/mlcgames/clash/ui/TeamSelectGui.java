package com.mlc.mlcgames.clash.ui;

import com.mlc.mlcgames.clash.arena.ClashArena;
import com.mlc.mlcgames.clash.state.TeamSide;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 准备阶段队伍选择菜单：红队 / 随机分队 / 蓝队 / 旁观模式。
 * 任一玩家切换队伍或进退准备状态时，实时刷新所有打开该界面的玩家视图。
 */
public final class TeamSelectGui {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    public static final int SLOT_RED = 10;
    public static final int SLOT_RANDOM = 12;
    public static final int SLOT_BLUE = 14;
    public static final int SLOT_SPECTATOR = 16;

    public static final class TeamSelectHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private TeamSelectGui() {}

    public static void open(Player player, ClashArena arena) {
        Inventory inv = Bukkit.createInventory(new TeamSelectHolder(), 27,
                MM.deserialize("<gold><bold>选择对战队伍</bold></gold>"));
        renderInto(inv, player, arena);
        player.openInventory(inv);
    }

    public static void renderInto(Inventory inv, Player player, ClashArena arena) {
        inv.clear();
        ItemStack bg = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        bg.setData(DataComponentTypes.ITEM_NAME, noItalic("<dark_gray> </dark_gray>"));
        for (int s = 0; s < inv.getSize(); s++) inv.setItem(s, bg);

        boolean isSpec = arena.isLobbySpectator(player);
        TeamSide current = isSpec ? null : arena.lobbyTeamPreference(player);
        List<String> redNames = arena.lobbyTeamNames(TeamSide.RED);
        List<String> randomNames = arena.lobbyTeamNames(null);
        List<String> blueNames = arena.lobbyTeamNames(TeamSide.BLUE);
        List<String> specNames = arena.lobbySpectatorNames();

        inv.setItem(SLOT_RED, buildTeamItem(
                Material.RED_WOOL,
                "<red><bold>加入红队</bold></red>",
                "clash_red",
                redNames,
                !isSpec && current == TeamSide.RED,
                List.of("<gray>与红队并肩作战</gray>")
        ));
        inv.setItem(SLOT_RANDOM, buildTeamItem(
                Material.WHITE_WOOL,
                "<yellow><bold>随机分队</bold></yellow>",
                "clash_prepareteam",
                randomNames,
                !isSpec && current == null,
                List.of("<gray>开战时自动均衡补位到人数较少的队伍</gray>")
        ));
        inv.setItem(SLOT_BLUE, buildTeamItem(
                Material.BLUE_WOOL,
                "<blue><bold>加入蓝队</bold></blue>",
                "clash_blue",
                blueNames,
                !isSpec && current == TeamSide.BLUE,
                List.of("<gray>与蓝队并肩作战</gray>")
        ));
        inv.setItem(SLOT_SPECTATOR, buildTeamItem(
                Material.ENDER_EYE,
                "<light_purple><bold>旁观模式</bold></light_purple>",
                "clash_spectator",
                specNames,
                isSpec,
                List.of(
                        "<gray>可看到红蓝双方所有人与全部预览框</gray>",
                        "<gray>双方玩家也能看到你，实时同步对局进度</gray>"
                )
        ));
    }

    public static void refreshAllOpen(ClashArena arena) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Inventory top = p.getOpenInventory().getTopInventory();
            if (top.getHolder() instanceof TeamSelectHolder) {
                renderInto(top, p, arena);
            }
        }
    }

    private static ItemStack buildTeamItem(Material mat, String title, String sbTeam,
                                           List<String> members, boolean selected, List<String> descs) {
        ItemStack item = new ItemStack(mat);
        item.setData(DataComponentTypes.ITEM_NAME, noItalic(title));
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, selected);
        item.setData(DataComponentTypes.MAX_STACK_SIZE, Math.max(1, Math.min(99, Math.max(1, members.size()))));
        item.setAmount(Math.max(1, Math.min(99, members.size())));

        List<Component> lore = new ArrayList<>();
        for (String d : descs) lore.add(noItalic(d));
        lore.add(noItalic("<gray>对应队伍: <white>" + sbTeam + "</white></gray>"));
        lore.add(noItalic("<yellow>当前人数: <white>" + members.size() + "</white></yellow>"));
        if (!members.isEmpty()) {
            int show = Math.min(members.size(), 10);
            for (int i = 0; i < show; i++) {
                lore.add(noItalic("<dark_gray> - </dark_gray><white>" + members.get(i) + "</white>"));
            }
            if (members.size() > show) {
                lore.add(noItalic("<gray> ...等共 " + members.size() + " 人</gray>"));
            }
        } else {
            lore.add(noItalic("<dark_gray> (暂无玩家)</dark_gray>"));
        }
        lore.add(Component.empty());
        lore.add(noItalic(selected ? "<green>[✔ 你当前在该队伍]</green>" : "<aqua>[点击切换]</aqua>"));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        return item;
    }

    private static Component noItalic(String mini) {
        return MM.deserialize(mini).decoration(TextDecoration.ITALIC, false);
    }
}
