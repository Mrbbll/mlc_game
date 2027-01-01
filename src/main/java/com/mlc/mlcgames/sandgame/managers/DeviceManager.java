package com.mlc.mlcgames.sandgame.managers;

import com.mlc.mlcgames.Teammanager;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.items.itemmanager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.mlc.mlcgames.Mlcgames.instance;
import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class DeviceManager {

    public enum DeviceType {
        COIN_GENERATOR,
        SAND_GENERATOR,
        TOWER
    }

    public enum UpgradeType {
        SPEED,
        ATTACK,
        ARMOR
    }

    public static class Device {
        public DeviceType type;
        public Team team;
        public int teamId;
        public BlockDisplay blockDisplay;
        public TextDisplay textDisplay;
        public Location location;
        public boolean fast = false;
        public boolean attackUpgraded = false;
        public boolean armored = false;
        public int spawnTimer;
        public int attackCooldown = 0;
        public float rotation = 0;
        public final Map<UpgradeType, BlockDisplay> upgradeMarkers = new EnumMap<>(UpgradeType.class);

        public Device(DeviceType type, Team team, int teamId, BlockDisplay blockDisplay, TextDisplay textDisplay, Location location) {
            this.type = type;
            this.team = team;
            this.teamId = teamId;
            this.blockDisplay = blockDisplay;
            this.textDisplay = textDisplay;
            this.location = location;
            this.spawnTimer = switch (type) {
                case COIN_GENERATOR -> Sandgame.config.coinGenInterval;
                case SAND_GENERATOR -> Sandgame.config.sandGenInterval;
                case TOWER -> 0;
            };
        }

        public void despawn() {
            if (location != null && location.getWorld() != null) {
                itemmanager.ensureChunkLoaded(location);
            }
            if (blockDisplay != null && blockDisplay.isValid()) {
                blockDisplay.remove();
            }
            if (textDisplay != null && textDisplay.isValid()) {
                textDisplay.remove();
            }
            for (BlockDisplay marker : upgradeMarkers.values()) {
                if (marker != null && marker.isValid()) {
                    marker.remove();
                }
            }
            upgradeMarkers.clear();
        }
    }

    public static final List<Device> devices = new ArrayList<>();
    private static final float MAIN_SCALE = 0.88f;
    private static final float UPGRADE_SCALE = 0.36f;
    private static final float ROTATION_STEP = 2.0f;
    private static BukkitRunnable rotationTask;
    private static NamespacedKey deviceEntityKey;

    private static final List<String> LEGACY_MACHINE_LABELS = List.of(
            "红队·金币生成器", "蓝队·金币生成器",
            "红队·沙子生成器", "蓝队·沙子生成器",
            "红队·防御塔", "蓝队·防御塔",
            "下次产出"
    );
    private static final List<String> LEGACY_HOLOGRAM_LABELS = List.of(
            "红队沙库", "蓝队沙库",
            "剩余金沙", "己方踩入交沙", "敌方停留偷沙",
            "中央金沙刷新点", "道具生成点", "绿宝石币刷新点"
    );
    private static final List<Material> LEGACY_MACHINE_MATERIALS = List.of(
            Material.EMERALD_BLOCK, Material.SANDSTONE, Material.OBSIDIAN,
            Material.GOLD_BLOCK, Material.MAGMA_BLOCK, Material.IRON_BLOCK
    );

    public static NamespacedKey deviceEntityKey() {
        if (deviceEntityKey == null) {
            deviceEntityKey = new NamespacedKey(instance, "sandgame_device_entity");
        }
        return deviceEntityKey;
    }

    private static void tagDeviceEntity(Entity entity) {
        entity.getPersistentDataContainer().set(deviceEntityKey(), PersistentDataType.BYTE, (byte) 1);
    }

    public static int countDevicesForTeam(int teamId) {
        int count = 0;
        for (Device d : devices) {
            if (d.teamId == teamId) {
                count++;
            }
        }
        return count;
    }

    public static int countDevicesOfTypeForTeam(int teamId, DeviceType type) {
        int count = 0;
        for (Device d : devices) {
            if (d.teamId == teamId && d.type == type) {
                count++;
            }
        }
        return count;
    }

    public static boolean isInForbiddenZone(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        double radius = Sandgame.config.deviceNoPlaceRadius;
        if (radius <= 0.0) return false;
        Location[] protectedPoints = {
                Sandgame.team_1_loc, Sandgame.team_2_loc,
                Sandgame.team_1_sand_loc, Sandgame.team_2_sand_loc,
                Sandgame.sand_spawn_loc,
                Sandgame.item_spawn_loc_1, Sandgame.item_spawn_loc_2
        };
        for (Location p : protectedPoints) {
            if (p != null && p.getWorld() != null && p.getWorld().equals(loc.getWorld())) {
                if (com.mlc.mlcgames.sandgame.core.SandgameRules.isInForbiddenZone(loc.distance(p), radius)) {
                    return true;
                }
            }
        }
        return false;
    }

    // 放置设备；空间不足/禁放区/达到上限返回 null（并发送提示）
    public static Device placeDevice(DeviceType type, Player owner, Location loc) {
        int teamId = Sandgame.getTeamId(owner);
        if (teamId == 0) {
            return null;
        }
        if (countDevicesForTeam(teamId) >= Sandgame.config.maxDevicesPerTeam) {
            owner.sendMessage(Sandgame.config.prefixed("device_limit",
                    SandgameConfig.unparsed("count", Sandgame.config.maxDevicesPerTeam)));
            return null;
        }
        if (type == DeviceType.SAND_GENERATOR
                && countDevicesOfTypeForTeam(teamId, DeviceType.SAND_GENERATOR) >= Sandgame.config.maxSandGenPerTeam) {
            owner.sendMessage(Sandgame.config.prefixed("sand_gen_limit",
                    SandgameConfig.unparsed("count", Sandgame.config.maxSandGenPerTeam)));
            return null;
        }
        if (isInForbiddenZone(loc)) {
            owner.sendMessage(Sandgame.config.prefixed("device_forbidden_zone",
                    SandgameConfig.unparsed("radius", Sandgame.config.deviceNoPlaceRadius)));
            return null;
        }
        if (loc == null || loc.getWorld() == null || findDeviceNear(loc, 1.4) != null || !loc.getBlock().isPassable()) {
            owner.sendMessage(Sandgame.config.prefixed("device_no_space"));
            return null;
        }
        World world = loc.getWorld();
        Team team = Teammanager.getPlayerTeam(owner);

        BlockDisplay blockDisplay = world.spawn(loc.clone().add(0, 1.6, 0), BlockDisplay.class, e -> {
            e.setBlock(blockDataOf(type));
            applyRotation(e, 0, MAIN_SCALE);
            e.setInterpolationDelay(0);
            e.setInterpolationDuration(1);
            e.setGlowing(true);
            tagDeviceEntity(e);
        });
        TextDisplay textDisplay = world.spawn(loc.clone().add(0, 2.75, 0), TextDisplay.class, e -> {
            e.setBillboard(Display.Billboard.CENTER);
            e.setAlignment(TextDisplay.TextAlignment.CENTER);
            e.setBackgroundColor(Color.fromARGB(110, 15, 15, 20));
            e.setSeeThrough(false);
            tagDeviceEntity(e);
        });

        Device device = new Device(type, team, teamId, blockDisplay, textDisplay, loc.clone());
        updateDeviceLabel(device);
        devices.add(device);
        startRotationTask();

        world.spawnParticle(Particle.CLOUD, loc.clone().add(0, 0.8, 0), 12, 0.35, 0.35, 0.35, 0.02);
        return device;
    }

    // 每秒调用一次（Timer 内）
    public static void tick() {
        for (Device d : new ArrayList<>(devices)) {
            World world = d.location == null ? null : d.location.getWorld();
            if (world == null) continue;
            // 若区块未加载，跳过本轮而非误删内存记录导致机器永久滞留
            if (!world.isChunkLoaded(d.location.getBlockX() >> 4, d.location.getBlockZ() >> 4)) {
                continue;
            }
            if (d.blockDisplay == null || !d.blockDisplay.isValid() || d.textDisplay == null || !d.textDisplay.isValid()) {
                d.despawn();
                devices.remove(d);
                continue;
            }

            switch (d.type) {
                case COIN_GENERATOR -> {
                    d.spawnTimer--;
                    if (d.spawnTimer <= 0) {
                        Item item = world.dropItem(d.location.clone().add(0, 0.6, 0), itemmanager.createEmerald(1));
                        item.setVelocity(new Vector(0, 0.08, 0));
                        item.setGlowing(true);
                        item.customName(miniMessage.deserialize("<b><green>绿宝石币"));
                        item.setCustomNameVisible(true);
                        Sandgame.trackEntity(item);
                        world.spawnParticle(Particle.HAPPY_VILLAGER, d.location.clone().add(0, 1.1, 0), 5, 0.2, 0.2, 0.2, 0.0);
                        d.spawnTimer = d.fast ? Sandgame.config.coinGenFastInterval : Sandgame.config.coinGenInterval;
                    }
                }
                case SAND_GENERATOR -> {
                    d.spawnTimer--;
                    if (d.spawnTimer <= 0) {
                        Item item = world.dropItem(d.location.clone().add(0, 0.6, 0), itemmanager.createSand(1));
                        item.setVelocity(new Vector(0, 0.1, 0));
                        item.setGlowing(true);
                        item.customName(miniMessage.deserialize("<b><#e6c35c>金沙"));
                        item.setCustomNameVisible(true);
                        item.setUnlimitedLifetime(true);
                        Sandgame.trackEntity(item);
                        world.spawnParticle(Particle.TOTEM_OF_UNDYING, d.location.clone().add(0, 1.2, 0), 10, 0.25, 0.25, 0.25, 0.03);
                        world.playSound(d.location, Sound.BLOCK_SAND_PLACE, 0.8f, 1.3f);
                        d.spawnTimer = Sandgame.config.sandGenInterval;
                    }
                }
                case TOWER -> {
                    d.attackCooldown--;
                    if (d.attackCooldown <= 0) {
                        Player target = nearestEnemy(d);
                        if (target != null) {
                            double dmg = d.attackUpgraded ? Sandgame.config.towerUpgradedDamage : Sandgame.config.towerDamage;
                            Sandgame.lastTowerHitByTeam.put(target.getUniqueId(), System.currentTimeMillis());
                            Sandgame.lastTowerTeamId.put(target.getUniqueId(), d.teamId);
                            target.damage(dmg);
                            drawLaser(d, target.getLocation());
                            world.playSound(d.location, Sound.ENTITY_BLAZE_SHOOT, 0.7f, d.attackUpgraded ? 0.8f : 1.3f);
                        }
                        d.attackCooldown = Sandgame.config.towerInterval;
                    }
                }
            }
            updateDeviceLabel(d);
        }
    }

    private static Player nearestEnemy(Device d) {
        double range = Sandgame.config.towerRange;
        Player nearest = null;
        double best = range + 1e-6;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() != GameMode.ADVENTURE) continue;
            if (p.getLocation().getWorld() != d.location.getWorld()) continue;
            if (!isEnemy(d, p)) continue;
            if (p.hasPotionEffect(PotionEffectType.INVISIBILITY)) continue;
            if (Sandgame.isSpawnProtected(p.getUniqueId())) continue;
            double dist = p.getLocation().distance(d.location);
            if (dist <= range && dist < best) {
                best = dist;
                nearest = p;
            }
        }
        return nearest;
    }

    private static boolean isEnemy(Device d, Player p) {
        int playerTeam = Sandgame.getTeamId(p);
        return playerTeam != 0 && d.teamId != 0 && playerTeam != d.teamId;
    }

    private static void drawLaser(Device d, Location to) {
        World world = d.location.getWorld();
        if (world == null) return;
        Location a = d.location.clone().add(0, 1.6, 0);
        Location b = to.clone().add(0, 1.0, 0);
        Vector diff = b.clone().subtract(a).toVector();
        double distance = diff.length();
        if (distance <= 0.01) return;

        Color color = (d.teamId == 1) ? Color.fromRGB(255, 80, 80) : Color.fromRGB(80, 160, 255);
        Particle.DustOptions dust = new Particle.DustOptions(color, d.attackUpgraded ? 1.4f : 1.0f);
        Vector stepVec = diff.normalize().multiply(0.3);
        int steps = (int) Math.ceil(distance / 0.3);
        Location point = a.clone();
        for (int i = 0; i <= steps; i++) {
            world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
            point.add(stepVec);
        }
    }

    private static void applyRotation(BlockDisplay display, float yaw, float scale) {
        float rad = (float) Math.toRadians(yaw);
        float h = scale * 0.5f;
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);
        display.setTransformation(new Transformation(
                new Vector3f(-h * cos - h * sin, -h, h * sin - h * cos),
                new Quaternionf().rotationY(rad),
                new Vector3f(scale, scale, scale),
                new Quaternionf()));
    }

    private static void startRotationTask() {
        if (rotationTask != null && !rotationTask.isCancelled()) {
            return;
        }
        rotationTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (devices.isEmpty()) {
                    cancel();
                    rotationTask = null;
                    return;
                }
                for (Device d : devices) {
                    if (d.blockDisplay == null || !d.blockDisplay.isValid()) continue;
                    d.rotation += ROTATION_STEP;
                    if (d.rotation >= 360f) {
                        d.rotation -= 360f;
                    }
                    applyRotation(d.blockDisplay, d.rotation, MAIN_SCALE);
                    d.upgradeMarkers.entrySet().removeIf(entry -> entry.getValue() == null || !entry.getValue().isValid());
                    for (BlockDisplay marker : d.upgradeMarkers.values()) {
                        applyRotation(marker, -d.rotation * 1.5f, UPGRADE_SCALE);
                    }
                }
            }
        };
        rotationTask.runTaskTimer(instance, 0, 1);
    }

    // 固定按升级类型分配槽位，避免移除护甲标记后发生位置重叠
    private static BlockDisplay spawnUpgradeMarker(Device d, UpgradeType type, Material material) {
        removeUpgradeMarker(d, type);
        double[] offset = switch (type) {
            case SPEED -> new double[]{0.62, 1.9, 0.0};
            case ATTACK -> new double[]{-0.62, 1.9, 0.0};
            case ARMOR -> new double[]{0.0, 1.2, 0.62};
        };
        Location markerLoc = d.location.clone().add(offset[0], offset[1], offset[2]);
        BlockDisplay marker = d.location.getWorld().spawn(markerLoc, BlockDisplay.class, e -> {
            e.setBlock(material.createBlockData());
            applyRotation(e, d.rotation, UPGRADE_SCALE);
            e.setInterpolationDelay(0);
            e.setInterpolationDuration(1);
            tagDeviceEntity(e);
        });
        d.upgradeMarkers.put(type, marker);
        return marker;
    }

    private static void removeUpgradeMarker(Device d, UpgradeType type) {
        BlockDisplay old = d.upgradeMarkers.remove(type);
        if (old != null && old.isValid()) {
            old.remove();
        }
    }

    public static Device findDeviceNear(Location loc, double radius) {
        if (loc == null || loc.getWorld() == null) return null;
        Device nearest = null;
        double best = radius;
        for (Device d : devices) {
            if (d.location.getWorld() != loc.getWorld()) continue;
            double dist = d.location.distance(loc);
            if (dist < best) {
                best = dist;
                nearest = d;
            }
        }
        return nearest;
    }

    public static boolean upgradeDevice(Player player, UpgradeType upgrade) {
        Block targetBlock = player.getTargetBlockExact(6);
        Location target = (targetBlock != null) ? targetBlock.getLocation().add(0.5, 0.5, 0.5) : player.getLocation();
        Device d = findDeviceNear(target, 2.8);
        if (d == null) {
            player.sendMessage(Sandgame.config.prefixed("device_not_found"));
            return false;
        }
        if (d.teamId != Sandgame.getTeamId(player)) {
            player.sendMessage(Sandgame.config.prefixed("device_not_owner"));
            return false;
        }
        switch (upgrade) {
            case SPEED -> {
                if (d.type != DeviceType.COIN_GENERATOR) {
                    player.sendMessage(Sandgame.config.prefixed("device_wrong_type_speed"));
                    return false;
                }
                if (d.fast) {
                    player.sendMessage(Sandgame.config.prefixed("device_already_upgraded"));
                    return false;
                }
                d.fast = true;
                d.spawnTimer = Math.min(d.spawnTimer, Sandgame.config.coinGenFastInterval);
                spawnUpgradeMarker(d, UpgradeType.SPEED, Material.GOLD_BLOCK);
                updateDeviceLabel(d);
                player.sendMessage(Sandgame.config.prefixed("device_upgraded_speed",
                        SandgameConfig.unparsed("seconds", Sandgame.config.coinGenFastInterval)));
                return true;
            }
            case ATTACK -> {
                if (d.type != DeviceType.TOWER) {
                    player.sendMessage(Sandgame.config.prefixed("device_wrong_type_attack"));
                    return false;
                }
                if (d.attackUpgraded) {
                    player.sendMessage(Sandgame.config.prefixed("device_already_upgraded"));
                    return false;
                }
                d.attackUpgraded = true;
                spawnUpgradeMarker(d, UpgradeType.ATTACK, Material.MAGMA_BLOCK);
                updateDeviceLabel(d);
                player.sendMessage(Sandgame.config.prefixed("device_upgraded_attack",
                        SandgameConfig.unparsed("amount", (int) Sandgame.config.towerUpgradedDamage)));
                return true;
            }
            case ARMOR -> {
                if (d.armored) {
                    player.sendMessage(Sandgame.config.prefixed("device_already_upgraded"));
                    return false;
                }
                d.armored = true;
                spawnUpgradeMarker(d, UpgradeType.ARMOR, Material.IRON_BLOCK);
                updateDeviceLabel(d);
                player.sendMessage(Sandgame.config.prefixed("device_upgraded_armor"));
                return true;
            }
        }
        return false;
    }

    public static boolean detonateBomb(Player player, Block clickedBlock) {
        Location center;
        if (clickedBlock != null) {
            center = clickedBlock.getLocation().add(0.5, 0.5, 0.5);
        } else {
            Block target = player.getTargetBlockExact(6);
            if (target == null) {
                player.sendMessage(Sandgame.config.prefixed("bomb_no_target"));
                return false;
            }
            center = target.getLocation().add(0.5, 0.5, 0.5);
        }
        if (center.getWorld() == null) return false;

        int attackerTeam = Sandgame.getTeamId(player);
        double radius = Sandgame.config.bombRadius;

        List<Device> hits = new ArrayList<>();
        for (Device d : devices) {
            if (d.location.getWorld() != center.getWorld()) continue;
            if (!Sandgame.config.bombFriendlyFire && d.teamId == attackerTeam) continue;
            if (d.location.distance(center) <= radius) {
                hits.add(d);
            }
        }

        if (Sandgame.config.bombRequireTarget && hits.isEmpty()) {
            player.sendMessage(Sandgame.config.prefixed("bomb_no_target"));
            return false;
        }

        center.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);
        center.getWorld().spawnParticle(Particle.EXPLOSION, center, 2, 0.4, 0.4, 0.4, 0.0);

        int destroyed = 0;
        int blocked = 0;
        for (Device d : hits) {
            if (d.armored) {
                d.armored = false;
                blocked++;
                removeUpgradeMarker(d, UpgradeType.ARMOR);
                updateDeviceLabel(d);
                d.location.getWorld().playSound(d.location, Sound.ITEM_SHIELD_BREAK, 1.0f, 1.0f);
                d.location.getWorld().spawnParticle(Particle.ITEM_SNOWBALL, d.location.clone().add(0, 1.4, 0), 16, 0.3, 0.3, 0.3, 0.05);
            } else {
                d.despawn();
                devices.remove(d);
                destroyed++;
            }
        }

        if (destroyed > 0) {
            player.sendMessage(Sandgame.config.prefixed("bomb_destroyed",
                    SandgameConfig.unparsed("count", destroyed)));
        }
        if (blocked > 0) {
            player.sendMessage(Sandgame.config.prefixed("bomb_armor_blocked"));
        }
        return true;
    }

    public static void cleanup() {
        if (rotationTask != null) {
            rotationTask.cancel();
            rotationTask = null;
        }
        for (Device d : devices) {
            d.despawn();
        }
        devices.clear();
        removeTaggedDeviceEntities();
        purgeLegacyInArenaWorlds();
    }

    /** 清理已加载区块中带有设备标签的残留实体（含重启/崩服后遗留的设备）。 */
    public static int removeTaggedDeviceEntities() {
        int removed = 0;
        NamespacedKey key = deviceEntityKey();
        for (World world : Sandgame.arenaWorlds()) {
            for (Display display : world.getEntitiesByClass(Display.class)) {
                if (display.getPersistentDataContainer().has(key, PersistentDataType.BYTE)) {
                    display.remove();
                    removed++;
                }
            }
        }
        return removed;
    }

    /** 区块加载时顺手清理此前因未加载或旧版本无标签而遗留的设备/全息实体。 */
    public static int removeTaggedEntitiesInChunk(Chunk chunk) {
        if (chunk == null) return 0;
        int removed = 0;
        NamespacedKey devKey = deviceEntityKey();
        NamespacedKey holoKey = Sandgame.hologramEntityKey();
        List<Location> legacyMachineLocs = new ArrayList<>();
        Entity[] entities = chunk.getEntities();

        for (Entity entity : entities) {
            if (!(entity instanceof Display)) continue;
            var pdc = entity.getPersistentDataContainer();
            if (pdc.has(devKey, PersistentDataType.BYTE) || pdc.has(holoKey, PersistentDataType.BYTE)) {
                entity.remove();
                removed++;
                continue;
            }
            if (entity instanceof TextDisplay text) {
                String plain = PlainTextComponentSerializer.plainText().serialize(text.text());
                boolean isMachine = isLegacyMachineText(plain);
                boolean isHologram = isLegacyHologramText(plain);
                if (isMachine || isHologram) {
                    if (isMachine) {
                        legacyMachineLocs.add(text.getLocation().clone());
                    }
                    text.remove();
                    removed++;
                }
            }
        }
        if (!legacyMachineLocs.isEmpty()) {
            for (Entity entity : entities) {
                if (!(entity instanceof BlockDisplay bd) || !bd.isValid()) continue;
                if (!LEGACY_MACHINE_MATERIALS.contains(bd.getBlock().getMaterial())) continue;
                for (Location ml : legacyMachineLocs) {
                    if (bd.getLocation().distance(ml) <= 3.2) {
                        bd.remove();
                        removed++;
                        break;
                    }
                }
            }
        }
        return removed;
    }

    /** 扫描沙子游戏涉及的所有世界已加载区块，安全清除旧版无标签机器与场地全息（不影响 shop 等无关实体）。 */
    public static int purgeLegacyInArenaWorlds() {
        int removed = 0;
        for (World world : Sandgame.arenaWorlds()) {
            removed += purgeLegacyEntitiesInWorld(world, false);
        }
        return removed;
    }

    private static int purgeLegacyEntitiesInWorld(World world, boolean includeStandaloneCubes) {
        if (world == null) return 0;
        int removed = 0;
        List<Location> machineLocations = new ArrayList<>();
        for (TextDisplay text : world.getEntitiesByClass(TextDisplay.class)) {
            String plain = PlainTextComponentSerializer.plainText().serialize(text.text());
            boolean isMachine = isLegacyMachineText(plain);
            boolean isHologram = isLegacyHologramText(plain);
            if (isMachine || isHologram) {
                if (isMachine) {
                    machineLocations.add(text.getLocation().clone());
                }
                text.remove();
                removed++;
            }
        }
        for (BlockDisplay bd : world.getEntitiesByClass(BlockDisplay.class)) {
            if (!LEGACY_MACHINE_MATERIALS.contains(bd.getBlock().getMaterial())) continue;
            if (isNearAny(bd.getLocation(), machineLocations, 3.2)) {
                bd.remove();
                removed++;
                continue;
            }
            if (includeStandaloneCubes && looksLikeLegacyMachineCube(bd)) {
                bd.remove();
                removed++;
            }
        }
        return removed;
    }

    /**
     * 清理旧版本遗留的无标签机器与全息文字。
     * @param includeStandaloneCubes 是否同时清理已失去文字标签、但材质与缩放完全吻合旧机器的悬浮方块
     */
    public static int purgeLegacyDevicesAndHolograms(Location center, double radius, boolean includeStandaloneCubes) {
        if (center == null || center.getWorld() == null) return 0;
        World world = center.getWorld();
        double r = Math.max(5.0, radius);
        int removed = 0;
        List<Location> machineLocations = new ArrayList<>();

        for (TextDisplay text : world.getEntitiesByClass(TextDisplay.class)) {
            if (text.getLocation().distance(center) > r) continue;
            String plain = PlainTextComponentSerializer.plainText().serialize(text.text());
            boolean isMachine = isLegacyMachineText(plain);
            boolean isHologram = isLegacyHologramText(plain);
            if (isMachine || isHologram) {
                if (isMachine) {
                    machineLocations.add(text.getLocation().clone());
                }
                text.remove();
                removed++;
            }
        }

        for (BlockDisplay bd : world.getEntitiesByClass(BlockDisplay.class)) {
            if (bd.getLocation().distance(center) > r) continue;
            Material mat = bd.getBlock().getMaterial();
            if (!LEGACY_MACHINE_MATERIALS.contains(mat)) continue;

            if (isNearAny(bd.getLocation(), machineLocations, 3.2)) {
                bd.remove();
                removed++;
                continue;
            }
            if (includeStandaloneCubes && looksLikeLegacyMachineCube(bd)) {
                bd.remove();
                removed++;
            }
        }
        return removed;
    }

    private static boolean isLegacyMachineText(String plain) {
        if (plain == null || plain.isEmpty()) return false;
        return LEGACY_MACHINE_LABELS.stream().anyMatch(plain::contains);
    }

    private static boolean isLegacyHologramText(String plain) {
        if (plain == null || plain.isEmpty()) return false;
        return LEGACY_HOLOGRAM_LABELS.stream().anyMatch(plain::contains);
    }

    private static boolean isNearAny(Location target, List<Location> centers, double maxDist) {
        for (Location ml : centers) {
            if (target.getWorld() == ml.getWorld() && target.distance(ml) <= maxDist) {
                return true;
            }
        }
        return false;
    }

    private static boolean looksLikeLegacyMachineCube(BlockDisplay bd) {
        Vector3f scale = bd.getTransformation().getScale();
        boolean looksLikeMain = Math.abs(scale.x - 0.9f) < 0.05f && Math.abs(scale.y - 0.9f) < 0.05f && Math.abs(scale.z - 0.9f) < 0.05f;
        boolean looksLikeUpgrade = Math.abs(scale.x - 0.38f) < 0.05f && Math.abs(scale.y - 0.38f) < 0.05f && Math.abs(scale.z - 0.38f) < 0.05f;
        return looksLikeMain || looksLikeUpgrade;
    }

    private static void updateDeviceLabel(Device d) {
        if (d.textDisplay == null || !d.textDisplay.isValid()) return;
        String teamTag = (d.teamId == 1) ? "<red><b>红队·" : "<blue><b>蓝队·";
        String baseName = switch (d.type) {
            case COIN_GENERATOR -> "金币生成器";
            case SAND_GENERATOR -> "沙子生成器";
            case TOWER -> "防御塔";
        };
        StringBuilder badges = new StringBuilder();
        if (d.fast) badges.append(" <yellow>⚡加速");
        if (d.attackUpgraded) badges.append(" <gold>⚔强攻");
        if (d.armored) badges.append(" <aqua>🛡护甲");

        String status = switch (d.type) {
            case COIN_GENERATOR, SAND_GENERATOR -> "<gray>下次产出：<yellow>" + Math.max(0, d.spawnTimer) + "s";
            case TOWER -> "<gray>伤害 <white>" + (int) (d.attackUpgraded ? Sandgame.config.towerUpgradedDamage : Sandgame.config.towerDamage)
                    + " <dark_gray>| <gray>射程 <white>" + (int) Sandgame.config.towerRange + "m";
        };
        d.textDisplay.text(miniMessage.deserialize(teamTag + baseName + badges + "\n" + status));
    }

    private static BlockData blockDataOf(DeviceType type) {
        return switch (type) {
            case COIN_GENERATOR -> Material.EMERALD_BLOCK.createBlockData();
            case SAND_GENERATOR -> Material.SANDSTONE.createBlockData();
            case TOWER -> Material.OBSIDIAN.createBlockData();
        };
    }

    public static String displayNameOf(DeviceType type) {
        return switch (type) {
            case COIN_GENERATOR -> "金币生成器";
            case SAND_GENERATOR -> "沙子生成器";
            case TOWER -> "防御塔";
        };
    }
}
