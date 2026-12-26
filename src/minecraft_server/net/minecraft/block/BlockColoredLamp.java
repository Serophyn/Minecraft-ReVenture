package net.minecraft.block;

import java.util.List;
import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

public class BlockColoredLamp extends Block
{
    public static final PropertyEnum<EnumDyeColor> COLOR = PropertyEnum.<EnumDyeColor>create("color", EnumDyeColor.class);
    /** RGB light emitted per dye color metadata (0-15 per channel) */
    public static final int[][] RGB = {
        {15, 15, 15},
        {15, 8, 1},
        {15, 2, 13},
        {5, 11, 15},
        {15, 14, 1},
        {7, 15, 1},
        {15, 7, 10},
        {9, 9, 9},
        {13, 13, 13},
        {1, 12, 13},
        {9, 1, 15},
        {1, 3, 15},
        {10, 5, 1},
        {2, 10, 1},
        {15, 1, 1},
        {5, 5, 8}
    };
    private final boolean isOn;

    public BlockColoredLamp(boolean isOn)
    {
        super(Material.REDSTONE_LIGHT);
        this.isOn = isOn;
        this.setDefaultState(this.blockState.getBaseState().withProperty(COLOR, EnumDyeColor.WHITE));

        if (isOn)
        {
            this.setLightLevel(1.0F);
        }
    }

    /** Colored light a state emits on channel RED/GREEN/BLUE, 0 for anything but a lit colored lamp */
    public static int getEmission(IBlockState state, EnumSkyBlock channel)
    {
        Block block = state.getBlock();

        if (block instanceof BlockColoredLamp && ((BlockColoredLamp)block).isOn)
        {
            return RGB[((EnumDyeColor)state.getValue(COLOR)).getMetadata()][channel.ordinal() - EnumSkyBlock.RED.ordinal()];
        }

        return 0;
    }

    public void onBlockAdded(World worldIn, BlockPos pos, IBlockState state)
    {
        if (!worldIn.isRemote)
        {
            if (this.isOn && !worldIn.isBlockPowered(pos))
            {
                worldIn.setBlockState(pos, Blocks.COLOR_REDSTONE_LAMP.getDefaultState().withProperty(COLOR, state.getValue(COLOR)), 2);
            }
            else if (!this.isOn && worldIn.isBlockPowered(pos))
            {
                worldIn.setBlockState(pos, Blocks.LIT_COLOR_REDSTONE_LAMP.getDefaultState().withProperty(COLOR, state.getValue(COLOR)), 2);
            }
        }
    }

    public void func_189540_a(IBlockState p_189540_1_, World p_189540_2_, BlockPos p_189540_3_, Block p_189540_4_)
    {
        if (!p_189540_2_.isRemote)
        {
            if (this.isOn && !p_189540_2_.isBlockPowered(p_189540_3_))
            {
                p_189540_2_.scheduleUpdate(p_189540_3_, this, 4);
            }
            else if (!this.isOn && p_189540_2_.isBlockPowered(p_189540_3_))
            {
                p_189540_2_.setBlockState(p_189540_3_, Blocks.LIT_COLOR_REDSTONE_LAMP.getDefaultState().withProperty(COLOR, p_189540_1_.getValue(COLOR)), 2);
            }
        }
    }

    public void updateTick(World worldIn, BlockPos pos, IBlockState state, Random rand)
    {
        if (!worldIn.isRemote && this.isOn && !worldIn.isBlockPowered(pos))
        {
            worldIn.setBlockState(pos, Blocks.COLOR_REDSTONE_LAMP.getDefaultState().withProperty(COLOR, state.getValue(COLOR)), 2);
        }
    }

    @Nullable
    public Item getItemDropped(IBlockState state, Random rand, int fortune)
    {
        return Item.getItemFromBlock(Blocks.COLOR_REDSTONE_LAMP);
    }

    public int damageDropped(IBlockState state)
    {
        return ((EnumDyeColor)state.getValue(COLOR)).getMetadata();
    }

    public ItemStack getItem(World worldIn, BlockPos pos, IBlockState state)
    {
        return new ItemStack(Blocks.COLOR_REDSTONE_LAMP, 1, ((EnumDyeColor)state.getValue(COLOR)).getMetadata());
    }

    protected ItemStack createStackedBlock(IBlockState state)
    {
        return new ItemStack(Blocks.COLOR_REDSTONE_LAMP, 1, ((EnumDyeColor)state.getValue(COLOR)).getMetadata());
    }

    public void getSubBlocks(Item itemIn, CreativeTabs tab, List<ItemStack> list)
    {
        for (EnumDyeColor color : EnumDyeColor.values())
        {
            list.add(new ItemStack(itemIn, 1, color.getMetadata()));
        }
    }

    public IBlockState getStateFromMeta(int meta)
    {
        return this.getDefaultState().withProperty(COLOR, EnumDyeColor.byMetadata(meta));
    }

    public int getMetaFromState(IBlockState state)
    {
        return ((EnumDyeColor)state.getValue(COLOR)).getMetadata();
    }

    protected BlockStateContainer createBlockState()
    {
        return new BlockStateContainer(this, new IProperty[] {COLOR});
    }
}
