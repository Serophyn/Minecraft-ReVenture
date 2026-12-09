package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class BlockLantern extends Block
{
    public static final PropertyBool HANGING = PropertyBool.create("hanging");
    protected static final AxisAlignedBB STANDING_AABB = new AxisAlignedBB(0.3125D, 0.0D, 0.3125D, 0.6875D, 0.5625D, 0.6875D);
    protected static final AxisAlignedBB HANGING_AABB = new AxisAlignedBB(0.3125D, 0.4375D, 0.3125D, 0.6875D, 1.0D, 0.6875D);

    public BlockLantern()
    {
        super(Material.IRON);
        this.setDefaultState(this.blockState.getBaseState().withProperty(HANGING, Boolean.valueOf(false)));
        this.setHardness(3.5F);
        this.setSoundType(SoundType.METAL);
        this.setLightLevel(1.0F); // a placed lantern is full brightness
        this.setCreativeTab(CreativeTabs.DECORATIONS);
    }

    protected BlockStateContainer createBlockState()
    {
        return new BlockStateContainer(this, new IProperty[] {HANGING});
    }

    public IBlockState getStateFromMeta(int meta)
    {
        return this.getDefaultState().withProperty(HANGING, Boolean.valueOf((meta & 1) != 0));
    }

    public int getMetaFromState(IBlockState state)
    {
        return ((Boolean)state.getValue(HANGING)).booleanValue() ? 1 : 0;
    }

    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos)
    {
        return ((Boolean)state.getValue(HANGING)).booleanValue() ? HANGING_AABB : STANDING_AABB;
    }

    public boolean isOpaqueCube(IBlockState state) { return false; }

    public boolean isFullCube(IBlockState state) { return false; }

    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    private boolean canStandOn(World worldIn, BlockPos pos)
    {
        return worldIn.getBlockState(pos.down()).isFullyOpaque();
    }

    private boolean canHangFrom(World worldIn, BlockPos pos)
    {
        return worldIn.getBlockState(pos.up()).isFullyOpaque();
    }

    public boolean canPlaceBlockAt(World worldIn, BlockPos pos)
    {
        return super.canPlaceBlockAt(worldIn, pos) && (this.canStandOn(worldIn, pos) || this.canHangFrom(worldIn, pos));
    }

    /** Clicking the underside of a block hangs it. Otherwise it stands, and hangs only if there is nothing to stand on. */
    public IBlockState onBlockPlaced(World worldIn, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer)
    {
        boolean canHang = this.canHangFrom(worldIn, pos);
        boolean canStand = this.canStandOn(worldIn, pos);
        boolean hanging = canHang && (facing == EnumFacing.DOWN || !canStand);
        return this.getDefaultState().withProperty(HANGING, Boolean.valueOf(hanging));
    }

    public void func_189540_a(IBlockState state, World worldIn, BlockPos pos, Block blockIn)
    {
        boolean supported = ((Boolean)state.getValue(HANGING)).booleanValue() ? this.canHangFrom(worldIn, pos) : this.canStandOn(worldIn, pos);

        if (!supported)
        {
            this.dropBlockAsItem(worldIn, pos, state, 0);
            worldIn.setBlockToAir(pos);
        }
    }
}