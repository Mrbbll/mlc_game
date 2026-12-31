package com.mlc.mlcgames.utils.item;

import com.mlc.mlcgames.zombieday.Item;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import static com.mlc.mlcgames.Mlcgames.instance;

public class Gun {
    public static NamespacedKey refillcooldown = new NamespacedKey(instance,"refillcooldown");
    public static NamespacedKey refilltime = new NamespacedKey(instance,"refilltime");

    //毫秒为单位
    public static void setRefillcooldown(ItemStack item){
        ItemMeta itemMeta = item.getItemMeta();
        if(itemMeta!=null){

            PersistentDataContainer pdc = itemMeta.getPersistentDataContainer();
            long cooldown = pdc.getOrDefault(refilltime,PersistentDataType.LONG,5000L);

            pdc.set(refillcooldown,PersistentDataType.LONG,cooldown + System.currentTimeMillis());
            item.setItemMeta(itemMeta);
        }
    }

    public static void setRefilltime(ItemStack item,long cooldown){
        ItemMeta itemMeta = item.getItemMeta();
        if(itemMeta!=null){
            itemMeta.getPersistentDataContainer().set(refilltime,PersistentDataType.LONG,cooldown);
            item.setItemMeta(itemMeta);
        }
    }

    public static boolean isinRefillcooldown(ItemStack item){
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta itemMeta = item.getItemMeta();
        if (itemMeta == null) {
            return false;
        }
        PersistentDataContainer pdc = itemMeta.getPersistentDataContainer();
        return pdc.getOrDefault(refillcooldown,PersistentDataType.LONG,0L) > System.currentTimeMillis();
    }

    public static long getRefillCooldownEnd(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return 0L;
        }
        ItemMeta itemMeta = item.getItemMeta();
        if (itemMeta == null) {
            return 0L;
        }
        return itemMeta.getPersistentDataContainer().getOrDefault(refillcooldown, PersistentDataType.LONG, 0L);
    }

    public static long setRefillcooldownAndGetEnd(ItemStack item) {
        if (item == null) {
            return 0L;
        }
        ItemMeta itemMeta = item.getItemMeta();
        if (itemMeta != null) {
            PersistentDataContainer pdc = itemMeta.getPersistentDataContainer();
            long cooldown = pdc.getOrDefault(refilltime, PersistentDataType.LONG, 5000L);
            long endTime = cooldown + System.currentTimeMillis();
            pdc.set(refillcooldown, PersistentDataType.LONG, endTime);
            item.setItemMeta(itemMeta);
            return endTime;
        }
        return 0L;
    }

    public static int getbulletcount(ItemStack gun){
        if (gun == null || !gun.hasItemMeta()) {
            return 0;
        }
        ItemMeta itemMeta = gun.getItemMeta();
        if (itemMeta == null) {
            return 0;
        }
        return itemMeta.getPersistentDataContainer().getOrDefault(Item.bulletcountkey, PersistentDataType.INTEGER, 0);
    }
    public static void setbulletcount(ItemStack gun, int bulletcount){
        if (gun == null) {
            return;
        }
        ItemMeta itemMeta = gun.getItemMeta();
        if(itemMeta!=null){
            itemMeta.getPersistentDataContainer().set(Item.bulletcountkey, PersistentDataType.INTEGER, bulletcount);
            gun.setItemMeta(itemMeta);
        }
    }
    public static void setmaxbulletcount(ItemStack gun, int maxbulletcount){
        if (gun == null) {
            return;
        }
        ItemMeta itemMeta = gun.getItemMeta();
        if (itemMeta != null) {
            itemMeta.getPersistentDataContainer().set(Item.maxbulletcountkey, PersistentDataType.INTEGER, maxbulletcount);
            gun.setItemMeta(itemMeta);
        }
    }
    public static void settypedata(ItemStack gun, String type){
        if (gun == null) {
            return;
        }
        ItemMeta itemMeta = gun.getItemMeta();
        if (itemMeta != null) {
            itemMeta.getPersistentDataContainer().set(Item.itemtype, PersistentDataType.STRING, type);
            gun.setItemMeta(itemMeta);
        }
    }

    public static int getmaxbulletcount(ItemStack gun) {
        if (gun == null || !gun.hasItemMeta()) {
            return 0;
        }
        ItemMeta itemMeta = gun.getItemMeta();
        if (itemMeta == null) {
            return 0;
        }
        return itemMeta.getPersistentDataContainer().getOrDefault(Item.maxbulletcountkey, PersistentDataType.INTEGER, 0);
    }

    public static int getinvbulletcount(Player player,ItemStack gun) {
        int invbulletcount = 0;
        String needbullettype = Gun.getneedbullettype(gun);
        for (ItemStack itemStack : player.getInventory().getContents()) {
            if (itemStack != null && Gun.getbullettype(itemStack).equals(needbullettype)) {
                invbulletcount += itemStack.getAmount();
            }
        }
        return invbulletcount;
    }

    public static String getneedbullettype(ItemStack gun) {
        if (gun == null || !gun.hasItemMeta()) {
            return "normal";
        }
        ItemMeta itemMeta = gun.getItemMeta();
        if (itemMeta == null) {
            return "normal";
        }
        return itemMeta.getPersistentDataContainer().getOrDefault(Item.needbullettypekey, PersistentDataType.STRING, "normal");
    }

    public static String getbullettype(ItemStack gun) {
        if (gun == null || !gun.hasItemMeta()) {
            return "null";
        }
        ItemMeta itemMeta = gun.getItemMeta();
        if (itemMeta == null) {
            return "null";
        }
        return itemMeta.getPersistentDataContainer().getOrDefault(Item.bullettypekey, PersistentDataType.STRING, "null");
    }

    public static void removeinvbullet(Player player,int bulletcount,ItemStack gun){
        if (bulletcount <= 0) {
            return;
        }
        String needbullettype = Gun.getneedbullettype(gun);
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && bulletcount > 0; i++) {
            ItemStack itemStack = contents[i];
            if (itemStack != null && Gun.getbullettype(itemStack).equals(needbullettype)) {
                int amount = itemStack.getAmount();
                if (amount > bulletcount) {
                    itemStack.setAmount(amount - bulletcount);
                    player.getInventory().setItem(i, itemStack);
                    return;
                } else {
                    bulletcount -= amount;
                    player.getInventory().setItem(i, null);
                }
            }
        }
    }

    public static void setneedbullettype(ItemStack gun, String needbullettype) {
        if (gun == null) {
            return;
        }
        ItemMeta itemMeta = gun.getItemMeta();
        if (itemMeta != null) {
            itemMeta.getPersistentDataContainer().set(Item.needbullettypekey, PersistentDataType.STRING, needbullettype);
            gun.setItemMeta(itemMeta);
        }
    }

    public static void setbullettype(ItemStack gun, String bullettype) {
        if (gun == null) {
            return;
        }
        ItemMeta itemMeta = gun.getItemMeta();
        if (itemMeta != null) {
            itemMeta.getPersistentDataContainer().set(Item.bullettypekey, PersistentDataType.STRING, bullettype);
            gun.setItemMeta(itemMeta);
        }
    }
}
