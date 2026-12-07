package net.minecraft.item.crafting;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

public class RecipesCopper
{
    public void addRecipes(CraftingManager manager)
    {
        Object ingot = Items.COPPER_INGOT;
        Object stick = Items.STICK;

        manager.addRecipe(new ItemStack(Items.COPPER_PICKAXE), new Object[] {"XXX", " # ", " # ", 'X', ingot, '#', stick});
        manager.addRecipe(new ItemStack(Items.COPPER_AXE), new Object[] {"XX", "X#", " #", 'X', ingot, '#', stick});
        manager.addRecipe(new ItemStack(Items.COPPER_SHOVEL), new Object[] {"X", "#", "#", 'X', ingot, '#', stick});
        manager.addRecipe(new ItemStack(Items.COPPER_HOE), new Object[] {"XX", " #", " #", 'X', ingot, '#', stick});
        manager.addRecipe(new ItemStack(Items.COPPER_SWORD), new Object[] {"X", "X", "#", 'X', ingot, '#', stick});
        manager.addRecipe(new ItemStack(Items.COPPER_HELMET), new Object[] {"XXX", "X X", 'X', ingot});
        manager.addRecipe(new ItemStack(Items.COPPER_CHESTPLATE), new Object[] {"X X", "XXX", "XXX", 'X', ingot});
        manager.addRecipe(new ItemStack(Items.COPPER_LEGGINGS), new Object[] {"XXX", "X X", "X X", 'X', ingot});
        manager.addRecipe(new ItemStack(Items.COPPER_BOOTS), new Object[] {"X X", "X X", 'X', ingot});
    }
}