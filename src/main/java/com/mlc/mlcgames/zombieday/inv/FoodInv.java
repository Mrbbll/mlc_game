package com.mlc.mlcgames.zombieday.inv;

import com.mlc.mlcgames.zombieday.Item;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;

import java.util.List;

public class FoodInv {
    public static Merchant merchant = Bukkit.createMerchant();

    private static ItemStack emerald(int amount) {
        ItemStack stack = Item.emerald.clone();
        stack.setAmount(amount);
        return stack;
    }

    public static void init() {
        MerchantRecipe merchantRecipe1 = new MerchantRecipe(ItemStack.of(Material.BREAD,16), 0,999,false);
        merchantRecipe1.addIngredient(emerald(8));

        MerchantRecipe merchantRecipe3 = new MerchantRecipe(ItemStack.of(Material.COOKED_CHICKEN,16), 0,999,false);
        merchantRecipe3.addIngredient(emerald(8));

        MerchantRecipe merchantRecipe2 = new MerchantRecipe(ItemStack.of(Material.COOKED_PORKCHOP,16), 0,999,false);
        merchantRecipe2.addIngredient(emerald(16));

        MerchantRecipe merchantRecipe4 = new MerchantRecipe(ItemStack.of(Material.COOKED_BEEF,16), 0,999,false);
        merchantRecipe4.addIngredient(emerald(16));

        MerchantRecipe merchantRecipe5 = new MerchantRecipe(ItemStack.of(Material.GOLDEN_APPLE,1), 0,999,false);
        merchantRecipe5.addIngredient(emerald(20));

        MerchantRecipe merchantRecipe6 = new MerchantRecipe(ItemStack.of(Material.GOLDEN_CARROT,6), 0,999,false);
        merchantRecipe6.addIngredient(emerald(20));

        List<MerchantRecipe> recipes = List.of(merchantRecipe1,merchantRecipe2,merchantRecipe3,merchantRecipe4,merchantRecipe5,merchantRecipe6);
        merchant.setRecipes(recipes);
    }

    public static void open(Player player) {
        InventoryView inv = MenuType.MERCHANT.builder().merchant(merchant).title(Component.text("食物补给贩卖机")).checkReachable(false).build(player);
        player.openInventory(inv);
    }
}
