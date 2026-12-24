package net.minecraft.item;

import net.minecraft.block.BlockCampfire;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** A flint and steel that works once. */
public class ItemFireStarter extends Item
{
    public ItemFireStarter()
    {
        this.setCreativeTab(CreativeTabs.TOOLS);
    }

    public EnumActionResult onItemUse(ItemStack stack, EntityPlayer playerIn, World worldIn, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ)
    {
        if (!BlockCampfire.light(worldIn, pos, playerIn))
        {
            pos = pos.offset(facing);

            if (!playerIn.canPlayerEdit(pos, facing, stack) || worldIn.getBlockState(pos).getMaterial() != Material.AIR)
            {
                return EnumActionResult.FAIL;
            }

            worldIn.playSound(playerIn, pos, SoundEvents.ITEM_FLINTANDSTEEL_USE, SoundCategory.BLOCKS, 1.0F, itemRand.nextFloat() * 0.4F + 0.8F);
            worldIn.setBlockState(pos, Blocks.FIRE.getDefaultState(), 11);

            if (worldIn.getBlockState(pos).getBlock() == Blocks.PORTAL)
            {
                playerIn.addStat(net.minecraft.stats.AchievementList.PORTAL);
            }
        }

        if (!playerIn.capabilities.isCreativeMode)
        {
            --stack.stackSize;
        }

        return EnumActionResult.SUCCESS;
    }
}
