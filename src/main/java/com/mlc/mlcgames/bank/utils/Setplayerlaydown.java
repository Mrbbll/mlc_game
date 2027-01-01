package com.mlc.mlcgames.bank.utils;

import com.mlc.mlcgames.Teammanager;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Team;

import java.util.Collection;
import java.util.UUID;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class Setplayerlaydown {
    public Shulker shulker;
    public ItemDisplay itemDisplay;
    public BukkitTask tp;
    public BukkitTask savetask;
    public Location location;
    public boolean issaved;
    public int savetime;
    private final UUID playerUuid;

    public Setplayerlaydown(Player player) {
        this.playerUuid = player.getUniqueId();
        this.savetime = Math.max(1, bankgame.savetimeConfig);
        this.issaved = false;

        bankgame.downedPlayers.add(playerUuid);
        bankgame.laydownSessions.put(playerUuid, this);

        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 9999 * 20, 255, true, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 9999 * 20, 255, true, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 9999 * 20, 255, true, false));
        // 保留 LUCK 作为兼容标记，实际逻辑优先以 bankgame.isDowned(player) 为准
        player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 9999 * 20, 1, true, false));

        location = player.getLocation().add(0, 1, 0);
        if (location.getWorld() != null) {
            itemDisplay = (ItemDisplay) location.getWorld().spawnEntity(location, EntityType.ITEM_DISPLAY);
            itemDisplay.addScoreboardTag(Bankgame.ENTITY_TAG);
            shulker = (Shulker) location.getWorld().spawnEntity(location, EntityType.SHULKER);
            shulker.addScoreboardTag(Bankgame.ENTITY_TAG);
            shulker.setAI(false);
            shulker.setSilent(true);
            shulker.setInvisible(true);
            shulker.setInvulnerable(true);
            shulker.setGravity(false);
            shulker.setPeek(0);
            AttributeInstance attributeInstance = shulker.getAttribute(Attribute.SCALE);
            if (attributeInstance != null) {
                attributeInstance.setBaseValue(0.1);
            }
            itemDisplay.addPassenger(shulker);
        }

        tp = new BukkitRunnable() {
            private int ticks = 0;

            @Override
            public void run() {
                if (issaved || !bankgame.isStart || !player.isOnline()) {
                    cleanupEntities();
                    this.cancel();
                    return;
                }
                if (ticks % 10 == 0) {
                    player.sendActionBar(miniMessage.deserialize("<b><red>你已被击倒，等待队友救援"));
                }
                ticks++;
                if (itemDisplay != null && itemDisplay.isValid()) {
                    Location target = player.getLocation().add(0, 1, 0);
                    if (shulker != null && shulker.isValid() && itemDisplay.getPassengers().contains(shulker)) {
                        itemDisplay.removePassenger(shulker);
                        itemDisplay.teleport(target);
                        shulker.teleport(target);
                        itemDisplay.addPassenger(shulker);
                    } else {
                        itemDisplay.teleport(target);
                    }
                }
            }
        }.runTaskTimer(instance, 0, 2);

        savetask = new BukkitRunnable() {
            @Override
            public void run() {
                if (issaved || !bankgame.isStart || !player.isOnline()) {
                    cleanupEntities();
                    this.cancel();
                    return;
                }
                Team targetTeam = Teammanager.getPlayerTeam(player);
                if (targetTeam == null) {
                    cleanupEntities();
                    this.cancel();
                    return;
                }
                boolean hasfriend = false;
                location = player.getLocation();
                double r = Math.max(1.2, bankgame.interactRadius);
                double h = Math.max(1.2, bankgame.interactHeight);
                Collection<Entity> ent = location.getNearbyEntities(r, h, r);
                for (Entity entity : ent) {
                    if (entity instanceof Player rescuer) {
                        Team rescuerTeam = Teammanager.getPlayerTeam(rescuer);
                        if (!rescuer.equals(player)
                                && rescuerTeam != null
                                && rescuerTeam.equals(targetTeam)
                                && !bankgame.isDowned(rescuer)) {
                            hasfriend = true;
                            savetime -= 1;
                            rescuer.sendActionBar(miniMessage.deserialize("<#0dff0d><b>正在救援 " + player.getName() + " 剩余 " + Math.max(0, savetime) + "s"));
                            player.sendActionBar(miniMessage.deserialize("<#0dff0d><b>" + rescuer.getName() + " 正在救援你 (" + Math.max(0, savetime) + "s)"));
                            player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 2);
                            rescuer.playSound(rescuer, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 2);
                            if (savetime <= 0) {
                                instance.getServer().broadcast(miniMessage.deserialize("<head:" + rescuer.getName() + "> <b>SAVE<green> ✔ -> <reset><head:" + player.getName() + ">"));
                                saveplayer(player);
                                player.playSound(player, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1, 1);
                            }
                            break;
                        }
                    }
                }
                if (!hasfriend) {
                    savetime = Math.max(1, bankgame.savetimeConfig);
                }
            }
        }.runTaskTimer(instance, 0, 20);
    }

    private void saveplayer(Player player) {
        issaved = true;
        bankgame.downedPlayers.remove(playerUuid);
        bankgame.laydownSessions.remove(playerUuid);

        player.removePotionEffect(PotionEffectType.REGENERATION);
        player.removePotionEffect(PotionEffectType.WEAKNESS);
        player.removePotionEffect(PotionEffectType.SLOWNESS);
        player.removePotionEffect(PotionEffectType.LUCK);
        // 起身给 2 秒抗性提升防止瞬间被守尸秒杀
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 40, 2, true, false));
        cleanupEntities();
        cancelTasks();
    }

    public void forceCancel(Player player) {
        issaved = true;
        bankgame.downedPlayers.remove(playerUuid);
        bankgame.laydownSessions.remove(playerUuid);
        if (player != null && player.isOnline()) {
            player.removePotionEffect(PotionEffectType.REGENERATION);
            player.removePotionEffect(PotionEffectType.WEAKNESS);
            player.removePotionEffect(PotionEffectType.SLOWNESS);
            player.removePotionEffect(PotionEffectType.LUCK);
        }
        cleanupEntities();
        cancelTasks();
    }

    private void cleanupEntities() {
        if (shulker != null && shulker.isValid()) {
            shulker.remove();
        }
        if (itemDisplay != null && itemDisplay.isValid()) {
            itemDisplay.remove();
        }
    }

    private void cancelTasks() {
        if (tp != null && !tp.isCancelled()) {
            tp.cancel();
        }
        if (savetask != null && !savetask.isCancelled()) {
            savetask.cancel();
        }
    }
}
