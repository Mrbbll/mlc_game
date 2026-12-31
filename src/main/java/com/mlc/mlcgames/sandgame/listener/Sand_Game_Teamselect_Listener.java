package com.mlc.mlcgames.sandgame.listener;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.managers.Bossbarmanager;
import com.mlc.mlcgames.sandgame.managers.DeviceManager;
import com.mlc.mlcgames.sandgame.managers.Sidebarmanager;
import com.mlc.mlcgames.sandgame.menus.SandGameMenu;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;

public class Sand_Game_Teamselect_Listener implements Listener {

    @EventHandler
    public void onPlayerClickInventory(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof SandGameMenu.TeamSelectHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }

        if (Sandgame.isstart) {
            player.closeInventory();
            return;
        }

        int slot = event.getRawSlot();
        if (slot == SandGameMenu.SLOT_RED) {
            joinTeam(player, 1);
            SandGameMenu.refresh(event.getView().getTopInventory(), player);
        } else if (slot == SandGameMenu.SLOT_BLUE) {
            joinTeam(player, 2);
            SandGameMenu.refresh(event.getView().getTopInventory(), player);
        } else if (slot == SandGameMenu.SLOT_AUTO) {
            int r = Teammanager.getteamplayer(Teammanager.sandgame_team_1).size();
            int b = Teammanager.getteamplayer(Teammanager.sandgame_team_2).size();
            joinTeam(player, r <= b ? 1 : 2);
            SandGameMenu.refresh(event.getView().getTopInventory(), player);
        } else if (slot == SandGameMenu.SLOT_LEAVE) {
            leaveGame(player);
            player.closeInventory();
        }
    }

    @EventHandler
    public void onTeamMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof SandGameMenu.TeamSelectHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerClickDropper(InventoryOpenEvent event) {
        if (Sandgame.isstart || !Sandgame.config.dropperOpensTeamMenu) {
            return;
        }
        if (!(event.getPlayer() instanceof Player player)) return;
        if (Sandgame.isSandgamePlayer(player) && event.getInventory().getType() == InventoryType.DROPPER) {
            event.setCancelled(true);
            player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.8f, 1.2f);
            SandGameMenu.open(player);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (Sandgame.isstart || Sandgame.phase == Sandgame.Phase.STARTING) {
            return;
        }
        DeviceManager.removeTaggedEntitiesInChunk(event.getChunk());
    }

    @EventHandler
    public void onPreparePlayerQuit(PlayerQuitEvent event) {
        if (Sandgame.isstart) return;
        Player player = event.getPlayer();
        if (!Sandgame.isSandgamePlayer(player)) return;
        Bossbarmanager.hideFor(player);
        Teammanager.removePlayerFromTeam(player);
        if (!Sandgame.hasParticipants() && Sandgame.phase == Sandgame.Phase.PREPARING) {
            Sandgame.phase = Sandgame.Phase.IDLE;
            Sidebarmanager.restoreLobbySidebar();
        } else {
            Sidebarmanager.updatesidebar();
            Bossbarmanager.updateBossBar();
        }
    }

    public static void joinTeam(Player player, int teamId) {
        if (teamId == 1) {
            Teammanager.addPlayerToTeam(Teammanager.sandgame_team_1, player);
            int count = Teammanager.getteamplayer(Teammanager.sandgame_team_1).size();
            player.sendMessage(Sandgame.config.prefixed("team_join_1", SandgameConfig.unparsed("count", count)));
        } else {
            Teammanager.addPlayerToTeam(Teammanager.sandgame_team_2, player);
            int count = Teammanager.getteamplayer(Teammanager.sandgame_team_2).size();
            player.sendMessage(Sandgame.config.prefixed("team_join_2", SandgameConfig.unparsed("count", count)));
        }
        if (Sandgame.phase == Sandgame.Phase.IDLE) {
            Sandgame.phase = Sandgame.Phase.PREPARING;
        }
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1.0f, 1.1f);
        Bossbarmanager.updateBossBar();
        Sidebarmanager.updatesidebar();
    }

    public static void leaveGame(Player player) {
        Bossbarmanager.hideFor(player);
        Teammanager.removePlayerFromTeam(player);
        player.sendMessage(Sandgame.config.prefixed("team_leave"));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.8f);
        if (!Sandgame.hasParticipants() && !Sandgame.isstart) {
            Sandgame.phase = Sandgame.Phase.IDLE;
            Sidebarmanager.restoreLobbySidebar();
        } else {
            Bossbarmanager.updateBossBar();
            Sidebarmanager.updatesidebar();
        }
    }
}
