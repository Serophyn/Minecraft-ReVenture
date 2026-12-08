package net.minecraft.item.crafting;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;

public class RecipesBerries
{
    public void addRecipes(CraftingManager manager)
    {
        // Jar: five glass panes
        manager.addRecipe(new ItemStack(Items.JAR), new Object[] {"P P", "PPP", 'P', Blocks.GLASS_PANE});

        for (EnumDyeColor c : EnumDyeColor.values())
        {
            int i = c.getMetadata();

            // Berry jam:      S
            //                BBB
            //                 J
            manager.addRecipe(new ItemStack(Items.JAM_BY_COLOR[i]), new Object[] {" S ", "BBB", " J ", 'B', Items.BERRIES_BY_COLOR[i], 'S', Items.SUGAR, 'J', Items.JAR});

            // Raisin jam: the same layout with raisins
            manager.addRecipe(new ItemStack(Items.RAISIN_JAM_BY_COLOR[i]), new Object[] {" S ", "BBB", " J ", 'B', Items.RAISINS_BY_COLOR[i], 'S', Items.SUGAR, 'J', Items.JAR});
        }
    }
}