package com.mlc.mlcgames.party.combat.jobpvp;

import com.mlc.mlcgames.party.combat.common.NativeEquipment;
import com.mlc.mlcgames.party.core.PartyConfig;
import com.mlc.mlcgames.party.core.PartyGame;
import com.mlc.mlcgames.party.core.PartySession;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static com.mlc.mlcgames.party.PartyMenuStyle.*;

/** Source-backed job_pvp kits and passives; active skill functions have no source dispatcher. */
public final class JobPvpGame implements PartyGame {
    private static final int INFINITE_EFFECT_TICKS = Integer.MAX_VALUE;
    private JobSelection selection;

    @Override public void validate(PartyConfig config, PartyConfig.Arena arena) {
        var section = config.rules.getConfigurationSection("kits");
        if (section == null || section.getKeys(false).isEmpty()) throw new IllegalArgumentException("kits 至少需要配置一个职业");
        List<String> jobs = List.copyOf(section.getKeys(false));
        for (String job : jobs) {
            if (config.rules.getMapList("kits." + job).isEmpty()) throw new IllegalArgumentException("kits." + job + " 不能为空");
        }
        int seconds = config.rules.contains("selection-seconds") ? config.integer("selection-seconds", 5, 120) : 30;
        selection = new JobSelection(jobs, seconds);
    }

    @Override public boolean hasReadyPhase() { return true; }

    @Override public void setupReady(PartySession session) {
        for (Player player : session.survivors()) {
            player.getInventory().setHeldItemSlot(0);
            player.getInventory().setItem(0, item(Material.COMPASS, "选择职业", MINT,
                    List.of(text("右键打开职业菜单", BODY))));
            open(session, player, 0);
        }
    }

    private void open(PartySession session, Player player, int page) {
        if (session.state() != PartySession.State.READY || selection.locked(player.getUniqueId())) return;
        player.openInventory(new JobMenu(player, session.config, selection, page).getInventory());
    }

    @Override public boolean ready(PartySession session) {
        List<Player> players = session.survivors();
        int before = selection.secondsLeft();
        if (selection.advance(players.stream().map(Player::getUniqueId).toList())) {
            for (Player player : players) {
                player.closeInventory();
                player.getInventory().clear();
                player.sendActionBar(text("本局职业 · " + JobMenu.name(selection.choice(player.getUniqueId())), GOLD));
            }
            return true;
        }
        if (selection.secondsLeft() != before) {
            for (Player player : players) {
                if (player.getOpenInventory().getTopInventory().getHolder() instanceof JobMenu menu
                        && menu.belongsTo(player, selection)) menu.updateClock();
                boolean confirmed = selection.locked(player.getUniqueId());
                String hint = confirmed ? "已确认，等待其他玩家" : "右键指南针选择职业";
                player.sendActionBar(text(hint + " · " + selection.secondsLeft() + " 秒", confirmed ? MINT : GOLD));
            }
        }
        return false;
    }

    @Override public void start(PartySession session) {
        for (Player player : session.survivors()) {
            String job = selection.choice(player.getUniqueId());
            player.setGameMode(GameMode.SURVIVAL);
            player.getInventory().setHeldItemSlot(0);
            player.setLevel(0);
            player.setExp(0);
            player.setTotalExperience(0);
            NativeEquipment.give(session, player, "kits." + job);
            applyPassive(player, job);
            nightVision(player);
            player.sendMessage(session.config.message("job-selected", "job", JobMenu.name(job)));
        }
    }

    @Override public void tick(PartySession session, int elapsed) {
        if (elapsed % 20 != 0) return;
        for (Player player : session.survivors()) {
            nightVision(player);
            if (player.getLevel() > 0) player.setLevel(player.getLevel() - 1);
        }
    }

    @Override public void hit(PartySession session, Player attacker, Player victim, EntityDamageByEntityEvent event) {
        if (session.state() == PartySession.State.RUNNING) event.setCancelled(false);
    }

    @Override public void interact(PartySession session, PlayerInteractEvent event) {
        if (session.state() != PartySession.State.READY || event.getHand() != EquipmentSlot.HAND) return;
        event.setCancelled(true);
        if (event.getAction().isRightClick() && event.getItem() != null && event.getItem().getType() == Material.COMPASS) {
            open(session, event.getPlayer(), 0);
        }
    }

    @Override public boolean allowInventory(PartySession session, Player player) {
        return session.state() == PartySession.State.RUNNING
                && !(player.getOpenInventory().getTopInventory().getHolder() instanceof JobMenu);
    }

    @Override public boolean allowInventory(PartySession session, InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return false;
        if (!(event.getView().getTopInventory().getHolder() instanceof JobMenu menu)) return allowInventory(session, player);
        if (session.state() != PartySession.State.READY || !menu.belongsTo(player, selection)
                || event.getClick() != ClickType.LEFT || selection.locked(player.getUniqueId())) return false;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= menu.getInventory().getSize()) return false;
        String job = menu.jobAt(slot);
        int page = menu.targetPage(slot);
        if (job != null) {
            session.deferMenu(player, menu, () -> menu.preview(session.config, job));
        } else if (slot == 49 && selection.choice(player.getUniqueId()) != null) {
            session.deferMenu(player, menu, () -> confirm(player));
        } else if (page != menu.page()) {
            session.deferMenu(player, menu, () -> open(session, player, page));
        }
        return false;
    }

    private void confirm(Player player) {
        UUID id = player.getUniqueId();
        if (!selection.confirm(id)) return;
        player.closeInventory();
        player.getInventory().clear();
        player.sendMessage(text("已锁定 · " + JobMenu.name(selection.choice(id)), GOLD));
    }

    @Override public boolean allowDrop(PartySession session, Player player, ItemStack item) {
        // The source tick retains only job_pvp:1 drops and removes job_pvp:2 drops.
        return session.state() == PartySession.State.RUNNING && NativeEquipment.flag(item, "job_pvp").equals("1");
    }

    @Override public boolean allowPickup(PartySession session, Player player, org.bukkit.entity.Item item) {
        return session.state() == PartySession.State.RUNNING && NativeEquipment.flag(item.getItemStack(), "job_pvp").equals("1");
    }

    @Override public boolean action(PartySession session, Player player, String[] args) {
        if (args.length < 1 || args.length > 2 || !args[0].equalsIgnoreCase("job")) return false;
        UUID id = player.getUniqueId();
        if (session.state() != PartySession.State.READY || selection.locked(id)) {
            player.sendMessage(text("本局职业已锁定，下局可重新选择。", ERROR));
        } else if (args.length == 1) {
            open(session, player, 0);
        } else if (selection.preview(id, args[1].toLowerCase(Locale.ROOT))) {
            confirm(player);
        } else {
            player.sendMessage(session.config.message("unknown-job", "job", args[1]));
        }
        return true;
    }

    private static void nightVision(Player player) {
        player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 400, 25, true, false));
    }

    private static void applyPassive(Player player, String job) {
        switch (job) {
            case "fire" -> effect(player, PotionEffectType.FIRE_RESISTANCE, 25);
            case "old" -> effect(player, PotionEffectType.SLOWNESS, 0);
            case "uma" -> {
                effect(player, PotionEffectType.SLOW_FALLING, 0);
                effect(player, PotionEffectType.JUMP_BOOST, 1);
            }
        }
    }

    private static void effect(Player player, PotionEffectType type, int amplifier) {
        player.addPotionEffect(new PotionEffect(type, INFINITE_EFFECT_TICKS, amplifier, true, false));
    }
}
