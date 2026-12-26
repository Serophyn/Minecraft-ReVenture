package net.minecraft.item;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.world.World;

public class ItemBerryProduct extends ItemFood implements IBerryFood
{
    private final EnumDyeColor color;
    private final boolean second;
    private final float timeMultiplier;
    private final int levelBonus;
    private final boolean returnsJar;

    public ItemBerryProduct(EnumDyeColor color, boolean second, float timeMultiplier, int levelBonus, int hunger, boolean returnsJar)
    {
        super(hunger, 0.3F, false);
        this.color = color;
        this.second = second;
        this.timeMultiplier = timeMultiplier;
        this.levelBonus = levelBonus;
        this.returnsJar = returnsJar;
        this.setAlwaysEdible();
    }
    
    public void applyTo(EntityLivingBase target)
    {
        BerryEffectTable.apply(target, this.color, this.second, this.levelBonus, this.timeMultiplier);
    }

    protected void onFoodEaten(ItemStack stack, World worldIn, EntityPlayer player)
    {
        super.onFoodEaten(stack, worldIn, player);
        BerryEffectTable.startCooldown(player);

        if (!worldIn.isRemote)
        {
            BerryEffectTable.apply(player, this.color, this.second, this.levelBonus, this.timeMultiplier);
        }
    }

    /** Eating a jar of jam gives the empty jar back. */
    public ItemStack onItemUseFinish(ItemStack stack, World worldIn, EntityLivingBase entityLiving)
    {
        ItemStack result = super.onItemUseFinish(stack, worldIn, entityLiving);

        if (this.returnsJar && !worldIn.isRemote && entityLiving instanceof EntityPlayer)
        {
            EntityPlayer player = (EntityPlayer)entityLiving;
            ItemStack jar = new ItemStack(Items.JAR);

            if (!player.inventory.addItemStackToInventory(jar))
            {
                player.dropItem(jar, false);
            }
        }

        return result;
    }
}