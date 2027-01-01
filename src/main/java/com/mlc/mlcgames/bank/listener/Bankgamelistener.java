package com.mlc.mlcgames.bank.listener;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.bank.items.Bankgameitemmanager;
import com.mlc.mlcgames.bank.items.Bankgameloottable;
import com.mlc.mlcgames.bank.listener.clickprocess.Jobselect;
import com.mlc.mlcgames.bank.listener.clickprocess.Teamselect;
import com.mlc.mlcgames.bank.menus.BankConfigMenu;
import com.mlc.mlcgames.bank.menus.bankmenus;
import com.mlc.mlcgames.bank.utils.Bankgame;
import com.mlc.mlcgames.bank.utils.Setplayerlaydown;
import com.mlc.mlcgames.bank.utils.end.Endgame;
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scoreboard.Team;

import java.util.List;
import java.util.Objects;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;
import static com.mlc.mlcgames.Teammanager.bankgame_policeteam;
import static com.mlc.mlcgames.Teammanager.bankgame_thiefteam;
import static com.mlc.mlcgames.bank.listener.clickprocess.Openmenu.Openbankmenu;

public class Bankgamelistener implements Listener {
    private final List<Material> disallowblocks = List.of(
            Material.CHEST,
            Material.ENDER_CHEST,
            Material.RED_BED,
            Material.HOPPER,
            Material.CAKE,
            Material.SMOKER,
            Material.FLOWER_POT,
            Material.BLAST_FURNACE,
            Material.FURNACE,
            Material.CHISELED_BOOKSHELF,
            Material.PINK_BED,
            Material.LIGHT_BLUE_BED,
            Material.WHITE_BED,
            Material.BLACK_BED,
            Material.POTTED_MANGROVE_PROPAGULE,
            Material.POTTED_LILY_OF_THE_VALLEY,
            Material.POTTED_BAMBOO,
            Material.POTTED_TORCHFLOWER,
            Material.POTTED_CORNFLOWER,
            Material.POTTED_FERN,
            Material.POTTED_AZURE_BLUET,
            Material.POTTED_PINK_TULIP,
            Material.POTTED_RED_TULIP,
            Material.POTTED_ORANGE_TULIP,
            Material.POTTED_DANDELION,
            Material.POTTED_BLUE_ORCHID,
            Material.POTTED_OAK_SAPLING,
            Material.POTTED_CACTUS,
            Material.WAXED_COPPER_GOLEM_STATUE,
            Material.POTTED_OPEN_EYEBLOSSOM
    );

    @EventHandler
    public void onclick(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) {
            return;
        }
        if (!bankgame.players.contains(event.getPlayer())) {
            return;
        }
        ItemStack itemStack = event.getItem();
        if (itemStack == null) {
            return;
        }
        if (itemStack.getType() == Material.ECHO_SHARD
                && itemStack.hasItemMeta()
                && itemStack.getItemMeta().hasItemModel()
                && Objects.equals(itemStack.getItemMeta().getItemModel(), NamespacedKey.fromString("mlcgames:mlcmenu"))) {
            Openbankmenu(event.getPlayer(), bankgame.gamemode);
        }
    }

    // 倒下禁止交互
    @EventHandler
    public void onlaydowninteract(PlayerInteractEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (bankgame.isDowned(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    // 防止打开其他容器/方块
    @EventHandler
    public void onopenotherinv(PlayerInteractEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (event.getClickedBlock() != null && disallowblocks.contains(event.getClickedBlock().getType())) {
            event.setCancelled(true);
        }
    }

    // 防止破坏画
    @EventHandler
    public void ondamage(HangingBreakByEntityEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (event.getEntity() instanceof Painting) {
            event.setCancelled(true);
        }
    }

    // 防止使用物品展示框
    @EventHandler
    public void onuseitemframe(PlayerItemFrameChangeEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        event.setCancelled(true);
    }

    // 召唤狗事件（修复未取消原版刷怪蛋导致双倍刷狼的问题）
    @EventHandler
    public void onusespawnegg(PlayerInteractEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (!event.getAction().isRightClick() || event.getClickedBlock() == null || event.getItem() == null) {
            return;
        }
        if (bankgame.isDowned(event.getPlayer())) {
            return;
        }
        if (event.getItem().getType() == Bankgameitemmanager.wolfspawnegg.getType()) {
            event.setCancelled(true);
            Block block = event.getClickedBlock();
            Location location = block.getLocation().add(0.5, 1, 0.5);
            Entity entity = location.getWorld().spawnEntity(location, EntityType.WOLF);
            Wolf wolf = (Wolf) entity;
            wolf.addScoreboardTag(Bankgame.ENTITY_TAG);
            wolf.setTamed(true);
            wolf.setOwner(event.getPlayer());
            Team playerTeam = Teammanager.getPlayerTeam(event.getPlayer());
            if (playerTeam != null) {
                Teammanager.addentityToTeam(playerTeam, wolf);
            }
            wolf.setAdult();
            if (wolf.getEquipment() != null) {
                wolf.getEquipment().setChestplate(Bankgameitemmanager.wolf_armor.clone());
            }
            event.getItem().setAmount(event.getItem().getAmount() - 1);
        }
    }

    @EventHandler
    public void inventoryclick(InventoryClickEvent event) {
        // 先处理游戏内配置菜单（任何游戏阶段都可操作）
        if (event.getInventory().getHolder() instanceof BankConfigMenu.BankConfigHolder) {
            BankConfigMenu.handleClick(event);
            return;
        }

        if (bankgame.isStart) {
            return;
        }

        Inventory topInv = event.getView().getTopInventory();
        boolean isBankMenu = topInv.equals(bankmenus.bankmenu)
                || topInv.equals(bankmenus.policemenu)
                || topInv.equals(bankmenus.thiefmenu);
        if (!isBankMenu) {
            return;
        }

        // 防止玩家通过 shift-click 或拖拽拿走/塞入菜单物品
        event.setCancelled(true);

        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(topInv)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack itemStack = event.getCurrentItem();
        if (itemStack == null) {
            return;
        }

        if (topInv.equals(bankmenus.bankmenu)) {
            Teamselect.selectteam(itemStack, player);
        } else if (topInv.equals(bankmenus.policemenu)) {
            Jobselect.selectplicejob(itemStack, player);
        } else if (topInv.equals(bankmenus.thiefmenu)) {
            Jobselect.selectthiefjob(itemStack, player);
        }
    }

    @EventHandler
    public void onquit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        // 修复：先获取原队伍再移除，避免 team 为 null 触发 NPE
        Team previousTeam = Teammanager.getPlayerTeam(player);
        boolean wasParticipant = bankgame.players.contains(player);

        Setplayerlaydown laydown = bankgame.laydownSessions.remove(player.getUniqueId());
        if (laydown != null) {
            laydown.forceCancel(player);
        }
        bankgame.downedPlayers.remove(player.getUniqueId());
        bankgame.playerJobs.remove(player);
        bankgame.players.remove(player);
        Teammanager.removePlayerFromTeam(player);

        if (bankgame.isStart && wasParticipant) {
            // 保证离线玩家手中的金条掉落在原地
            dropSpecialItems(player);
            player.getInventory().clear();
            player.updateInventory();

            if (previousTeam != null && (previousTeam.equals(bankgame_policeteam) || previousTeam.equals(bankgame_thiefteam))) {
                boolean isTeamEmpty = true;
                for (String name : previousTeam.getEntries()) {
                    Player member = Bukkit.getPlayer(name);
                    if (member != null && member.isOnline() && member.getGameMode() != GameMode.SPECTATOR && !bankgame.isDowned(member)) {
                        isTeamEmpty = false;
                        break;
                    }
                }
                if (isTeamEmpty) {
                    if (previousTeam.equals(bankgame_policeteam)) {
                        bankgame.thiefscore += 1000;
                    } else if (previousTeam.equals(bankgame_thiefteam)) {
                        bankgame.policescore += 1000;
                    }
                    Endgame.endgame();
                }
            }
        }
    }

    @EventHandler
    public void onjoin(PlayerJoinEvent event) {
        if (bankgame.isStart) {
            Player player = event.getPlayer();
            if (bankgame.lobbyLocation != null && bankgame.lobbyLocation.getWorld() != null) {
                player.setRespawnLocation(bankgame.lobbyLocation, true);
            }
            player.setGameMode(GameMode.SPECTATOR);
            if (bankgame.spectatelocation != null && bankgame.spectatelocation.getWorld() != null) {
                player.teleport(bankgame.spectatelocation);
            }
        }
    }

    @EventHandler
    public void ondead(PlayerDeathEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        Player player = event.getPlayer();
        if (!bankgame.players.contains(player)) {
            return;
        }

        switch (bankgame.gamemode) {
            case thiefvspolice -> {
                event.setCancelled(true);
                if (event.getDamageSource().getCausingEntity() instanceof Player causer) {
                    instance.getServer().broadcast(miniMessage.deserialize("<head:" + causer.getName() + "> <b>KILL<red> ❌ -><reset> <head:" + player.getName() + ">"));
                } else {
                    instance.getServer().broadcast(miniMessage.deserialize("<b><red> ❌ <head:" + player.getName() + ">"));
                }

                if (!bankgame.isDowned(player)) {
                    new Setplayerlaydown(player);
                }

                dropSpecialItems(player);

                if (Teammanager.isPlayerInTeam(player, bankgame_thiefteam)) {
                    bankgame.policescore += 1;
                }

                Team team = Teammanager.getPlayerTeam(player);
                if (team != null && (team.equals(bankgame_policeteam) || team.equals(bankgame_thiefteam))) {
                    boolean isTeamEmpty = true;
                    for (String name : team.getEntries()) {
                        Player member = Bukkit.getPlayer(name);
                        if (member != null && member.isOnline() && !bankgame.isDowned(member)) {
                            isTeamEmpty = false;
                            break;
                        }
                    }
                    if (isTeamEmpty) {
                        if (team.equals(bankgame_policeteam)) {
                            bankgame.thiefscore += bankgame.requirescore;
                        } else if (team.equals(bankgame_thiefteam)) {
                            bankgame.policescore += bankgame.requirescore;
                        }
                        Endgame.endgame();
                        if (bankgame.bankgameLocation != null && bankgame.bankgameLocation.getWorld() != null) {
                            player.teleportAsync(bankgame.bankgameLocation);
                        }
                    }
                }
            }
            case thiefvsthief -> {
                if (event.getDamageSource().getCausingEntity() instanceof Player causer) {
                    event.deathMessage(miniMessage.deserialize("<head:" + causer.getName() + "> <b>KILL<red> ❌ -><reset> <head:" + player.getName() + ">"));
                }
                if (Teammanager.isPlayerInTeam(player, bankgame_policeteam)) {
                    bankgame.thiefscore += 10;
                } else if (Teammanager.isPlayerInTeam(player, bankgame_thiefteam)) {
                    bankgame.policescore += 10;
                }
            }
        }
    }

    private void dropSpecialItems(Player player) {
        // 副手检测（修复堆叠钻石 equals 失败导致不掉落的问题）
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (isDroppableSpecialItem(offhand)) {
            player.getInventory().setItemInOffHand(null);
            player.dropItem(offhand);
        }

        // 物品栏检测
        ItemStack[] items = player.getInventory().getContents();
        for (int i = 0; i < items.length; i++) {
            ItemStack itemStack = items[i];
            if (isDroppableSpecialItem(itemStack)) {
                player.getInventory().setItem(i, null);
                player.dropItem(itemStack);
            }
        }
    }

    private boolean isDroppableSpecialItem(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            return false;
        }
        return item.isSimilar(Bankgameitemmanager.golditem)
                || item.isSimilar(Bankgameloottable.key)
                || item.getType() == Material.EMERALD
                || item.getType() == Material.DIAMOND;
    }

    @EventHandler
    public void onplayeropenchest(PlayerInteractEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (!event.getAction().isRightClick()) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.BARREL) {
            return;
        }
        // 使用坐标集合记录本局已搜刮的木桶，不再生成隐身 ItemDisplay 实体
        Location loc = block.getLocation();
        String key = (loc.getWorld() != null ? loc.getWorld().getName() : "world")
                + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
        if (!bankgame.lootedBarrels.add(key)) {
            return;
        }
        bankgame.openedBarrelLocations.add(loc);
        Bankgameloottable.addrandomitem(block);
    }
}
