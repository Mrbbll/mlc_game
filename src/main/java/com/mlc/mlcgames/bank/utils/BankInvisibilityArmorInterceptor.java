package com.mlc.mlcgames.bank.utils;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 抢银行隐身药水全隐藏盔甲拦截器（基于 PacketEvents 协议层）。
 * 仅在视觉上向其他玩家隐藏隐身者的头盔/胸甲/护腿/靴子，不脱除真实装备，不影响护甲防御值。
 */
public final class BankInvisibilityArmorInterceptor extends PacketListenerAbstract {

    private static final BankInvisibilityArmorInterceptor INSTANCE = new BankInvisibilityArmorInterceptor();
    private static volatile boolean registered = false;

    private static final Map<org.bukkit.inventory.EquipmentSlot, org.bukkit.inventory.ItemStack> EMPTY_ARMOR = Map.of(
            org.bukkit.inventory.EquipmentSlot.HEAD, new org.bukkit.inventory.ItemStack(Material.AIR),
            org.bukkit.inventory.EquipmentSlot.CHEST, new org.bukkit.inventory.ItemStack(Material.AIR),
            org.bukkit.inventory.EquipmentSlot.LEGS, new org.bukkit.inventory.ItemStack(Material.AIR),
            org.bukkit.inventory.EquipmentSlot.FEET, new org.bukkit.inventory.ItemStack(Material.AIR)
    );

    // 线程安全：entityId -> playerUuid，供 Netty 线程零锁读取
    private final Map<Integer, UUID> hiddenArmorEntities = new ConcurrentHashMap<>();

    private BankInvisibilityArmorInterceptor() {
        super(PacketListenerPriority.NORMAL);
    }

    public static BankInvisibilityArmorInterceptor getInstance() {
        return INSTANCE;
    }

    public static void register() {
        if (!registered) {
            PacketEvents.getAPI().getEventManager().registerListener(INSTANCE);
            registered = true;
        }
    }

    public void hideArmor(Player target) {
        if (target == null || !target.isOnline()) {
            return;
        }
        hiddenArmorEntities.put(target.getEntityId(), target.getUniqueId());
        for (Player viewer : target.getWorld().getPlayers()) {
            if (!viewer.equals(target)) {
                viewer.sendEquipmentChange(target, EMPTY_ARMOR);
            }
        }
    }

    public void showArmor(Player target) {
        if (target == null) {
            return;
        }
        UUID removed = hiddenArmorEntities.remove(target.getEntityId());
        if (removed == null || !target.isOnline()) {
            return;
        }
        Map<org.bukkit.inventory.EquipmentSlot, org.bukkit.inventory.ItemStack> realArmor = buildRealArmorMap(target);
        for (Player viewer : target.getWorld().getPlayers()) {
            if (!viewer.equals(target)) {
                viewer.sendEquipmentChange(target, realArmor);
            }
        }
    }

    public void clearAll() {
        List<UUID> uuids = new ArrayList<>(hiddenArmorEntities.values());
        hiddenArmorEntities.clear();
        for (UUID uuid : uuids) {
            Player target = Bukkit.getPlayer(uuid);
            if (target == null || !target.isOnline()) {
                continue;
            }
            Map<org.bukkit.inventory.EquipmentSlot, org.bukkit.inventory.ItemStack> realArmor = buildRealArmorMap(target);
            for (Player viewer : target.getWorld().getPlayers()) {
                if (!viewer.equals(target)) {
                    viewer.sendEquipmentChange(target, realArmor);
                }
            }
        }
    }

    private Map<org.bukkit.inventory.EquipmentSlot, org.bukkit.inventory.ItemStack> buildRealArmorMap(Player player) {
        Map<org.bukkit.inventory.EquipmentSlot, org.bukkit.inventory.ItemStack> map = new EnumMap<>(org.bukkit.inventory.EquipmentSlot.class);
        map.put(org.bukkit.inventory.EquipmentSlot.HEAD, nonNull(player.getInventory().getHelmet()));
        map.put(org.bukkit.inventory.EquipmentSlot.CHEST, nonNull(player.getInventory().getChestplate()));
        map.put(org.bukkit.inventory.EquipmentSlot.LEGS, nonNull(player.getInventory().getLeggings()));
        map.put(org.bukkit.inventory.EquipmentSlot.FEET, nonNull(player.getInventory().getBoots()));
        return map;
    }

    private org.bukkit.inventory.ItemStack nonNull(org.bukkit.inventory.ItemStack stack) {
        return stack == null ? new org.bukkit.inventory.ItemStack(Material.AIR) : stack;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (hiddenArmorEntities.isEmpty()) {
            return;
        }
        if (event.getPacketType() != PacketType.Play.Server.ENTITY_EQUIPMENT) {
            return;
        }
        WrapperPlayServerEntityEquipment wrapper = new WrapperPlayServerEntityEquipment(event);
        UUID targetUuid = hiddenArmorEntities.get(wrapper.getEntityId());
        if (targetUuid == null) {
            return;
        }
        // 不隐藏玩家自己视角里的盔甲
        if (event.getUser() != null && targetUuid.equals(event.getUser().getUUID())) {
            return;
        }

        List<Equipment> list = wrapper.getEquipment();
        if (list == null || list.isEmpty()) {
            return;
        }
        boolean modified = false;
        List<Equipment> updated = new ArrayList<>(list.size());
        for (Equipment eq : list) {
            if (isArmorSlot(eq.getSlot())) {
                updated.add(new Equipment(eq.getSlot(), ItemStack.EMPTY));
                modified = true;
            } else {
                updated.add(eq);
            }
        }
        if (modified) {
            wrapper.setEquipment(updated);
            event.markForReEncode(true);
        }
    }

    private boolean isArmorSlot(EquipmentSlot slot) {
        return slot == EquipmentSlot.HELMET
                || slot == EquipmentSlot.CHEST_PLATE
                || slot == EquipmentSlot.LEGGINGS
                || slot == EquipmentSlot.BOOTS;
    }
}
