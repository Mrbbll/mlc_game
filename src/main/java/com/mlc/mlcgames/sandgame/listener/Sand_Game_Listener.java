package com.mlc.mlcgames.sandgame.listener;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.core.SandgameRules;
import com.mlc.mlcgames.sandgame.gamephase.end;
import com.mlc.mlcgames.sandgame.items.itemmanager;
import com.mlc.mlcgames.sandgame.items.shopmenuitem;
import com.mlc.mlcgames.sandgame.managers.Bossbarmanager;
import com.mlc.mlcgames.sandgame.managers.DeviceManager;
import com.mlc.mlcgames.sandgame.managers.Sidebarmanager;
import com.mlc.mlcgames.sandgame.managers.StealTimer;
import com.mlc.mlcgames.sandgame.menus.ShopMenu;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.Map;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class Sand_Game_Listener implements Listener {

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDie(PlayerDeathEvent event) {
        if (!Sandgame.isstart) return;
        Player player = event.getEntity();
        if (!Sandgame.isActiveTeamPlayer(player)) return;

        // 取消默认死亡界面，改用丝滑的“瞬切观战 + 复活倒计时”流程
        event.setCancelled(true);
        handleVirtualDeath(player, event.getEntity().getKiller(), false);
    }

    private void handleVirtualDeath(Player player, Player directKiller, boolean byVoid) {
        Location deathLoc = player.getLocation().clone();
        if (Sandgame.config.dropSandOnDeath) {
            dropPlayerSand(player, deathLoc);
        }

        // 记录死亡
        Sandgame.stats.recordDeath(player.getUniqueId(), player.getName());

        // 解析击杀者（支持近战/弓箭/防御塔归因）
        Player killer = directKiller;
        Integer towerTeam = null;
        if (killer == null) {
            Long lastHit = Sandgame.lastTowerHitByTeam.remove(player.getUniqueId());
            Integer lastTeam = Sandgame.lastTowerTeamId.remove(player.getUniqueId());
            if (lastHit != null && lastTeam != null && System.currentTimeMillis() - lastHit <= 6000L) {
                towerTeam = lastTeam;
            }
        }

        String victimTag = coloredName(player);
        if (killer != null && !killer.equals(player) && Sandgame.isActiveTeamPlayer(killer)) {
            Sandgame.stats.recordKill(killer.getUniqueId(), killer.getName());
            int reward = Sandgame.config.killReward;
            if (reward > 0) {
                Sandgame.stats.addMoney(killer.getUniqueId(), reward);
            }
            killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.4f);
            Sandgame.broadcast(Sandgame.config.prefixed("kill_broadcast",
                    Placeholder.parsed("killer", coloredName(killer)),
                    Placeholder.parsed("victim", victimTag),
                    SandgameConfig.unparsed("reward", reward)));
        } else if (towerTeam != null) {
            Sandgame.broadcast(Sandgame.config.prefixed("kill_by_tower",
                    Placeholder.parsed("victim", victimTag),
                    Placeholder.parsed("team", Sandgame.teamDisplayName(towerTeam))));
        } else if (byVoid) {
            Sandgame.broadcast(Sandgame.config.prefixed("kill_by_void",
                    Placeholder.parsed("victim", victimTag)));
        }

        // 切入旁观模式并回本队复活点等待倒计时
        player.leaveVehicle();
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(maxHealth != null ? maxHealth.getValue() : 20.0);
        player.setFoodLevel(20);
        player.setFireTicks(0);
        player.setFallDistance(0);
        player.clearActivePotionEffects();
        player.setGameMode(GameMode.SPECTATOR);
        player.teleport(playerTeamLoc(player));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_DEATH, 0.9f, 0.9f);
        Sidebarmanager.updatesidebar();

        Sandgame.cancelRespawnTask(player.getUniqueId());
        int totalSeconds = Math.max(1, Sandgame.config.respawnSeconds);
        BukkitTask task = new BukkitRunnable() {
            int remaining = totalSeconds;

            @Override
            public void run() {
                if (!Sandgame.isstart || !player.isOnline() || !Sandgame.isActiveTeamPlayer(player)) {
                    Sandgame.respawnTasks.remove(player.getUniqueId());
                    cancel();
                    return;
                }
                if (remaining <= 0) {
                    Sandgame.respawnTasks.remove(player.getUniqueId());
                    respawnPlayer(player);
                    cancel();
                    return;
                }
                player.showTitle(Title.title(
                        Sandgame.config.message("respawn_title"),
                        Sandgame.config.message("respawn_subtitle", SandgameConfig.unparsed("seconds", remaining)),
                        Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ofMillis(100))
                ));
                player.sendActionBar(miniMessage.deserialize("<yellow>复活倒计时：<b>" + remaining + "s"));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.0f);
                remaining--;
            }
        }.runTaskTimer(instance, 0L, 20L);
        Sandgame.respawnTasks.put(player.getUniqueId(), task);
    }

    private void dropPlayerSand(Player player, Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        Inventory inv = player.getInventory();
        int totalSand = 0;
        // 遍历 getSize() 覆盖主背包、护甲与副手，避免副手沙子重复计算
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && item.getType() == Material.SAND) {
                totalSand += item.getAmount();
                inv.setItem(i, null);
            }
        }
        if (totalSand > 0) {
            ItemStack dropStack = itemmanager.createSand(totalSand);
            Item drop = loc.getWorld().dropItemNaturally(loc, dropStack);
            drop.setGlowing(true);
            drop.customName(miniMessage.deserialize("<b><#e6c35c>金沙"));
            drop.setCustomNameVisible(true);
            drop.setUnlimitedLifetime(true);
            Sandgame.trackEntity(drop);
        }
    }

    private void respawnPlayer(Player player) {
        if (!Sandgame.isstart || !player.isOnline() || !Sandgame.isActiveTeamPlayer(player)) return;
        player.setGameMode(GameMode.ADVENTURE);
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(maxHealth != null ? maxHealth.getValue() : 20.0);
        player.setFoodLevel(20);
        player.setSaturation(8.0f);
        player.setFireTicks(0);
        player.setFallDistance(0);
        player.clearActivePotionEffects();
        player.teleport(playerTeamLoc(player));
        if (Sandgame.config.keepBaseItemsOnDeath) {
            itemmanager.ensureBaseItems(player);
        }
        Sandgame.grantSpawnProtection(player.getUniqueId());
        player.sendMessage(Sandgame.config.prefixed("respawn_done",
                SandgameConfig.unparsed("seconds", Sandgame.config.respawnProtectionSeconds)));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);
        Sidebarmanager.updatesidebar();
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        if (!Sandgame.isstart) return;
        Player player = event.getPlayer();
        if (Sandgame.isActiveTeamPlayer(player)) {
            event.setRespawnLocation(playerTeamLoc(player));
        }
    }

    private Location playerTeamLoc(Player player) {
        int teamId = Sandgame.getTeamId(player);
        Location loc = Sandgame.getTeamSpawn(teamId);
        if (loc == null || loc.getWorld() == null) {
            return Sandgame.defaultWorld().getSpawnLocation();
        }
        return loc;
    }

    private String coloredName(Player player) {
        int teamId = Sandgame.getTeamId(player);
        String color = teamId == 1 ? "<red>" : (teamId == 2 ? "<blue>" : "<white>");
        return color + player.getName();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!Sandgame.isSandgamePlayer(player)) return;

        // 准备阶段/倒计时阶段禁止一切伤害
        if (!Sandgame.isstart || player.getGameMode() == GameMode.SPECTATOR) {
            event.setCancelled(true);
            return;
        }
        // 复活无敌保护
        if (Sandgame.isSpawnProtected(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        // 用事件取消摔落伤害，不再污染全局世界 GameRule
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && Sandgame.config.disableFallDamage) {
            event.setCancelled(true);
            return;
        }
        // 虚空防卡死：直接进入虚拟死亡流程
        if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
            event.setCancelled(true);
            handleVirtualDeath(player, null, true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerGetDamageByEntity(EntityDamageByEntityEvent event) {
        if (!Sandgame.isstart) return;
        if (!(event.getEntity() instanceof Player victim)) return;
        if (!Sandgame.isActiveTeamPlayer(victim)) return;

        Player attacker = resolvePlayerAttacker(event.getDamager());
        if (attacker == null) return;

        // 同队禁伤（双重保险）
        if (Sandgame.getTeamId(attacker) == Sandgame.getTeamId(victim)) {
            event.setCancelled(true);
            return;
        }

        // 修复：支持攻击者与受击者双侧可配置破隐身，并支持弓箭射击
        if (SandgameRules.shouldBreakInvisibility(true, true, Sandgame.config.invisBreakOnAttack, Sandgame.config.invisBreakOnDamaged)) {
            attacker.removePotionEffect(PotionEffectType.INVISIBILITY);
        }
        if (SandgameRules.shouldBreakInvisibility(true, false, Sandgame.config.invisBreakOnAttack, Sandgame.config.invisBreakOnDamaged)) {
            victim.removePotionEffect(PotionEffectType.INVISIBILITY);
        }

        // 受敌方攻击时打断偷沙进度
        StealTimer.interruptThief(victim);
    }

    private Player resolvePlayerAttacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }

    @EventHandler
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!Sandgame.isstart) return;
        if (event.getEntity().getShooter() instanceof Player shooter && Sandgame.isActiveTeamPlayer(shooter)) {
            Sandgame.trackEntity(event.getEntity());
        }
    }

    @EventHandler
    public void onItemDespawn(ItemDespawnEvent event) {
        if (Sandgame.isstart && Sandgame.trackedEntities.contains(event.getEntity().getUniqueId())
                && event.getEntity().getItemStack().getType() == Material.SAND) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerClickShopMenu(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ShopMenu.ShopMenuHolder)) {
            return;
        }
        // 阻止在商店打开期间任何拖放/Shift-点击篡改商品
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!Sandgame.isstart) {
            player.closeInventory();
            return;
        }

        Inventory top = event.getView().getTopInventory();
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(top)) {
            return;
        }

        int slot = event.getRawSlot();
        if (slot == ShopMenu.SLOT_CLOSE) {
            player.closeInventory();
            return;
        }

        shopmenuitem.ShopEntry entry = shopmenuitem.getBySlot(slot);
        if (entry == null) return;

        int teamId = Sandgame.getTeamId(player);
        int qty = (event.isShiftClick() && entry.allowBulkBuy()) ? 4 : 1;
        int unitPrice = Sandgame.effectivePrice(teamId, entry);
        int totalPrice = unitPrice * qty;
        int balance = Sandgame.stats.getMoney(player.getUniqueId());

        if (!SandgameRules.canAfford(balance, totalPrice)) {
            int missing = SandgameRules.missingAmount(balance, totalPrice);
            player.sendMessage(Sandgame.config.prefixed("shop_fail",
                    SandgameConfig.unparsed("price", totalPrice),
                    SandgameConfig.unparsed("missing", missing)));
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_BREAK, 0.8f, 1.4f);
            return;
        }

        Sandgame.stats.spendMoney(player.getUniqueId(), totalPrice);
        Sandgame.recordTeamPurchase(teamId, entry.id(), qty);
        int newBalance = Sandgame.stats.getMoney(player.getUniqueId());

        for (int i = 0; i < qty; i++) {
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(entry.baseItem().clone());
            leftover.values().forEach(item -> {
                Item drop = player.getWorld().dropItemNaturally(player.getLocation(), item);
                Sandgame.trackEntity(drop);
            });
        }

        String displayName = qty > 1 ? entry.shortName() + " x" + qty : entry.shortName();
        player.sendMessage(Sandgame.config.prefixed("shop_success",
                SandgameConfig.unparsed("item", displayName),
                SandgameConfig.unparsed("price", totalPrice),
                SandgameConfig.unparsed("balance", newBalance)));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.8f);

        // 实时刷新商店内价格颜色与余额
        ShopMenu.refreshFor(player, top);
    }

    @EventHandler
    public void onShopDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ShopMenu.ShopMenuHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onProtectBaseGearClick(InventoryClickEvent event) {
        if (!Sandgame.isstart) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!Sandgame.isActiveTeamPlayer(player)) return;
        if (event.getSlotType() == InventoryType.SlotType.ARMOR && itemmanager.isBaseItem(event.getCurrentItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (!Sandgame.isstart) return;
        Player player = event.getPlayer();
        if (!Sandgame.isActiveTeamPlayer(player)) return;
        if (itemmanager.isBaseItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            return;
        }
        Sandgame.trackEntity(event.getItemDrop());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerPlaceBlock(BlockPlaceEvent event) {
        if (!Sandgame.isstart) return;
        Player player = event.getPlayer();
        if (!Sandgame.isActiveTeamPlayer(player)) return;
        Block block = event.getBlockPlaced();
        if (block.getType() == Material.COBWEB) {
            Sandgame.player_placed_blocks.add(block);
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerBreakBlock(BlockBreakEvent event) {
        if (!Sandgame.isstart) return;
        Player player = event.getPlayer();
        if (!Sandgame.isActiveTeamPlayer(player)) return;
        Block block = event.getBlock();
        if (block.getType() == Material.COBWEB) {
            Sandgame.player_placed_blocks.remove(block);
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerOpenShop(InventoryOpenEvent event) {
        if (!Sandgame.isstart) return;
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!Sandgame.isActiveTeamPlayer(player) || player.getGameMode() != GameMode.ADVENTURE) return;
        if (event.getInventory().getType() == InventoryType.BARREL) {
            event.setCancelled(true);
            ShopMenu.open(player);
            player.playSound(player.getLocation(), Sound.BLOCK_BARREL_OPEN, 0.9f, 1.1f);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerPickupItem(EntityPickupItemEvent event) {
        if (!Sandgame.isstart) return;
        if (!(event.getEntity() instanceof Player player)) return;
        if (!Sandgame.isActiveTeamPlayer(player)) return;
        // 阻止观战复活中的玩家捡走沙子或绿宝石
        if (player.getGameMode() != GameMode.ADVENTURE) {
            event.setCancelled(true);
            return;
        }
        ItemStack item = event.getItem().getItemStack();
        if (item.getType() == Material.EMERALD) {
            int amount = item.getAmount();
            int gain = amount * Sandgame.config.emeraldValue;
            event.getItem().remove();
            event.setCancelled(true);
            int balance = Sandgame.stats.addMoney(player.getUniqueId(), gain);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.8f);
            player.sendActionBar(miniMessage.deserialize("<green>+" + gain + " 金币 <dark_gray>| <gray>当前：<yellow><b>" + balance));
        }
    }

    @EventHandler
    public void onPlayerUseItem(PlayerInteractEvent event) {
        if (!Sandgame.isstart) return;
        if (!event.getAction().isRightClick()) return;
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!Sandgame.isActiveTeamPlayer(player) || player.getGameMode() != GameMode.ADVENTURE) return;

        // 木桶右键照常触发打开商店
        if (event.getClickedBlock() != null && event.getClickedBlock().getType() == Material.BARREL) {
            return;
        }

        ItemStack item = event.getItem();
        if (item == null) return;

        switch (item.getType()) {
            case EMERALD_BLOCK, SANDSTONE, OBSIDIAN -> {
                event.setCancelled(true);
                deployDevice(player, deviceTypeOf(item.getType()), placementLocation(event), item);
            }
            case SUGAR, BLAZE_POWDER, SHIELD -> {
                event.setCancelled(true);
                upgradeDevice(player, upgradeTypeOf(item.getType()), item);
            }
            case TNT -> {
                event.setCancelled(true);
                if (DeviceManager.detonateBomb(player, event.getClickedBlock())) {
                    consumeOne(item);
                }
            }
            default -> {}
        }
    }

    private void deployDevice(Player player, DeviceManager.DeviceType type, Location loc, ItemStack item) {
        if (type == null) return;
        DeviceManager.Device device = DeviceManager.placeDevice(type, player, loc);
        if (device == null) return; // 错误消息已在 DeviceManager 内发送
        consumeOne(item);
        player.playSound(player.getLocation(), Sound.BLOCK_STONE_PLACE, 1.0f, 1.1f);
        player.sendMessage(Sandgame.config.prefixed("device_placed",
                SandgameConfig.unparsed("item", DeviceManager.displayNameOf(type))));
        Sidebarmanager.updatesidebar();
    }

    private void upgradeDevice(Player player, DeviceManager.UpgradeType upgrade, ItemStack item) {
        if (upgrade == null) return;
        if (DeviceManager.upgradeDevice(player, upgrade)) {
            consumeOne(item);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.3f);
        }
    }

    private void consumeOne(ItemStack item) {
        item.setAmount(Math.max(0, item.getAmount() - 1));
    }

    private Location placementLocation(PlayerInteractEvent event) {
        Block clicked = event.getClickedBlock();
        if (clicked != null) {
            return clicked.getLocation().add(0.5, 1.0, 0.5);
        }
        Player player = event.getPlayer();
        return player.getLocation().add(player.getLocation().getDirection().multiply(2.0)).add(0, 0.5, 0);
    }

    private DeviceManager.DeviceType deviceTypeOf(Material material) {
        return switch (material) {
            case EMERALD_BLOCK -> DeviceManager.DeviceType.COIN_GENERATOR;
            case SANDSTONE -> DeviceManager.DeviceType.SAND_GENERATOR;
            case OBSIDIAN -> DeviceManager.DeviceType.TOWER;
            default -> null;
        };
    }

    private DeviceManager.UpgradeType upgradeTypeOf(Material material) {
        return switch (material) {
            case SUGAR -> DeviceManager.UpgradeType.SPEED;
            case BLAZE_POWDER -> DeviceManager.UpgradeType.ATTACK;
            case SHIELD -> DeviceManager.UpgradeType.ARMOR;
            default -> null;
        };
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!Sandgame.isSandgamePlayer(player)) return;

        int teamId = Sandgame.getTeamId(player);
        // 对局中掉线掉落所带金沙，避免关键资源随掉线消失
        if (Sandgame.isstart && Sandgame.isActiveTeamPlayer(player)) {
            dropPlayerSand(player, player.getLocation());
            StealTimer.interruptThief(player);
        }
        Sandgame.cancelRespawnTask(player.getUniqueId());
        Sandgame.spawnProtectionUntilMs.remove(player.getUniqueId());
        Bossbarmanager.hideFor(player);

        if (!Sandgame.isstart) {
            Teammanager.removePlayerFromTeam(player);
            Sidebarmanager.updatesidebar();
            Bossbarmanager.updateBossBar();
            return;
        }

        int graceSeconds = Sandgame.config.reconnectGraceSeconds;
        if (graceSeconds > 0 && teamId != 0) {
            final var uuid = player.getUniqueId();
            final String playerName = player.getName();
            long deadlineMs = System.currentTimeMillis() + graceSeconds * 1000L;
            Sandgame.clearReconnectSession(uuid);
            BukkitTask expireTask = new BukkitRunnable() {
                @Override
                public void run() {
                    Sandgame.disconnectedPlayers.remove(uuid);
                    if (!Sandgame.isstart) {
                        return;
                    }
                    org.bukkit.scoreboard.Team team = teamId == 1 ? Teammanager.sandgame_team_1 : Teammanager.sandgame_team_2;
                    team.removeEntry(playerName);
                    Sandgame.broadcast(Sandgame.config.prefixed("player_forfeit_disconnect",
                            SandgameConfig.unparsed("player", playerName)));
                    int eff1 = Sandgame.effectiveTeamCount(1);
                    int eff2 = Sandgame.effectiveTeamCount(2);
                    int winner = SandgameRules.evaluateWinner(Sandgame.team_1_sand_count, Sandgame.team_2_sand_count, eff1, eff2);
                    if (winner != 0) {
                        end.endgame_with_winner(winner);
                    } else {
                        Sidebarmanager.updatesidebar();
                    }
                }
            }.runTaskLater(instance, graceSeconds * 20L);
            Sandgame.disconnectedPlayers.put(uuid, new Sandgame.ReconnectSession(teamId, deadlineMs, expireTask));
            Sandgame.broadcast(Sandgame.config.prefixed("player_disconnected",
                    SandgameConfig.unparsed("player", playerName),
                    SandgameConfig.unparsed("seconds", graceSeconds)));
            Sidebarmanager.updatesidebar();
            return;
        }

        Teammanager.removePlayerFromTeam(player);
        int eff1 = Sandgame.effectiveTeamCount(1);
        int eff2 = Sandgame.effectiveTeamCount(2);
        int winner = SandgameRules.evaluateWinner(Sandgame.team_1_sand_count, Sandgame.team_2_sand_count, eff1, eff2);
        if (winner != 0) {
            end.endgame_with_winner(winner);
        } else {
            Sidebarmanager.updatesidebar();
        }
    }
}
