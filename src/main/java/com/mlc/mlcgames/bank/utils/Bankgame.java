package com.mlc.mlcgames.bank.utils;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.bank.utils.end.Endgame;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.TitlePart;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Team;

import java.util.*;

import static com.mlc.mlcgames.Mlcgames.*;
import static com.mlc.mlcgames.bank.Bankgamesidebar.updatesidebar;
import static com.mlc.mlcgames.bank.items.Bankgameitemmanager.golditem;

public class Bankgame {
    public static final String ENTITY_TAG = "mlc_bankgame_entity";

    public Shulker pow1locentity;
    public Shulker pow2locentity;
    public Shulker outlocentity1;
    public Shulker outlocentity2;
    public Shulker goldlocentity;

    public int remainTime;
    public Gamemode gamemode = Gamemode.thiefvsthief;
    public List<Player> players = new ArrayList<>();
    public boolean isStart;
    public boolean gameprepared;
    public int policescore;
    public int thiefscore;
    public String winnerteam = "";

    // 等待或者中场大厅
    public Location bankgameLocation;
    public Location policeteamLocation;
    public Location thiefteamLocation;
    public Location spectatelocation;
    // 大厅
    public Location lobbyLocation;

    // 两个电站
    public Location powerLocation1;
    public Location powerLocation2;

    // 游戏内实际逃离点
    public Location leaveLocation;

    // 两个配置逃离点
    public Location leaveLocation1;
    public Location leaveLocation2;
    // 用于填充替换光源
    public Location cornerLocation1;
    public Location cornerLocation2;

    // tvt模式下队伍出生点
    public Location thiefteamLocation1;
    public Location thiefteamLocation2;

    public Map<Player, Jobs> playerJobs = new HashMap<>();
    public final Set<UUID> downedPlayers = new HashSet<>();
    public final Map<UUID, Setplayerlaydown> laydownSessions = new HashMap<>();
    // 举起倒地玩家（警察/小偷均可搬运队友或敌方）：carrierUuid -> carriedDownedUuid
    public final Map<UUID, UUID> carryingPlayers = new HashMap<>();
    public final Map<UUID, Long> carryStartTimeMs = new HashMap<>();
    public final Set<String> lootedBarrels = new HashSet<>();
    public final Set<Location> openedBarrelLocations = new HashSet<>();

    public static BukkitTask gameendcountdown;
    public BukkitTask breaklockevent;
    public BukkitTask lightbreakevent;
    public BukkitTask lightfixevent;
    public BukkitTask effectgiveevent;
    public BukkitTask bringgoldoutevent;
    public BukkitTask downedAggroClearEvent;

    // 可配置基础参数
    public int tvtgametimeConfig = 400;
    public int tvpgametimeConfig = 400;
    public int breaklocktimeConfig = 10;
    public int lightbreaktimeConfig = 10;
    public int lightfixtimeConfig = 20;
    public int savetimeConfig = 10;
    public int requirescore = 2000;
    public int diamondScore = 50;
    public int emeraldScore = 100;
    public int goldScore = 9000;
    public double interactRadius = 1.5;
    public double interactHeight = 1.5;
    public int keyGuaranteeBarrels = 10;
    public boolean broadcastEnemyJobs = false;

    // 局内动态倒计时
    public int breaklocktime = 10;
    public int lightbreaktime1 = 10;
    public int lightbreaktime2 = 10;
    public int lightfixtime1 = 20;
    public int lightfixtime2 = 20;

    public boolean islockbreak = false;
    public boolean islightbreak1 = false;
    public boolean islightbreak2 = false;
    public boolean ispowerbreak = false;

    public boolean isDowned(Player player) {
        if (player == null) {
            return false;
        }
        return downedPlayers.contains(player.getUniqueId()) || player.hasPotionEffect(PotionEffectType.LUCK);
    }

    public boolean isCarrying(Player player) {
        return player != null && carryingPlayers.containsKey(player.getUniqueId());
    }

    public boolean isBeingCarried(Player player) {
        if (player == null) {
            return false;
        }
        Setplayerlaydown session = laydownSessions.get(player.getUniqueId());
        return session != null && session.getCarrierUuid() != null;
    }

    public void resetRoundTimers() {
        this.breaklocktime = Math.max(1, this.breaklocktimeConfig);
        this.lightbreaktime1 = Math.max(1, this.lightbreaktimeConfig);
        this.lightbreaktime2 = Math.max(1, this.lightbreaktimeConfig);
        this.lightfixtime1 = Math.max(1, this.lightfixtimeConfig);
        this.lightfixtime2 = Math.max(1, this.lightfixtimeConfig);
    }

    public String getStageText() {
        if (gamemode == Gamemode.thiefvsthief) {
            return "阵营对抗";
        }
        if (islockbreak) {
            return "携金条撤离";
        }
        if (ispowerbreak) {
            return "破解金库";
        }
        int broken = (islightbreak1 ? 1 : 0) + (islightbreak2 ? 1 : 0);
        return "破坏电机 (" + broken + "/2)";
    }

    public void leavelocevent() {
        // 随机出口
        Random random = new Random();
        int locationindex = random.nextInt(2);
        if (locationindex == 1) {
            leaveLocation = leaveLocation2;
            if (outlocentity1 != null && outlocentity1.isValid()) {
                outlocentity1.removePotionEffect(PotionEffectType.GLOWING);
            }
            instance.getServer().broadcast(Component.text(">>> 小偷将从 <出口2> 撤离").color(TextColor.color(0xF4FF26)));
        } else {
            leaveLocation = leaveLocation1;
            if (outlocentity2 != null && outlocentity2.isValid()) {
                outlocentity2.removePotionEffect(PotionEffectType.GLOWING);
            }
            instance.getServer().broadcast(Component.text(">>> 小偷将从 <出口1> 撤离").color(TextColor.color(0xF4FF26)));
        }

        // 带金条离开事件
        bankgame.Bringgoldoutevent();
    }

    public void Openlocklistener() {
        if (breaklockevent != null && !breaklockevent.isCancelled()) {
            breaklockevent.cancel();
        }
        // 金库破坏事件
        breaklockevent = new BukkitRunnable() {
            @Override
            public void run() {
                if (!isStart) {
                    this.cancel();
                    return;
                }
                if (islockbreak || !ispowerbreak) {
                    return;
                }
                Location location = bankgame.spectatelocation;
                if (location == null || location.getWorld() == null) {
                    return;
                }
                boolean nearhavethief = false;
                Collection<Entity> entity = location.getNearbyEntities(interactRadius, interactHeight, interactRadius);
                for (Entity ent : entity) {
                    if (ent instanceof Player player) {
                        Team team = Teammanager.getPlayerTeam(player);
                        if (Teammanager.bankgame_thiefteam.equals(team) && !isDowned(player)) {
                            nearhavethief = true;
                            breaklocktime -= 1;
                            player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 2, 2);
                            player.sendActionBar(Component.text("破解金库剩余时间：" + Math.max(0, breaklocktime) + "s").color(TextColor.color(0xF4FF26)));
                            if (breaklocktime <= 0) {
                                Openlock(player);
                                islockbreak = true;
                                updatesidebar();
                                return;
                            }
                            break;
                        }
                    }
                }
                // 附近没贼，重置倒计时
                if (!nearhavethief) {
                    breaklocktime = Math.max(1, breaklocktimeConfig);
                }
            }
        }.runTaskTimer(instance, 0, 20);
    }

    private void Openlock(Player player) {
        // 金库打开
        instance.getServer().broadcast(Component.text(">>> 金库被 " + player.getName() + " 打开！小偷已获得金条！").color(TextColor.color(0xFF0816)));
        player.getInventory().addItem(golditem.clone());
        if (goldlocentity != null && goldlocentity.isValid()) {
            goldlocentity.removePotionEffect(PotionEffectType.GLOWING);
        }
        // 效果给予
        bankgame.PoliceEffectgive();
    }

    public void Lightningbreaklistener() {
        if (lightbreakevent != null && !lightbreakevent.isCancelled()) {
            lightbreakevent.cancel();
        }
        lightbreakevent = new BukkitRunnable() {
            @Override
            public void run() {
                if (!isStart) {
                    this.cancel();
                    return;
                }
                boolean nearhavethief1 = false;
                boolean nearhavethief2 = false;

                Location location1 = powerLocation1;
                Location location2 = powerLocation2;
                if (!islightbreak1 && location1 != null && location1.getWorld() != null) {
                    Collection<Entity> entity = location1.getNearbyEntities(interactRadius, interactHeight, interactRadius);
                    for (Entity ent : entity) {
                        if (ent instanceof Player player) {
                            Team team = Teammanager.getPlayerTeam(player);
                            if (Teammanager.bankgame_thiefteam.equals(team) && !isDowned(player)) {
                                nearhavethief1 = true;
                                lightbreaktime1 -= 1;
                                player.sendActionBar(Component.text("破坏电机1 剩余时间：" + Math.max(0, lightbreaktime1) + "s").color(TextColor.color(0xF4FF26)));
                                if (lightbreaktime1 <= 0) {
                                    islightbreak1 = true;
                                    breaklightevent();
                                    if (bankgame.pow1locentity != null && bankgame.pow1locentity.isValid()) {
                                        bankgame.pow1locentity.removePotionEffect(PotionEffectType.GLOWING);
                                    }
                                    player.sendMessage(Component.text("电机1破坏成功！").color(TextColor.color(0x00FF00)));
                                    player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1, 1);
                                    lightbreaktime1 = Math.max(1, lightbreaktimeConfig);
                                    updatesidebar();
                                    break;
                                }
                                player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 2, 2);
                                break;
                            }
                        }
                    }
                    if (!nearhavethief1) {
                        lightbreaktime1 = Math.max(1, lightbreaktimeConfig);
                    }
                }
                if (!islightbreak2 && location2 != null && location2.getWorld() != null) {
                    Collection<Entity> entity = location2.getNearbyEntities(interactRadius, interactHeight, interactRadius);
                    for (Entity ent : entity) {
                        if (ent instanceof Player player) {
                            Team team = Teammanager.getPlayerTeam(player);
                            if (Teammanager.bankgame_thiefteam.equals(team) && !isDowned(player)) {
                                nearhavethief2 = true;
                                lightbreaktime2 -= 1;
                                player.sendActionBar(Component.text("破坏电机2 剩余时间：" + Math.max(0, lightbreaktime2) + "s").color(TextColor.color(0xF4FF26)));
                                if (lightbreaktime2 <= 0) {
                                    islightbreak2 = true;
                                    breaklightevent();
                                    if (bankgame.pow2locentity != null && bankgame.pow2locentity.isValid()) {
                                        bankgame.pow2locentity.removePotionEffect(PotionEffectType.GLOWING);
                                    }
                                    player.sendMessage(Component.text("电机2破坏成功！").color(TextColor.color(0x00FF00)));
                                    player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1, 1);
                                    lightbreaktime2 = Math.max(1, lightbreaktimeConfig);
                                    updatesidebar();
                                    break;
                                }
                                player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 2, 2);
                                break;
                            }
                        }
                    }
                    if (!nearhavethief2) {
                        lightbreaktime2 = Math.max(1, lightbreaktimeConfig);
                    }
                }
            }
        }.runTaskTimer(instance, 0, 20);
    }

    private void breaklightevent() {
        // 两个都破坏成功
        if (islightbreak1 && islightbreak2) {
            ispowerbreak = true;
            Fillutils.replaceblock(Material.CAVE_AIR);
            if (goldlocentity != null && goldlocentity.isValid()) {
                goldlocentity.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 99999 * 20, 1, true));
            }
            instance.getServer().broadcast(miniMessage.deserialize("<bold><red>>>> 所有电机已被破坏！银行电力瘫痪，金库现已可被破解！"));
            for (Player p : players) {
                if (p != null && p.isOnline()) {
                    p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.8f, 1.2f);
                }
            }
        } else if (islightbreak1 || islightbreak2) {
            // 有一个破坏成功：只替换一次光源方块（修复原来在警察循环内重复全图替换的问题）
            Fillutils.replaceblock(Material.CAVE_AIR);
            Teammanager.bankgame_policeteam.getEntries().forEach(name -> {
                Player police = Bukkit.getPlayer(name);
                if (police != null) {
                    police.sendTitlePart(TitlePart.TITLE, miniMessage.deserialize("<b><red><!>"));
                    police.sendMessage(miniMessage.deserialize("<bold><red>>>> 某个电机被破坏了，银行陷入黑暗！"));
                    police.playSound(police.getLocation(), Sound.ENTITY_GOAT_SCREAMING_PREPARE_RAM, 1, 1);
                    police.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 999999, 1));
                }
            });
        }
    }

    public void Lightningfixlistener() {
        if (lightfixevent != null && !lightfixevent.isCancelled()) {
            lightfixevent.cancel();
        }
        lightfixevent = new BukkitRunnable() {
            @Override
            public void run() {
                if (!isStart) {
                    this.cancel();
                    return;
                }
                boolean nearhavepolice1 = false;
                boolean nearhavepolice2 = false;

                Location location1 = powerLocation1;
                Location location2 = powerLocation2;
                if (islightbreak1 && location1 != null && location1.getWorld() != null) {
                    Collection<Entity> entity = location1.getNearbyEntities(interactRadius, interactHeight, interactRadius);
                    for (Entity ent : entity) {
                        if (ent instanceof Player player) {
                            Team team = Teammanager.getPlayerTeam(player);
                            if (Teammanager.bankgame_policeteam.equals(team) && !isDowned(player)) {
                                nearhavepolice1 = true;
                                lightfixtime1 -= 1;
                                player.sendActionBar(Component.text("修复电机1 剩余时间：" + Math.max(0, lightfixtime1) + "s").color(TextColor.color(0xF4FF26)));
                                if (lightfixtime1 <= 0) {
                                    islightbreak1 = false;
                                    fixlightevent();
                                    if (bankgame.pow1locentity != null && bankgame.pow1locentity.isValid()) {
                                        bankgame.pow1locentity.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 99999 * 20, 1, true));
                                    }
                                    player.sendMessage(Component.text("电机1修复成功！").color(TextColor.color(0x00FF00)));
                                    player.playSound(player, Sound.ENTITY_ALLAY_AMBIENT_WITH_ITEM, 2, 1);
                                    lightfixtime1 = Math.max(1, lightfixtimeConfig);
                                    updatesidebar();
                                    break;
                                }
                                player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 2, 2);
                                break;
                            }
                        }
                    }
                    if (!nearhavepolice1) {
                        lightfixtime1 = Math.max(1, lightfixtimeConfig);
                    }
                }
                if (islightbreak2 && location2 != null && location2.getWorld() != null) {
                    Collection<Entity> entity = location2.getNearbyEntities(interactRadius, interactHeight, interactRadius);
                    for (Entity ent : entity) {
                        if (ent instanceof Player player) {
                            Team team = Teammanager.getPlayerTeam(player);
                            if (Teammanager.bankgame_policeteam.equals(team) && !isDowned(player)) {
                                nearhavepolice2 = true;
                                lightfixtime2 -= 1;
                                player.sendActionBar(Component.text("修复电机2 剩余时间：" + Math.max(0, lightfixtime2) + "s").color(TextColor.color(0xF4FF26)));
                                if (lightfixtime2 <= 0) {
                                    islightbreak2 = false;
                                    fixlightevent();
                                    if (bankgame.pow2locentity != null && bankgame.pow2locentity.isValid()) {
                                        bankgame.pow2locentity.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 99999 * 20, 1, true));
                                    }
                                    player.sendMessage(Component.text("电机2修复成功！").color(TextColor.color(0x00FF00)));
                                    player.playSound(player, Sound.ENTITY_ALLAY_AMBIENT_WITH_ITEM, 2, 1);
                                    lightfixtime2 = Math.max(1, lightfixtimeConfig);
                                    updatesidebar();
                                    break;
                                }
                                player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 2, 2);
                                break;
                            }
                        }
                    }
                    if (!nearhavepolice2) {
                        lightfixtime2 = Math.max(1, lightfixtimeConfig);
                    }
                }
            }
        }.runTaskTimer(instance, 0, 20);
    }

    private void fixlightevent() {
        ispowerbreak = false;
        // 两个都修复了
        if (!islightbreak1 && !islightbreak2) {
            // 只替换一次光源方块
            Fillutils.replaceblock(Material.LIGHT);
            Teammanager.bankgame_policeteam.getEntries().forEach(name -> {
                Player police = Bukkit.getPlayer(name);
                if (police != null) {
                    police.sendMessage(miniMessage.deserialize("<bold><green>>>> 两个电机都已修复，照明恢复！"));
                    police.removePotionEffect(PotionEffectType.DARKNESS);
                }
            });
        } else {
            bankgame.players.forEach(player -> {
                if (player != null && player.isOnline()) {
                    player.sendMessage(miniMessage.deserialize("<bold><green>>>> 某个电机已被警察修复"));
                }
            });
        }
    }

    public void PoliceEffectgive() {
        for (Player player : Teammanager.getteamplayer(Teammanager.bankgame_policeteam)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 999 * 20, 1, true, true));
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 999 * 20, 1, true, true));
            player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 999 * 20, 0, true, true));
            player.sendTitlePart(TitlePart.TITLE, miniMessage.deserialize("<b><red>💲!!!"));
        }
    }

    public void ThiefEffectgive() {
        if (effectgiveevent != null && !effectgiveevent.isCancelled()) {
            effectgiveevent.cancel();
        }
        effectgiveevent = new BukkitRunnable() {
            @Override
            public void run() {
                if (!isStart) {
                    this.cancel();
                    return;
                }
                for (String name : Teammanager.bankgame_thiefteam.getEntries()) {
                    Player thief = Bukkit.getPlayer(name);
                    if (thief == null || !thief.isOnline()) {
                        continue;
                    }
                    thief.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 999 * 20, 1, true, true));
                    if (thief.getInventory().contains(Material.EMERALD)
                            || thief.getInventory().getItemInOffHand().getType() == Material.EMERALD) {
                        thief.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 25, 0, true, false));
                    }
                }
            }
        }.runTaskTimer(instance, 0, 10);
    }

    public void Bringgoldoutevent() {
        if (bringgoldoutevent != null && !bringgoldoutevent.isCancelled()) {
            bringgoldoutevent.cancel();
        }
        bringgoldoutevent = new BukkitRunnable() {
            @Override
            public void run() {
                if (!isStart) {
                    this.cancel();
                    return;
                }
                Location location = leaveLocation;
                if (location == null || location.getWorld() == null) {
                    return;
                }

                Collection<Entity> entity = location.getNearbyEntities(interactRadius, interactHeight, interactRadius);
                for (Entity ent : entity) {
                    if (!(ent instanceof Player player)) {
                        continue;
                    }
                    Team team = Teammanager.getPlayerTeam(player);
                    if (!Teammanager.bankgame_thiefteam.equals(team) || isDowned(player)) {
                        continue;
                    }

                    // 检查是否携带有金条（主背包或副手）
                    boolean hasGold = player.getInventory().getItemInOffHand().isSimilar(golditem);
                    if (!hasGold) {
                        for (ItemStack item : player.getInventory().getContents()) {
                            if (item != null && item.isSimilar(golditem)) {
                                hasGold = true;
                                break;
                            }
                        }
                    }
                    if (hasGold) {
                        bankgame.thiefscore += goldScore;
                        instance.getServer().broadcast(miniMessage.deserialize("<bold><gold>>>> <reset><head:" + player.getName() + "><gold><bold>成功携带金条撤离！"));
                        Endgame.endgame();
                        this.cancel();
                        return;
                    }

                    int diamonds = 0;
                    int emeralds = 0;
                    // 副手检测
                    ItemStack offhand = player.getInventory().getItemInOffHand();
                    if (offhand.getType() == Material.DIAMOND) {
                        diamonds += offhand.getAmount();
                        player.getInventory().setItemInOffHand(null);
                    } else if (offhand.getType() == Material.EMERALD) {
                        emeralds += offhand.getAmount();
                        player.getInventory().setItemInOffHand(null);
                    }
                    // 物品栏检测
                    ItemStack[] contents = player.getInventory().getContents();
                    for (int i = 0; i < contents.length; i++) {
                        ItemStack item = contents[i];
                        if (item == null) {
                            continue;
                        }
                        if (item.getType() == Material.DIAMOND) {
                            diamonds += item.getAmount();
                            player.getInventory().setItem(i, null);
                        } else if (item.getType() == Material.EMERALD) {
                            emeralds += item.getAmount();
                            player.getInventory().setItem(i, null);
                        }
                    }

                    if (diamonds > 0) {
                        int gained = diamonds * diamondScore;
                        bankgame.thiefscore += gained;
                        instance.getServer().broadcast(miniMessage.deserialize("<bold><gold>>>> <reset><head:" + player.getName() + "><gold><bold>带回了 " + diamonds + " 个钻石 (+" + gained + "分)"));
                    }
                    if (emeralds > 0) {
                        int gained = emeralds * emeraldScore;
                        bankgame.thiefscore += gained;
                        instance.getServer().broadcast(miniMessage.deserialize("<bold><gold>>>> <reset><head:" + player.getName() + "><gold><bold>带回了 " + emeralds + " 个绿宝石 (+" + gained + "分)"));
                    }
                    if (diamonds > 0 || emeralds > 0) {
                        player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
                        updatesidebar();
                    }

                    if (bankgame.thiefscore >= bankgame.requirescore) {
                        Endgame.endgame();
                        this.cancel();
                        return;
                    }
                }
            }
        }.runTaskTimer(instance, 0, 10);
    }

    /**
     * 定时兜底清除针对倒地玩家的残留仇恨（仅在游戏启动时注册，结束时取消）。
     */
    public void startDownedAggroClearTask() {
        if (downedAggroClearEvent != null && !downedAggroClearEvent.isCancelled()) {
            downedAggroClearEvent.cancel();
        }
        downedAggroClearEvent = new BukkitRunnable() {
            @Override
            public void run() {
                if (!isStart) {
                    this.cancel();
                    return;
                }
                if (downedPlayers.isEmpty()) {
                    return;
                }
                Set<World> worlds = new HashSet<>();
                for (UUID uuid : downedPlayers) {
                    Player p = Bukkit.getPlayer(uuid);
                    if (p != null && p.isOnline()) {
                        worlds.add(p.getWorld());
                    }
                }
                for (World world : worlds) {
                    for (Mob mob : world.getEntitiesByClass(Mob.class)) {
                        if (mob.getTarget() instanceof Player target && isDowned(target)) {
                            mob.setTarget(null);
                            if (mob instanceof Wolf wolf) {
                                wolf.setAngry(false);
                            }
                        }
                    }
                }
            }
        }.runTaskTimer(instance, 10, 10);
    }
}
