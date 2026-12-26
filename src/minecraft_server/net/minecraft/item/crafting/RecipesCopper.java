package net.minecraft.item.crafting;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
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
        manager.addShapelessRecipe(new ItemStack(Blocks.GRAVEL), new Object[] {Blocks.STONE});
        Item spyglass = Item.getByNameOrId("spyglass");
        manager.addRecipe(new ItemStack(spyglass), new Object[] {"R", "C", "C", 'R', Blocks.GLASS, 'C', Items.GOLD_INGOT});	
        manager.addRecipe(new ItemStack(Blocks.LANTERN), new Object[] {" C ", "CTC", " C ", 'C', Items.IRON_INGOT, 'T', Blocks.TORCH});
        manager.addRecipe(new ItemStack(Items.SLINGSHOT), new Object[] {"S#S", " S ", " S ", 'S', Items.STICK, '#', Items.STRING});
    }
}