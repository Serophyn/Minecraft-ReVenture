package net.minecraft.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

public class ItemBerry extends ItemFood
{
    private final EnumDyeColor color;

    public ItemBerry(EnumDyeColor color)
    {
        super(2, 0.3F, false);
        this.color = color;
        this.setAlwaysEdible(); // can be eaten when your hunger bar is full
    }

    protected void onFoodEaten(ItemStack stack, World worldIn, EntityPlayer player)
    {
        super.onFoodEaten(stack, worldIn, player);
        BerryEffectTable.startCooldown(player);

        if (!worldIn.isRemote)
        {
            BerryEffectTable.apply(player, this.color, false, 0, 1.0F);
        }
    }
}