package net.minecraft.block;

import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** A pumpkin with no face. Shears carve it. */
public class BlockWholePumpkin extends Block
{
    public BlockWholePumpkin()
    {
        super(Material.GOURD, MapColor.ADOBE);
        this.setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
    }

    public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, ItemStack heldItem, EnumFacing side, float hitX, float hitY, float hitZ)
    {
        if (heldItem == null || heldItem.getItem() != Items.SHEARS)
        {
            return false;
        }

        if (!worldIn.isRemote)
        {
            EnumFacing face = side.getAxis() == EnumFacing.Axis.Y ? playerIn.getHorizontalFacing().getOpposite() : side;
            worldIn.playSound((EntityPlayer)null, pos, SoundEvents.ENTITY_SHEEP_SHEAR, SoundCategory.BLOCKS, 1.0F, 1.0F);
            worldIn.setBlockState(pos, Blocks.PUMPKIN.getDefaultState().withProperty(BlockHorizontal.FACING, face), 11);
            spawnAsEntity(worldIn, pos.offset(face), new ItemStack(Items.PUMPKIN_SEEDS, 4));
            heldItem.damageItem(1, playerIn);
        }

        return true;
    }
}
