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
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class BlockBerryBush extends Block implements IGrowable
{
    public static final PropertyEnum<EnumDyeColor> COLOR = PropertyEnum.create("color", EnumDyeColor.class);
    protected static final AxisAlignedBB BUSH_AABB = new AxisAlignedBB(0.1D, 0.0D, 0.1D, 0.9D, 0.8D, 0.9D);

    /** A bare bush regrows on 1 in this many random ticks. Lower = faster. */
    private static final int REGROW_CHANCE = 30;

    private final boolean hasBerries;

    public BlockBerryBush(boolean hasBerries)
    {
        super(Material.LEAVES);
        this.hasBerries = hasBerries;
        this.setDefaultState(this.blockState.getBaseState().withProperty(COLOR, EnumDyeColor.RED));
        this.setTickRandomly(!hasBerries);
        this.setHardness(0.2F);
        this.setSoundType(SoundType.PLANT);
        this.setCreativeTab(CreativeTabs.DECORATIONS);
    }

    protected BlockStateContainer createBlockState()
    {
        return new BlockStateContainer(this, new IProperty[] {COLOR});
    }

    public IBlockState getStateFromMeta(int meta)
    {
        return this.getDefaultState().withProperty(COLOR, EnumDyeColor.byMetadata(meta));
    }

    public int getMetaFromState(IBlockState state)
    {
        return state.getValue(COLOR).getMetadata();
    }

    public int damageDropped(IBlockState state)
    {
        return this.getMetaFromState(state);
    }

    public void getSubBlocks(Item itemIn, CreativeTabs tab, List<ItemStack> list)
    {
        for (EnumDyeColor color : EnumDyeColor.values())
        {
            list.add(new ItemStack(itemIn, 1, color.getMetadata()));
        }
    }

    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos)
    {
        return BUSH_AABB;
    }

    @Nullable
    public AxisAlignedBB getCollisionBoundingBox(IBlockState blockState, World worldIn, BlockPos pos)
    {
        return NULL_AABB;
    }

    public boolean isOpaqueCube(IBlockState state) { return false; }

    public boolean isFullCube(IBlockState state) { return false; }

    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT_MIPPED; }

    public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, @Nullable ItemStack heldItem, EnumFacing side, float hitX, float hitY, float hitZ)
    {
        if (!this.hasBerries)
        {
            return false;
        }

        if (!worldIn.isRemote)
        {
            EnumDyeColor color = state.getValue(COLOR);
            spawnAsEntity(worldIn, pos, new ItemStack(Items.BERRIES_BY_COLOR[color.getMetadata()], 1 + worldIn.rand.nextInt(3)));
            worldIn.setBlockState(pos, Blocks.BERRY_BUSH_BARE.getDefaultState().withProperty(COLOR, color), 2);
            worldIn.playSound((EntityPlayer)null, pos, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.BLOCKS, 1.0F, 0.8F + worldIn.rand.nextFloat() * 0.4F);
        }

        return true;
    }

    /** Natural regrowth: only the bare bush receives random ticks. */
    public void updateTick(World worldIn, BlockPos pos, IBlockState state, Random rand)
    {
        if (!this.hasBerries && rand.nextInt(REGROW_CHANCE) == 0)
        {
            this.growBerries(worldIn, pos, state);
        }
    }
 // Index = EnumDyeColor metadata: white, orange, magenta, light blue, yellow, lime, pink, gray,
 // silver, cyan, purple, blue, brown, green, red, black
 private static final int[] BERRY_COLORS = {
     0xFFFFFF, 0xFF8A1F, 0xE040D0, 0x4FB5FF,
     0xFFE030, 0x7CE02A, 0xFF7FB5, 0x7A7A7A,
     0xBDBDBD, 0x20C0C8, 0x9B30FF, 0x3060FF,
     0x9A6030, 0x2FA030, 0xFF2A2A, 0x3A3A3A
 };

 public static int getBerryTint(EnumDyeColor color)
 {
     return BERRY_COLORS[color.getMetadata()];
 }
    private void growBerries(World worldIn, BlockPos pos, IBlockState state)
    {
        worldIn.setBlockState(pos, Blocks.BERRY_BUSH.getDefaultState().withProperty(COLOR, state.getValue(COLOR)), 2);
    }

    /* ---- Bonemeal (IGrowable) ---- */

    /** Bonemeal only works (and is only used up) on a bare bush. */
    public boolean canGrow(World worldIn, BlockPos pos, IBlockState state, boolean isClient)
    {
        return !this.hasBerries;
    }

    public boolean canUseBonemeal(World worldIn, Random rand, BlockPos pos, IBlockState state)
    {
        return true; // use rand.nextFloat() < 0.5F for a 50% chance instead
    }

    public void grow(World worldIn, Random rand, BlockPos pos, IBlockState state)
    {
        this.growBerries(worldIn, pos, state);
    }
}