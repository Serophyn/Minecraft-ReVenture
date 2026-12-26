package net.minecraft.item.crafting;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.world.OldCombat;
import net.minecraft.world.World;

/** 8 gold blocks around an apple, only while the enchantedAppleRecipe gamerule is on. */
public class RecipeEnchantedApple extends ShapedRecipes
{
    public RecipeEnchantedApple()
    {
        super(3, 3, ingredients(), new ItemStack(Items.GOLDEN_APPLE, 1, 1));
    }

    private static ItemStack[] ingredients()
    {
        ItemStack[] stacks = new ItemStack[9];

        for (int i = 0; i < 9; ++i)
        {
            stacks[i] = i == 4 ? new ItemStack(Items.APPLE) : new ItemStack(Blocks.GOLD_BLOCK);
        }

        return stacks;
    }

    public boolean matches(InventoryCrafting inv, World worldIn)
    {
        return OldCombat.enchantedAppleRecipe(worldIn) && super.matches(inv, worldIn);
    }
}
