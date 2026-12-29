package com.mlc.mlcgames.clash.map;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 大厅地图投票菜单（展示最多 3 张按人数筛选的候选地图）。 */
public final class MapVoteGui {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final int[] SLOTS = {11, 13, 15};

    public record VoteHolder(List<String> mapIds) implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private MapVoteGui() {}

    public static void open(Player player, MapSelector selector) {
        List<MapTemplate> candidates = selector.candidates();
        if (candidates.isEmpty()) {
            player.sendMessage(MM.deserialize("<yellow>当前没有可供投票的启用地图。</yellow>"));
            return;
        }
        List<String> ids = candidates.stream().map(MapTemplate::id).toList();
        Inventory inv = Bukkit.createInventory(new VoteHolder(ids), 27, MM.deserialize("<gold><bold>选择对战地图</bold></gold>"));
        String myVote = selector.playerVote(player.getUniqueId());

        for (int i = 0; i < Math.min(candidates.size(), SLOTS.length); i++) {
            MapTemplate map = candidates.get(i);
            ItemStack item = new ItemStack(map.icon());
            boolean voted = myVote != null && myVote.equalsIgnoreCase(map.id());
            item.setData(DataComponentTypes.ITEM_NAME, MM.deserialize(map.displayName()));
            item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, voted);
            List<Component> lore = List.of(
                    MM.deserialize("<gray>适用人数: <white>" + map.matchmaking().minPlayers() + " ~ " + map.matchmaking().maxPlayers() + "</white></gray>"),
                    MM.deserialize("<gray>桥梁数量: <white>" + map.bridges().size() + "</white> | 塔数/队: <white>" + map.team(com.mlc.mlcgames.clash.state.TeamSide.RED).towers().size() + "</white></gray>"),
                    MM.deserialize("<gray>回费倍率: <aqua>" + map.modifiers().elixirMultiplier() + "x</aqua> | 跳河: " + (map.modifiers().allowRiverJump() ? "<green>允许</green>" : "<red>禁止</red>") + "</gray>"),
                    MM.deserialize("<yellow>当前票数: <white>" + selector.voteCount(map.id()) + "</white></yellow>"),
                    Component.empty(),
                    MM.deserialize(voted ? "<green>[✔ 你已投给该地图]</green>" : "<aqua>[点击投票]</aqua>")
            );
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
            inv.setItem(SLOTS[i], item);
        }
        player.openInventory(inv);
    }

    public static String mapIdAtSlot(VoteHolder holder, int slot) {
        for (int i = 0; i < SLOTS.length && i < holder.mapIds().size(); i++) {
            if (SLOTS[i] == slot) return holder.mapIds().get(i);
        }
        return null;
    }
}
