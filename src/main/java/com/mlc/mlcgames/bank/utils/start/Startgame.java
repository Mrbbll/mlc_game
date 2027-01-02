package com.mlc.mlcgames.bank.utils.start;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.bank.items.Bankgameitemmanager;
import com.mlc.mlcgames.bank.items.Bankgameloottable;
import com.mlc.mlcgames.bank.utils.BankMimicManager;
import com.mlc.mlcgames.bank.utils.Bankgame;
import com.mlc.mlcgames.bank.utils.Bankgamebossbar;
import com.mlc.mlcgames.bank.utils.Fillutils;
import com.mlc.mlcgames.bank.utils.Gamemode;
import com.mlc.mlcgames.bank.utils.Jobs;
import com.mlc.mlcgames.bank.utils.end.Endgame;
import net.kyori.adventure.title.TitlePart;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.BoundingBox;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;
import static com.mlc.mlcgames.bank.Bankgamesidebar.updatesidebar;
import static com.mlc.mlcgames.bank.utils.Bankgame.gameendcountdown;
import static com.mlc.mlcgames.bank.utils.Bankgamebossbar.bankgamebossbar;

public class Startgame {

    public static void startgame() {
        if (bankgame.isStart) {
            return;
        }
        Bankgameloottable.keycount = Math.max(1, bankgame.keyGuaranteeBarrels);
        bankgame.isStart = true;
        bankgame.islockbreak = false;
        bankgame.islightbreak1 = false;
        bankgame.islightbreak2 = false;
        bankgame.ispowerbreak = false;
        bankgame.downedPlayers.clear();
        bankgame.laydownSessions.clear();
        bankgame.carryingPlayers.clear();
        bankgame.carryStartTimeMs.clear();
        BankMimicManager.getInstance().resetAll();
        bankgame.resetRoundTimers();
        clearTrackedBarrels();

        switch (bankgame.gamemode) {
            case thiefvsthief -> bankgame.remainTime = bankgame.tvtgametimeConfig;
            case thiefvspolice -> bankgame.remainTime = bankgame.tvpgametimeConfig;
            default -> bankgame.remainTime = 60;
        }
        if (bankgame.remainTime <= 0) {
            bankgame.remainTime = 60;
        }
        Bankgamebossbar.bossbarfulltime = bankgame.remainTime;

        // 清理残留的游戏实体（仅清理带标签的本局实体及地图范围内的掉落物/箭矢）
        cleanupArenaEntities();

        // 分别传送并添加 BossBar（修复 TVT 分支 continue 跳过 BossBar 的问题）
        for (Player player : bankgame.players) {
            if (player == null || !player.isOnline()) {
                continue;
            }
            player.setFoodLevel(20);
            player.setHealth(20);
            player.clearActivePotionEffects();
            player.getInventory().clear();
            player.updateInventory();

            Team team = Teammanager.getPlayerTeam(player);
            if (Teammanager.bankgame_thiefteam.equals(team)) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 999999, 1, true, false));
                Location spawn = bankgame.gamemode == Gamemode.thiefvsthief
                        ? bankgame.thiefteamLocation1
                        : bankgame.thiefteamLocation;
                if (spawn != null && spawn.getWorld() != null) {
                    player.setRespawnLocation(spawn, true);
                    player.teleport(spawn);
                }
                bankgame.playerJobs.putIfAbsent(player, Jobs.sword);
            } else if (Teammanager.bankgame_policeteam.equals(team)) {
                if (bankgame.gamemode == Gamemode.thiefvsthief) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 999999, 1, true, false));
                    if (bankgame.thiefteamLocation2 != null && bankgame.thiefteamLocation2.getWorld() != null) {
                        player.setRespawnLocation(bankgame.thiefteamLocation2, true);
                        player.teleport(bankgame.thiefteamLocation2);
                    }
                } else {
                    if (bankgame.policeteamLocation != null && bankgame.policeteamLocation.getWorld() != null) {
                        player.setRespawnLocation(bankgame.policeteamLocation, true);
                        player.teleport(bankgame.policeteamLocation);
                    }
                }
                bankgame.playerJobs.putIfAbsent(player, Jobs.sword);
            } else if (Teammanager.bankgame_spectateteam.equals(team)) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 999999, 1, true, false));
                if (bankgame.spectatelocation != null && bankgame.spectatelocation.getWorld() != null) {
                    player.setRespawnLocation(bankgame.spectatelocation, true);
                    player.teleport(bankgame.spectatelocation);
                }
                player.setGameMode(GameMode.SPECTATOR);
            }

            // 显示 bossbar
            bankgamebossbar.addViewer(player);
        }

        // 给游戏物品，分游戏模式
        for (Player player : bankgame.players) {
            if (player == null || !player.isOnline()) {
                continue;
            }
            Team team = Teammanager.getPlayerTeam(player);
            if (team == null) {
                continue;
            }
            switch (bankgame.gamemode) {
                case thiefvsthief -> {
                    if (Teammanager.bankgame_thiefteam.equals(team) || Teammanager.bankgame_policeteam.equals(team)) {
                        Bankgameitemmanager.givethiefitem(player);
                    }
                }
                case thiefvspolice -> {
                    if (Teammanager.bankgame_thiefteam.equals(team)) {
                        Bankgameitemmanager.givethiefitem(player);
                    } else if (Teammanager.bankgame_policeteam.equals(team)) {
                        Bankgameitemmanager.givepoliceitem(player);
                    }
                }
            }
        }

        // 如果是 tvp，生成标点潜影贝、启动监听事件
        if (bankgame.gamemode == Gamemode.thiefvspolice) {
            bankgame.Openlocklistener();
            bankgame.Lightningbreaklistener();
            bankgame.Lightningfixlistener();

            bankgame.pow1locentity = spawnMarkerShulker(bankgame.powerLocation1, Teammanager.bankgame_powerlocteam, true);
            bankgame.pow2locentity = spawnMarkerShulker(bankgame.powerLocation2, Teammanager.bankgame_powerlocteam, true);
            bankgame.outlocentity1 = spawnMarkerShulker(bankgame.leaveLocation1, Teammanager.bankgame_outlocteam, true);
            bankgame.outlocentity2 = spawnMarkerShulker(bankgame.leaveLocation2, Teammanager.bankgame_outlocteam, true);
            // 金库潜影贝在两个电机都被破坏后才发光提示
            bankgame.goldlocentity = spawnMarkerShulker(bankgame.spectatelocation, Teammanager.bankgame_goldlocteam, false);

            // 出口事件
            bankgame.leavelocevent();
            // 贼效果
            bankgame.ThiefEffectgive();
            // 倒地玩家残留仇恨定时兜底清理（仅在开局注册）
            bankgame.startDownedAggroClearTask();
        }

        // 恢复照明
        Fillutils.replaceblock(Material.LIGHT);

        // 开始倒计时
        if (gameendcountdown != null && !gameendcountdown.isCancelled()) {
            gameendcountdown.cancel();
        }
        gameendcountdown = new BukkitRunnable() {
            @Override
            public void run() {
                if (!bankgame.isStart) {
                    this.cancel();
                    return;
                }
                if (bankgame.remainTime == 30) {
                    instance.getServer().broadcast(miniMessage.deserialize("<b><#ff2a26>>>> 还剩最后 30 秒！"));
                    for (Player player : bankgame.players) {
                        if (player != null && player.isOnline()) {
                            player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 2);
                            player.sendTitlePart(TitlePart.TITLE, miniMessage.deserialize("<b><#ff2a26>⌚!!!"));
                        }
                    }
                }

                if (bankgame.remainTime > 0) {
                    bankgame.remainTime--;
                    updatesidebar();
                    Bankgamebossbar.updateBossbar();
                } else {
                    Endgame.endgame();
                    this.cancel();
                }
            }
        }.runTaskTimer(instance, 0, 20);
    }

    private static Shulker spawnMarkerShulker(Location loc, Team team, boolean glowing) {
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        Shulker shulker = (Shulker) loc.getWorld().spawnEntity(loc, EntityType.SHULKER);
        shulker.addScoreboardTag(Bankgame.ENTITY_TAG);
        Teammanager.addentityToTeam(team, shulker);
        shulker.setAI(false);
        shulker.setPeek(0);
        shulker.setSilent(true);
        shulker.setInvulnerable(true);
        shulker.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 99999 * 20, 10, true, false));
        if (glowing) {
            shulker.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 99999 * 20, 1, true, false));
        }
        shulker.teleport(shulker.getLocation().add(0, -1, 0));
        return shulker;
    }

    public static void clearTrackedBarrels() {
        for (Location loc : bankgame.openedBarrelLocations) {
            if (loc != null && loc.getWorld() != null) {
                BlockState state = loc.getBlock().getState();
                if (state instanceof Barrel barrel) {
                    barrel.getInventory().clear();
                }
            }
        }
        bankgame.openedBarrelLocations.clear();
        bankgame.lootedBarrels.clear();
    }

    public static void cleanupArenaEntities() {
        if (bankgame.bankgameLocation == null || bankgame.bankgameLocation.getWorld() == null) {
            return;
        }
        World world = bankgame.bankgameLocation.getWorld();
        BoundingBox arenaBox = getArenaBoundingBox(world);

        for (Entity entity : world.getEntities()) {
            if (entity.getScoreboardTags().contains(Bankgame.ENTITY_TAG)) {
                entity.remove();
                continue;
            }
            if ((entity instanceof Item || entity instanceof Arrow) && arenaBox != null && arenaBox.contains(entity.getLocation().toVector())) {
                entity.remove();
            }
        }
    }

    private static BoundingBox getArenaBoundingBox(World world) {
        Location c1 = bankgame.cornerLocation1;
        Location c2 = bankgame.cornerLocation2;
        if (c1 == null || c2 == null || c1.getWorld() == null || c2.getWorld() == null) {
            return null;
        }
        if (!c1.getWorld().equals(world) || !c2.getWorld().equals(world)) {
            return null;
        }
        if (c1.getBlockX() == c2.getBlockX() && c1.getBlockY() == c2.getBlockY() && c1.getBlockZ() == c2.getBlockZ()) {
            return null;
        }
        return BoundingBox.of(c1, c2).expand(16, 16, 16);
    }
}
