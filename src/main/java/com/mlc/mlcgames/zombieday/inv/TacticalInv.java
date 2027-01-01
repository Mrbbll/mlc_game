package com.mlc.mlcgames.zombieday.inv;

import com.mlc.mlcgames.zombieday.Item;
import com.mlc.mlcgames.zombieday.Zombiedaygame;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;

import java.util.List;

/** 僵尸末日战术道具贩卖机（火防线、减速铁丝网、地雷、燃烧瓶、加固石墙、自动炮台）。 */
public class TacticalInv {
    public static Merchant merchant = Bukkit.createMerchant();

    private static ItemStack emerald(int amount) {
        ItemStack stack = Item.emerald.clone();
        stack.setAmount(Math.max(1, Math.min(64, amount)));
        return stack;
    }

    private static List<ItemStack> cost(int price) {
        if (price <= 64) {
            return List.of(emerald(price));
        }
        return List.of(emerald(64), emerald(price - 64));
    }

    public static void init() {
        MerchantRecipe campfire = new MerchantRecipe(Item.campfire_trap.clone(), 0, 999, false);
        campfire.setIngredients(cost(Zombiedaygame.priceCampfire));

        MerchantRecipe cobweb = new MerchantRecipe(Item.cobweb_trap.clone(), 0, 999, false);
        cobweb.setIngredients(cost(Zombiedaygame.priceCobweb));

        MerchantRecipe mine = new MerchantRecipe(Item.landmine.clone(), 0, 999, false);
        mine.setIngredients(cost(Zombiedaygame.priceLandmine));

        MerchantRecipe molotov = new MerchantRecipe(Item.molotov.clone(), 0, 999, false);
        molotov.setIngredients(cost(Zombiedaygame.priceMolotov));

        ItemStack walls = Item.stone_barricade.clone();
        walls.setAmount(4);
        MerchantRecipe wallRecipe = new MerchantRecipe(walls, 0, 999, false);
        wallRecipe.setIngredients(cost(Zombiedaygame.priceStoneWall));

        MerchantRecipe turret = new MerchantRecipe(Item.turret.clone(), 0, 99, false);
        turret.setIngredients(cost(Zombiedaygame.priceTurret));

        merchant.setRecipes(List.of(campfire, cobweb, mine, molotov, wallRecipe, turret));
    }

    public static void open(Player player) {
        InventoryView inv = MenuType.MERCHANT.builder()
                .merchant(merchant)
                .title(Component.text("战术道具贩卖机"))
                .checkReachable(false)
                .build(player);
        player.openInventory(inv);
    }
}
