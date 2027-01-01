package com.mlc.mlcgames.zombieday.inv;

import com.mlc.mlcgames.zombieday.Item;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;

import static com.mlc.mlcgames.Mlcgames.miniMessage;

public class BulletInv {
    public static Merchant merchant = Bukkit.createMerchant();
    private static final ItemStack instancedamagearrow;
    private static final ItemStack piercingcrossbow;
    private static final ItemStack mutishotcrossbow;
    private static final ItemStack quickcrossbow;

    static {
        quickcrossbow = ItemStack.of(Material.CROSSBOW);
        ItemMeta itemMeta = quickcrossbow.getItemMeta();
        itemMeta.addEnchant(Enchantment.QUICK_CHARGE,5,true);
        itemMeta.setUnbreakable(true);
        itemMeta.displayName(miniMessage.deserialize("<!i>快速弩"));
        quickcrossbow.setItemMeta(itemMeta);

        piercingcrossbow = ItemStack.of(Material.CROSSBOW);
        ItemMeta itemMeta1 = piercingcrossbow.getItemMeta();
        itemMeta1.addEnchant(Enchantment.PIERCING,5,true);
        itemMeta1.setUnbreakable(true);
        itemMeta1.displayName(miniMessage.deserialize("<!i>穿透弩"));
        piercingcrossbow.setItemMeta(itemMeta1);


        instancedamagearrow = ItemStack.of(Material.TIPPED_ARROW);
        ItemMeta instancedamagearrowMeta = instancedamagearrow.getItemMeta();
        instancedamagearrowMeta.displayName(miniMessage.deserialize("<!i>僵尸特效箭"));
        PotionMeta potionMeta = (PotionMeta) instancedamagearrowMeta;
        potionMeta.addCustomEffect(new PotionEffect(PotionEffectType.INSTANT_HEALTH,1,1,true,false),true);
        instancedamagearrow.setItemMeta(instancedamagearrowMeta);
        instancedamagearrow.setAmount(8);

        mutishotcrossbow = ItemStack.of(Material.CROSSBOW);
        ItemMeta itemMeta2 = mutishotcrossbow.getItemMeta();
        itemMeta2.addEnchant(Enchantment.MULTISHOT,3,true);
        itemMeta2.setUnbreakable(true);
        itemMeta2.displayName(miniMessage.deserialize("<!i>多重射击弩"));
        mutishotcrossbow.setItemMeta(itemMeta2);
    }

    private static ItemStack emerald(int amount) {
        ItemStack stack = Item.emerald.clone();
        stack.setAmount(amount);
        return stack;
    }

    private static List<ItemStack> costIngredients(int price) {
        if (price <= 64) {
            return List.of(emerald(Math.max(1, price)));
        }
        int second = Math.min(64, price - 64);
        return List.of(emerald(64), emerald(second));
    }

    public static void init(){
        MerchantRecipe merchantRecipe1 = new MerchantRecipe(Item.handgun,0, 2,false);
        merchantRecipe1.setIngredients(List.of(emerald(64), emerald(64)));

        MerchantRecipe merchantRecipe2 = new MerchantRecipe(Item.rifle,0, 2,false);
        merchantRecipe2.setIngredients(List.of(emerald(64), emerald(64)));

        MerchantRecipe merchantRecipe3 = new MerchantRecipe(Item.shotgun,0, 2,false);
        merchantRecipe3.setIngredients(List.of(emerald(64), emerald(64)));

        MerchantRecipe merchantRecipe4 = new MerchantRecipe(Item.submachine_gun,0, 2,false);
        merchantRecipe4.setIngredients(List.of(emerald(64), emerald(64)));

        MerchantRecipe merchantRecipe5 = new MerchantRecipe(Item.grenade,0, 2,false);
        merchantRecipe5.setIngredients(List.of(emerald(64)));

        ItemStack bullet = Item.bullet.clone();
        bullet.setAmount(32);
        MerchantRecipe merchantRecipe6 = new MerchantRecipe(bullet,0, 99999,false);
        merchantRecipe6.setIngredients(List.of(emerald(32)));

        MerchantRecipe merchantRecipe7 = new MerchantRecipe(Item.arrow,0, 99999,false);
        merchantRecipe7.setIngredients(List.of(emerald(8)));

        MerchantRecipe merchantRecipe8 = new MerchantRecipe(quickcrossbow,0, 2,false);
        merchantRecipe8.setIngredients(List.of(emerald(64)));

        MerchantRecipe merchantRecipe9 = new MerchantRecipe(piercingcrossbow,0, 2,false);
        merchantRecipe9.setIngredients(List.of(emerald(64), emerald(64)));

        MerchantRecipe merchantRecipe10 = new MerchantRecipe(mutishotcrossbow,0, 2,false);
        merchantRecipe10.setIngredients(List.of(emerald(64)));

        MerchantRecipe merchantRecipe11 = new MerchantRecipe(instancedamagearrow,0, 99999,false);
        merchantRecipe11.setIngredients(List.of(emerald(16)));

        MerchantRecipe merchantRecipe12 = new MerchantRecipe(Item.howitzer.clone(),0, 999,false);
        merchantRecipe12.setIngredients(List.of(emerald(16)));

        MerchantRecipe merchantRecipe13 = new MerchantRecipe(Item.bazooka.clone(),0, 999,false);
        merchantRecipe13.setIngredients(List.of(emerald(64), emerald(64)));

        MerchantRecipe campfireRecipe = new MerchantRecipe(Item.campfire_trap.clone(), 0, 999, false);
        campfireRecipe.setIngredients(costIngredients(Zombiedaygame.priceCampfire));

        MerchantRecipe cobwebRecipe = new MerchantRecipe(Item.cobweb_trap.clone(), 0, 999, false);
        cobwebRecipe.setIngredients(costIngredients(Zombiedaygame.priceCobweb));

        MerchantRecipe mineRecipe = new MerchantRecipe(Item.landmine.clone(), 0, 999, false);
        mineRecipe.setIngredients(costIngredients(Zombiedaygame.priceLandmine));

        MerchantRecipe molotovRecipe = new MerchantRecipe(Item.molotov.clone(), 0, 999, false);
        molotovRecipe.setIngredients(costIngredients(Zombiedaygame.priceMolotov));

        ItemStack walls = Item.stone_barricade.clone();
        walls.setAmount(4);
        MerchantRecipe wallRecipe = new MerchantRecipe(walls, 0, 999, false);
        wallRecipe.setIngredients(costIngredients(Zombiedaygame.priceStoneWall));

        MerchantRecipe turretRecipe = new MerchantRecipe(Item.turret.clone(), 0, 99, false);
        turretRecipe.setIngredients(costIngredients(Zombiedaygame.priceTurret));

        merchant.setRecipes(List.of(merchantRecipe1,merchantRecipe2,merchantRecipe3,
                merchantRecipe4,merchantRecipe5,merchantRecipe6,merchantRecipe7,
                merchantRecipe8,merchantRecipe9,merchantRecipe10,merchantRecipe11,merchantRecipe12,merchantRecipe13,
                campfireRecipe, cobwebRecipe, mineRecipe, molotovRecipe, wallRecipe, turretRecipe));

    }
    public static void open(Player player) {
        InventoryView inv = MenuType.MERCHANT.builder().merchant(merchant).title(Component.text("枪械弹药贩卖机")).checkReachable(false).build(player);
        player.openInventory(inv);
    }

}
