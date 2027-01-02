package com.mlc.mlcgames.bank.listener;

import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.bank.items.Bankgameitemmanager;
import com.mlc.mlcgames.bank.items.Bankgameloottable;
import com.mlc.mlcgames.bank.listener.clickprocess.Jobselect;
import com.mlc.mlcgames.bank.listener.clickprocess.Teamselect;
import com.mlc.mlcgames.bank.menus.BankConfigMenu;
import com.mlc.mlcgames.bank.menus.bankmenus;
import com.mlc.mlcgames.bank.utils.BankInvisibilityArmorInterceptor;
import com.mlc.mlcgames.bank.utils.BankMimicManager;
import com.mlc.mlcgames.bank.utils.Bankgame;
import com.mlc.mlcgames.bank.utils.Setplayerlaydown;
import com.mlc.mlcgames.bank.utils.end.Endgame;
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Team;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static com.mlc.mlcgames.Mlcgames.bankgame;
import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;
import static com.mlc.mlcgames.Teammanager.bankgame_policeteam;
import static com.mlc.mlcgames.Teammanager.bankgame_thiefteam;
import static com.mlc.mlcgames.bank.listener.clickprocess.Openmenu.Openbankmenu;

public class Bankgamelistener implements Listener {
    private static final Set<UUID> releasingPassengers = new HashSet<>();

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

    // 玩家（警察/小偷）Shift+右键举起任意倒地玩家（队友或敌方均可）
    @EventHandler
    public void onPoliceCarryDowned(PlayerInteractEntityEvent event) {
        if (!bankgame.isStart || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player carrier = event.getPlayer();
        Team carrierTeam = Teammanager.getPlayerTeam(carrier);
        boolean validTeam = bankgame_policeteam.equals(carrierTeam) || bankgame_thiefteam.equals(carrierTeam);
        if (!carrier.isSneaking()
                || !bankgame.players.contains(carrier)
                || !validTeam
                || bankgame.isDowned(carrier)
                || bankgame.isCarrying(carrier)) {
            return;
        }
        if (!(event.getRightClicked() instanceof Player target) || target.equals(carrier)) {
            return;
        }
        if (!bankgame.players.contains(target) || !bankgame.isDowned(target) || bankgame.isBeingCarried(target)) {
            return;
        }
        Setplayerlaydown session = bankgame.laydownSessions.get(target.getUniqueId());
        if (session == null) {
            return;
        }
        event.setCancelled(true);
        if (BankMimicManager.getInstance().isDisguised(carrier)) {
            BankMimicManager.getInstance().undisguise(carrier, "搬运玩家，伪装已解除！");
        }
        session.setCarried(carrier.getUniqueId(), target);
        bankgame.carryingPlayers.put(carrier.getUniqueId(), target.getUniqueId());
        bankgame.carryStartTimeMs.put(carrier.getUniqueId(), System.currentTimeMillis());
        // 搬运期间给搬运者缓慢 II debuff（由 Setplayerlaydown 通过头顶跟随保持平躺趴姿，不再使用 addPassenger）
        carrier.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 9999 * 20, 1, true, false));
        carrier.playSound(carrier.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 1.0f, 0.9f);
        target.playSound(target.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 1.0f, 0.9f);

        Team targetTeam = Teammanager.getPlayerTeam(target);
        boolean sameTeam = carrierTeam != null && carrierTeam.equals(targetTeam);
        String carrierRole = sameTeam ? "队友" : (bankgame_policeteam.equals(carrierTeam) ? "警察" : "小偷");
        carrier.sendActionBar(miniMessage.deserialize("<aqua><b>已举起 " + target.getName() + "</b> <gray>· 按 Shift 放下"));
        target.sendActionBar(miniMessage.deserialize("<aqua><b>你已被" + carrierRole + " " + carrier.getName() + " 举起！"));
    }

    // 搬运者按 Shift 放下举起的倒地玩家
    @EventHandler
    public void onPoliceDropDowned(PlayerToggleSneakEvent event) {
        if (!bankgame.isStart || !event.isSneaking()) {
            return;
        }
        Player carrier = event.getPlayer();
        if (!bankgame.isCarrying(carrier)) {
            return;
        }
        long startMs = bankgame.carryStartTimeMs.getOrDefault(carrier.getUniqueId(), 0L);
        if (System.currentTimeMillis() - startMs < 400L) {
            return;
        }
        releaseCarriedPlayer(carrier, true);
    }

    // 禁止被举起的倒地玩家自行按 Shift 下车挣脱
    @EventHandler
    public void onCarriedPlayerDismount(EntityDismountEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (!(event.getEntity() instanceof Player downed)) {
            return;
        }
        if (releasingPassengers.contains(downed.getUniqueId())) {
            return;
        }
        if (bankgame.isBeingCarried(downed)) {
            event.setCancelled(true);
        }
    }

    public static void releaseCarriedPlayer(Player carrier, boolean notify) {
        releaseCarriedPlayer(carrier, notify, "已放下 ");
    }

    public static void releaseCarriedPlayer(Player carrier, boolean notify, String carrierPrefix) {
        if (carrier == null) {
            return;
        }
        UUID targetUuid = bankgame.carryingPlayers.remove(carrier.getUniqueId());
        bankgame.carryStartTimeMs.remove(carrier.getUniqueId());
        if (targetUuid == null) {
            return;
        }
        // 移除搬运者身上的缓慢 II debuff（若搬运者自己未倒地）
        if (carrier.isOnline() && !bankgame.isDowned(carrier)) {
            carrier.removePotionEffect(PotionEffectType.SLOWNESS);
        }
        Player target = Bukkit.getPlayer(targetUuid);
        Setplayerlaydown session = bankgame.laydownSessions.get(targetUuid);
        releasingPassengers.add(targetUuid);
        try {
            if (target != null && carrier.getPassengers().contains(target)) {
                carrier.removePassenger(target);
            }
        } finally {
            releasingPassengers.remove(targetUuid);
        }
        if (target != null && target.isOnline()) {
            var dir = carrier.getLocation().getDirection().setY(0);
            Location dropLoc = dir.lengthSquared() > 1e-4
                    ? carrier.getLocation().clone().add(dir.normalize().multiply(0.8))
                    : carrier.getLocation().clone();
            if (dropLoc.getBlock().isPassable()) {
                target.teleport(dropLoc);
            } else {
                target.teleport(carrier.getLocation());
            }
            if (session != null) {
                session.setReleased(target);
            } else {
                target.setPose(Pose.STANDING, false);
            }
            if (notify) {
                carrier.playSound(carrier.getLocation(), Sound.BLOCK_WOOL_PLACE, 1.0f, 0.9f);
                target.playSound(target.getLocation(), Sound.BLOCK_WOOL_PLACE, 1.0f, 0.9f);
                carrier.sendActionBar(miniMessage.deserialize("<yellow><b>" + carrierPrefix + target.getName()));
                target.sendActionBar(miniMessage.deserialize("<red><b>你已被放下，等待队友救援"));
            }
        } else if (session != null) {
            session.setReleased(null);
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

        BankInvisibilityArmorInterceptor.getInstance().showArmor(player);
        BankMimicManager.getInstance().handleQuit(player);
        releaseCarriedPlayer(player, false);
        Setplayerlaydown laydown = bankgame.laydownSessions.remove(player.getUniqueId());
        if (laydown != null) {
            laydown.forceCancel(player);
        }
        bankgame.downedPlayers.remove(player.getUniqueId());
        Setplayerlaydown.removeNoJump(player);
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
                    releaseCarriedPlayer(player, false);
                    BankMimicManager.getInstance().undisguise(player, null);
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

    // 抢银行中玩家获得/失去隐身药水时，同步隐藏/恢复盔甲显示
    @EventHandler
    public void onInvisibilityChange(EntityPotionEffectEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (!(event.getEntity() instanceof Player player) || !bankgame.players.contains(player)) {
            return;
        }
        if (!PotionEffectType.INVISIBILITY.equals(event.getModifiedType())) {
            return;
        }
        EntityPotionEffectEvent.Action action = event.getAction();
        if (action == EntityPotionEffectEvent.Action.ADDED || action == EntityPotionEffectEvent.Action.CHANGED) {
            BankInvisibilityArmorInterceptor.getInstance().hideArmor(player);
        } else if (action == EntityPotionEffectEvent.Action.REMOVED || action == EntityPotionEffectEvent.Action.CLEARED) {
            BankInvisibilityArmorInterceptor.getInstance().showArmor(player);
        }
    }

    // 模仿画布交互：Shift+右键绑定方块（限一次），普通右键伪装/取消（1 秒冷却）
    @EventHandler
    public void onMimicCanvasInteract(PlayerInteractEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (!event.getAction().isRightClick()) {
            return;
        }
        ItemStack item = event.getItem();
        if (!BankMimicManager.getInstance().isMimicCanvas(item)) {
            return;
        }
        Player player = event.getPlayer();
        if (!bankgame.players.contains(player) || bankgame.isDowned(player)) {
            event.setCancelled(true);
            return;
        }
        // 阻止把画贴到墙上
        event.setCancelled(true);

        if (player.isSneaking() && event.getClickedBlock() != null) {
            BankMimicManager.getInstance().handleSelectBlock(player, event.getClickedBlock(), item);
        } else {
            BankMimicManager.getInstance().handleToggleDisguise(player);
        }
    }

    // 冒险模式下左键挥手识破假方块（不依赖客户端挖掘包）
    @EventHandler
    public void onMimicLeftClickExpose(PlayerInteractEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (!event.getAction().isLeftClick()) {
            return;
        }
        if (!BankMimicManager.getInstance().hasActiveDisguises()) {
            return;
        }
        Player clicker = event.getPlayer();
        if (!bankgame.players.contains(clicker) || bankgame.isDowned(clicker)) {
            return;
        }
        BankMimicManager.getInstance().handleLeftClickExpose(clicker);
    }

    // 冒险模式下左键点击假方块时，客户端可能仅发送挥手包而不触发 PlayerInteractEvent，这里兜底 100% 捕获
    @EventHandler
    public void onMimicArmSwingExpose(PlayerAnimationEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) {
            return;
        }
        if (!BankMimicManager.getInstance().hasActiveDisguises()) {
            return;
        }
        Player clicker = event.getPlayer();
        if (!bankgame.players.contains(clicker) || bankgame.isDowned(clicker)) {
            return;
        }
        BankMimicManager.getInstance().handleLeftClickExpose(clicker);
    }

    // 模仿画布移动退出伪装（原地转头不退出）
    @EventHandler
    public void onMimicMove(PlayerMoveEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (BankMimicManager.getInstance().isDisguised(event.getPlayer())) {
            BankMimicManager.getInstance().handleMove(event.getPlayer(), event.getTo());
        }
    }

    // 伪装期间受击或攻击自动现形
    @EventHandler
    public void onMimicDamage(EntityDamageEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (event.getEntity() instanceof Player victim && BankMimicManager.getInstance().isDisguised(victim)) {
            BankMimicManager.getInstance().undisguise(victim, "受到攻击，伪装已解除！");
        }
        if (event instanceof EntityDamageByEntityEvent byEntity
                && byEntity.getDamager() instanceof Player attacker) {
            if (bankgame.isDowned(attacker)) {
                event.setCancelled(true);
                return;
            }
            // 搬运者不会误伤自己正在搬运的人
            if (event.getEntity() instanceof Player victim
                    && bankgame.isCarrying(attacker)
                    && attacker.getUniqueId().equals(getCarrierUuid(victim))) {
                event.setCancelled(true);
                return;
            }
            if (BankMimicManager.getInstance().isDisguised(attacker)) {
                BankMimicManager.getInstance().undisguise(attacker, "发起攻击，伪装已解除！");
            }
        }
    }

    // 搬运者射出的箭/投射物穿透自己头顶正在搬运的玩家，不阻挡射击
    @EventHandler
    public void onCarrierProjectilePassThrough(ProjectileHitEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (!(event.getHitEntity() instanceof Player victim)) {
            return;
        }
        if (!(event.getEntity().getShooter() instanceof Player shooter)) {
            return;
        }
        if (bankgame.isCarrying(shooter) && shooter.getUniqueId().equals(getCarrierUuid(victim))) {
            event.setCancelled(true);
        }
    }

    private UUID getCarrierUuid(Player downed) {
        if (downed == null) {
            return null;
        }
        Setplayerlaydown session = bankgame.laydownSessions.get(downed.getUniqueId());
        return session != null ? session.getCarrierUuid() : null;
    }

    // 搬运者或被搬运者受伤时掉落被搬运的倒地玩家（忽略已取消伤害如友伤）
    @EventHandler(ignoreCancelled = true)
    public void onCarrierDamagedDrop(EntityDamageEvent event) {
        if (!bankgame.isStart || event.getFinalDamage() <= 0) {
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        if (bankgame.isCarrying(victim)) {
            releaseCarriedPlayer(victim, true, "受到伤害，已掉落 ");
            return;
        }
        if (bankgame.isBeingCarried(victim)) {
            Setplayerlaydown session = bankgame.laydownSessions.get(victim.getUniqueId());
            if (session != null && session.getCarrierUuid() != null) {
                Player carrier = Bukkit.getPlayer(session.getCarrierUuid());
                if (carrier != null) {
                    releaseCarriedPlayer(carrier, true, "被搬运者受伤，已掉落 ");
                } else {
                    session.setReleased(victim);
                }
            }
        }
    }

    // 禁止倒地玩家跳跃
    @EventHandler
    public void onDownedJump(PlayerJumpEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (bankgame.isDowned(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    // 防止被搬运期间（临时开启 allowFlight 防踢）倒地玩家双击空格进入飞行
    @EventHandler
    public void onDownedToggleFlight(PlayerToggleFlightEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (bankgame.isDowned(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    // 禁止倒地玩家（未被搬运时）通过跳跃/位移移动，保留视角转动和自然下落
    @EventHandler
    public void onDownedMoveLock(PlayerMoveEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        Player player = event.getPlayer();
        if (!bankgame.isDowned(player) || bankgame.isBeingCarried(player)) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() == null || !from.getWorld().equals(to.getWorld())) {
            return;
        }
        if (from.distanceSquared(to) > 2.25) {
            return;
        }
        boolean horizontalMoved = Math.abs(to.getX() - from.getX()) > 1e-4 || Math.abs(to.getZ() - from.getZ()) > 1e-4;
        boolean movedUp = to.getY() - from.getY() > 1e-4;
        if (horizontalMoved || movedUp) {
            event.setTo(new Location(
                    from.getWorld(),
                    from.getX(),
                    Math.min(from.getY(), to.getY()),
                    from.getZ(),
                    to.getYaw(),
                    to.getPitch()
            ));
        }
    }

    // 倒地玩家不再吸引狗（及其他生物）的仇恨
    @EventHandler
    public void onEntityTargetDowned(EntityTargetLivingEntityEvent event) {
        if (!bankgame.isStart) {
            return;
        }
        if (!(event.getTarget() instanceof Player target)) {
            return;
        }
        if (bankgame.isDowned(target)) {
            event.setCancelled(true);
            event.setTarget(null);
            if (event.getEntity() instanceof Mob mob) {
                if (target.equals(mob.getTarget())) {
                    mob.setTarget(null);
                }
                if (mob instanceof Wolf wolf) {
                    wolf.setAngry(false);
                }
            }
        }
    }
}
