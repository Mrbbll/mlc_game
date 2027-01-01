package com.mlc.mlcgames.zombieday.listener;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import com.mlc.mlcgames.zombieday.gamephase.End;
import com.mlc.mlcgames.zombieday.inv.*;
import com.mlc.mlcgames.zombieday.managers.Lottery;
import com.mlc.mlcgames.zombieday.managers.ZombiedayHud;
import com.mlc.mlcgames.zombieday.managers.ZombiedayStats;
import com.mlc.mlcgames.zombieday.managers.ZombiedayStats.EndReason;
import com.mlc.mlcgames.zombieday.managers.AreaManager;
import com.mlc.mlcgames.zombieday.tactical.TacticalManager;
import com.mlc.mlcgames.zombieday.zombie.ZombieLoot;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.mlc.mlcgames.Mlcgames.*;
import static com.mlc.mlcgames.zombieday.zombie.Spawner.zombie_type;

public class EntityListener implements Listener {
    public static final NamespacedKey REVIVE_TARGET_KEY = new NamespacedKey(instance, "revive_player");
    /** 保存倒地玩家在尸变僵尸身上的整套装备快照（按尸变僵尸 UUID 索引），尸变体被击杀时掉落。 */
    private static final Map<UUID, List<ItemStack>> DOWNED_PLAYER_DROPS = new HashMap<>();

    public static void clearDownedDrops() {
        DOWNED_PLAYER_DROPS.clear();
    }
    @EventHandler
    public static void onblockbreak(BlockBreakEvent event){
        if(!Zombiedaygame.isstart){
            return;
        }
        Player player = event.getPlayer();
        if(!Teammanager.isPlayerInTeam(player,Teammanager.zombieday_team)){
            return;
        };
        Material material = event.getBlock().getType();
        if(material.equals(Material.OAK_LOG)){
            event.getPlayer().getInventory().addItem(ItemStack.of(material));
            event.setCancelled(true);
            return;
        }
        else if(material.equals(Material.GRAVEL)) {
            event.getPlayer().getInventory().addItem(ItemStack.of(Material.FLINT));
            event.setCancelled(true);
            return;
        }
    }

    @EventHandler
    public static void onplayerdied(PlayerDeathEvent event){
        if(!Zombiedaygame.isstart){
            return;
        }
        Player player = event.getPlayer();
        if(!Teammanager.isPlayerInTeam(player,Teammanager.zombieday_team)){
            return;
        };
        // 倒地先保留背包与经验（方便队友救起）；若尸变僵尸被打死，则掉落整套装备并清空倒地者背包防复制
        event.setKeepInventory(true);
        event.setKeepLevel(true);
        event.getDrops().clear();
        event.setDroppedExp(0);

        player.setGameMode(GameMode.SPECTATOR);
        server.broadcast(miniMessage.deserialize("<b><#ff0033>"+player.getName()+"死亡......"));

        boolean isplayeralldie = true;
        for(Player p:Zombiedaygame.players){
            if(p.getGameMode().equals(GameMode.ADVENTURE)){
                isplayeralldie = false;
                break;
            }
        }
        if(isplayeralldie){
            End.end(EndReason.DEFEAT);
            return;
        }

        World world = player.getWorld();
        Location location = player.getLocation();
        Zombie zombie = (Zombie) world.spawnEntity(location, EntityType.ZOMBIE);
        zombie.setAdult();

        List<ItemStack> snapshot = new ArrayList<>();
        for (ItemStack content : player.getInventory().getContents()) {
            if (content != null && !content.getType().isAir()) {
                snapshot.add(content.clone());
            }
        }
        DOWNED_PLAYER_DROPS.put(zombie.getUniqueId(), snapshot);

        zombie.getEquipment().setHelmet(player.getInventory().getHelmet());
        zombie.getEquipment().setChestplate(player.getInventory().getChestplate());
        zombie.getEquipment().setLeggings(player.getInventory().getLeggings());
        zombie.getEquipment().setBoots(player.getInventory().getBoots());
        zombie.getEquipment().setItemInMainHand(player.getInventory().getItemInMainHand());
        zombie.getEquipment().setItemInOffHand(player.getInventory().getItemInOffHand());
        zombie.customName(miniMessage.deserialize("<#ff3344><b>[倒地救援]</b> <white>" + player.getName()));
        zombie.setCustomNameVisible(true);
        zombie.getPersistentDataContainer().set(REVIVE_TARGET_KEY, PersistentDataType.STRING, player.getUniqueId().toString());
        zombie.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING,9999,1,true,false));
        server.broadcast(miniMessage.deserialize(
                "<b><#ffaa33>" + player.getName() + " 倒地了！</b> <gray>坐标 ("
                        + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ()
                        + ")，手持金苹果右键尸变僵尸救援</gray>"
        ));
        new saveListener(player, zombie);

    }

    @EventHandler
    public static void onsaveplayer(PlayerInteractEntityEvent event){
        if(!Zombiedaygame.isstart){
            return;
        }
        if(!Teammanager.isPlayerInTeam(event.getPlayer(),Teammanager.zombieday_team)){
            return;
        }
        if(event.getRightClicked() instanceof Zombie zombie){
            PersistentDataContainer pdc = zombie.getPersistentDataContainer();
            if (!pdc.has(REVIVE_TARGET_KEY, PersistentDataType.STRING)) {
                return;
            }
            ItemStack itemStack = event.getPlayer().getInventory().getItemInMainHand();
            if(itemStack.getType().equals(Material.GOLDEN_APPLE)){
                itemStack.setAmount(itemStack.getAmount()-1);
                Player saver = event.getPlayer();
                saveplayer(zombie,saver);
            }
        }
    }

    private static void saveplayer(Zombie zombie,Player saver) {
        String uuidStr = zombie.getPersistentDataContainer().get(REVIVE_TARGET_KEY, PersistentDataType.STRING);
        if (uuidStr == null) {
            return;
        }
        Player player;
        try {
            player = Bukkit.getPlayer(UUID.fromString(uuidStr));
        } catch (IllegalArgumentException e) {
            return;
        }
        zombie.setInvulnerable(true);
        zombie.setAI(false);
        zombie.getPersistentDataContainer().remove(REVIVE_TARGET_KEY);

        if(player!=null && player.isOnline() && Teammanager.isPlayerInTeam(player,Teammanager.zombieday_team)) {
            new BukkitRunnable(){
                @Override
                public void run() {
                    if(player.isOnline()&&zombie.isValid()&&Zombiedaygame.isstart){
                        DOWNED_PLAYER_DROPS.remove(zombie.getUniqueId());
                        if (player.isDead()) {
                            player.spigot().respawn();
                        }
                        if (player.getGameMode() == GameMode.SPECTATOR && player.getSpectatorTarget() != null) {
                            player.setSpectatorTarget(null);
                        }
                        player.setGameMode(GameMode.ADVENTURE);
                        player.teleport(zombie);
                        zombie.remove();
                        server.broadcast(miniMessage.deserialize("<b><#47ff69>"+saver.getName()+"救起"+player.getName()));
                    }
                }
            }.runTaskLater(instance,60);
        } else {
            DOWNED_PLAYER_DROPS.remove(zombie.getUniqueId());
            zombie.remove();
        }
    }
    @EventHandler
    private static void entitydie(EntityDeathEvent event){
        if(!Zombiedaygame.isstart){
            return;
        }
        event.setDroppedExp(0);
        if(event.getEntity() instanceof Zombie zombie){
            event.getDrops().clear();
            PersistentDataContainer pdc =  zombie.getPersistentDataContainer();
            // 若是被击杀的倒地玩家尸变僵尸，掉落该玩家的全部装备并清空玩家背包避免复制
            List<ItemStack> playerDrops = DOWNED_PLAYER_DROPS.remove(zombie.getUniqueId());
            if (playerDrops != null || pdc.has(REVIVE_TARGET_KEY, PersistentDataType.STRING)) {
                if (playerDrops != null) {
                    event.getDrops().addAll(playerDrops);
                }
                String uuidStr = pdc.get(REVIVE_TARGET_KEY, PersistentDataType.STRING);
                if (uuidStr != null) {
                    try {
                        Player downed = Bukkit.getPlayer(UUID.fromString(uuidStr));
                        if (downed != null && downed.isOnline()) {
                            downed.getInventory().clear();
                            downed.sendMessage(miniMessage.deserialize("<b><#ff4444>你的尸变体已被击杀，装备已掉落！</b>"));
                        }
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                return;
            }
            String type = pdc.getOrDefault(zombie_type, PersistentDataType.STRING,"null");
            if (!"null".equals(type)) {
                Zombiedaygame.zombies.remove(zombie);
                Zombiedaygame.zombiecount = Zombiedaygame.zombies.size();
                ZombiedayStats.recordKill(event.getEntity().getKiller());
                List<ItemStack> customDrops = ZombieLoot.generateLoot(type);
                event.getDrops().addAll(customDrops);
            }
        } else if (event.getEntity() instanceof IronGolem||event.getEntity() instanceof Silverfish||event.getEntity() instanceof Slime) {
            event.getDrops().clear();
        }
    }
    @EventHandler
    public static void onplayerleave(PlayerQuitEvent event){
        if(!Zombiedaygame.isstart){
            return;
        }
        Player player = event.getPlayer();
        if(!Teammanager.isPlayerInTeam(player,Teammanager.zombieday_team)){
            return;
        }else {
            Objects.requireNonNull(player.getAttribute(Attribute.MAX_HEALTH)).setBaseValue(20);
            Objects.requireNonNull(player.getAttribute(Attribute.MOVEMENT_SPEED)).setBaseValue(0.1);
            Objects.requireNonNull(player.getAttribute(Attribute.BLOCK_BREAK_SPEED)).setBaseValue(1);
            Objects.requireNonNull(player.getAttribute(Attribute.ARMOR)).setBaseValue(0);
            Objects.requireNonNull(player.getAttribute(Attribute.ATTACK_KNOCKBACK)).setBaseValue(0);
            Teammanager.removePlayerFromTeam(player);
            Zombiedaygame.players.remove(player);
        }
        if(Zombiedaygame.players.isEmpty()){
            End.end();
        }
    }

    @EventHandler
    public static void openshopandarea(InventoryOpenEvent event){
        if (!Zombiedaygame.isstart){
            return;
        }
        if(event.getInventory().getType().equals(InventoryType.BEACON)&&Teammanager.isPlayerInTeam((Player) event.getPlayer(),Teammanager.zombieday_team)){
            event.setCancelled(true);
            Block blocklook = event.getPlayer().getTargetBlock(null,4);
            if(!blocklook.getType().equals(Material.BEACON)){
                return;
            }
            Block block = blocklook.getRelative(BlockFace.DOWN);
            if(block.getType().equals(Material.COPPER_BLOCK)){
                BulletInv.open((Player) event.getPlayer());
                return;
            } else if (block.getType().equals(Material.IRON_BLOCK)) {
                PotionInv.open((Player) event.getPlayer());
                return;
            } else if (block.getType().equals(Material.HAY_BLOCK)) {
                FoodInv.open((Player) event.getPlayer());
                return;
            } else if (block.getType().equals(Material.WHITE_WOOL)) {
                ArmorInv.open((Player) event.getPlayer());
                return;
            } else if (block.getType().equals(Material.EMERALD_BLOCK)) {
                EffectInv.open((Player) event.getPlayer());
                return;
            } else if (block.getType().equals(Material.REDSTONE_BLOCK)) {
                TacticalInv.open((Player) event.getPlayer());
                return;
            } else if (block.getType().equals(Material.LODESTONE)) {
                ItemStack item = event.getPlayer().getInventory().getItemInMainHand();
                if (item.getType().equals(Material.EMERALD)) {
                    int num = item.getAmount();
                    if(num>=64){
                        item.setAmount(num-64);
                        ItemStack randomitem = Lottery.getRandomItem();
                        event.getPlayer().getInventory().addItem(randomitem);
                        server.broadcast(
                                miniMessage.deserialize("<b><#d1ffef>"+event.getPlayer().getName()+"在抽奖箱获得了<reset>")
                                        .append(randomitem.effectiveName())
                                        .append(miniMessage.deserialize(" * "+randomitem.getAmount())));
                    }
                    else {
                        event.getPlayer().sendMessage(miniMessage.deserialize("<b><#ff0033>你需要手持64个货币抽奖"));
                    }
                }
            } else if (block.getType().equals(Material.COBBLESTONE_WALL)) {
                Player opener = (Player) event.getPlayer();
                int cost = Zombiedaygame.getNextAreaCost();
                if (TacticalManager.consumeEmerald(opener, cost)) {
                    AreaManager.openarea(block.getLocation());
                    Zombiedaygame.unlockedAreas++;
                    ZombiedayHud.removeAreaHologramNear(block.getLocation());
                    block.getWorld().playSound(block.getLocation(), Sound.BLOCK_IRON_DOOR_OPEN, 1.2f, 0.9f);
                    block.getWorld().playSound(block.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
                    block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, block.getLocation().add(0.5, 1.0, 0.5), 25, 0.8, 0.8, 0.8, 0.05);
                    server.broadcast(
                            miniMessage.deserialize("<b><#55ff55>" + opener.getName() + " 花费 " + cost + " 货币打开了新区域</b>")
                    );
                    server.broadcast(
                            miniMessage.deserialize("<b><#55ff55>下一区域需要 " + Zombiedaygame.getNextAreaCost() + " 货币解锁</b>")
                    );
                } else {
                    int owned = TacticalManager.countEmerald(opener);
                    opener.sendMessage(miniMessage.deserialize(
                            "<b><#ff0033>需要 " + cost + " 货币才能打开该区域（当前背包：" + owned + "）</b>"
                    ));
                }
            }
        }
    }
    @EventHandler
    public static void onplayerclickeffectshop(InventoryClickEvent event){
        if(!Zombiedaygame.isstart){
            return;
        }
        Inventory inv = event.getView().getTopInventory();
        if(inv.equals(EffectInv.inv)){
            event.setCancelled(true);
            ItemStack itemStack = event.getCurrentItem();
            if (itemStack != null) {
                EffectInv.selectHandler(itemStack,(Player) event.getWhoClicked());
            }
        }
    }
    @EventHandler
    public static void onplayerusespawnegg(PlayerInteractEvent event){
        if(!Zombiedaygame.isstart){
            return;
        }
        if(event.getAction().equals(Action.RIGHT_CLICK_BLOCK)){
            Player player = event.getPlayer();
            if(!Teammanager.isPlayerInTeam(player,Teammanager.zombieday_team)){
                return;
            }
            Block block = event.getClickedBlock();
            ItemStack itemStack = event.getItem();
            if (block != null &&itemStack!=null) {
                if(itemStack.getType().equals(Material.WOLF_SPAWN_EGG)){
                    event.setCancelled(true);

                    Wolf wolf =(Wolf) player.getWorld().spawnEntity(block.getLocation().clone().add(0,1,0),EntityType.WOLF);
                    wolf.setAdult();
                    wolf.setTamed(true);
                    wolf.setOwner(player);
                    itemStack.setAmount(itemStack.getAmount()-1);
                } else if (itemStack.getType().equals(Material.IRON_GOLEM_SPAWN_EGG)) {
                    event.setCancelled(true);
                    itemStack.setAmount(itemStack.getAmount()-1);
                    IronGolem ironGolem =(IronGolem) player.getWorld().spawnEntity(block.getLocation().clone().add(0,1,0),EntityType.IRON_GOLEM);
                    ironGolem.setPlayerCreated(true);

                }
            }
        }
    }
    @EventHandler
    public static void opentrushcan(PlayerSwapHandItemsEvent event){
        Player player = event.getPlayer();
        if(!Zombiedaygame.isstart){
            return;
        }
        if(Teammanager.isPlayerInTeam(player,Teammanager.zombieday_team)&&player.isSneaking()){
            TrashCan.open(player);
            event.setCancelled(true);
        }
    }
    @EventHandler
    public static void oninvclose(InventoryCloseEvent event){
        if(!Zombiedaygame.isstart){
            return;
        }
        Inventory inv = event.getView().getTopInventory();
        if(TrashCan.isTrashCan(inv)){
            inv.clear();
        }
    }
}
