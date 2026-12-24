package net.minecraft.block;

import java.util.Random;
import javax.annotation.Nullable;

import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** Placed unlit. Flint and steel or a Fire Starter lights it, a shovel puts it out. */
public class BlockCampfire extends Block
{
    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    public static final PropertyBool LIT = PropertyBool.create("lit");
    protected static final AxisAlignedBB CAMPFIRE_AABB = new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.4375D, 1.0D);

    public BlockCampfire()
    {
        super(Material.WOOD, MapColor.WOOD);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(LIT, Boolean.valueOf(false)));
        this.setHardness(2.0F);
        this.setSoundType(SoundType.WOOD);
        this.setCreativeTab(CreativeTabs.DECORATIONS);
    }

    /** Lights an unlit campfire at pos. Returns false if there isn't one. */
    public static boolean light(World worldIn, BlockPos pos, @Nullable EntityPlayer player)
    {
        IBlockState state = worldIn.getBlockState(pos);

        if (!(state.getBlock() instanceof BlockCampfire) || ((Boolean)state.getValue(LIT)).booleanValue())
        {
            return false;
        }

        worldIn.playSound(player, pos, SoundEvents.ITEM_FLINTANDSTEEL_USE, SoundCategory.BLOCKS, 1.0F, worldIn.rand.nextFloat() * 0.4F + 0.8F);
        worldIn.setBlockState(pos, state.withProperty(LIT, Boolean.valueOf(true)), 3);
        return true;
    }

    public int getLightValue(IBlockState state)
    {
        return ((Boolean)state.getValue(LIT)).booleanValue() ? 15 : 0;
    }

    public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, @Nullable ItemStack heldItem, EnumFacing side, float hitX, float hitY, float hitZ)
    {
        if (heldItem != null && heldItem.getItem() instanceof ItemSpade && ((Boolean)state.getValue(LIT)).booleanValue())
        {
            worldIn.playSound(playerIn, pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.5F, 2.0F);
            worldIn.setBlockState(pos, state.withProperty(LIT, Boolean.valueOf(false)), 3);
            heldItem.damageItem(1, playerIn);
            return true;
        }

        return false;
    }

    public void onEntityCollidedWithBlock(World worldIn, BlockPos pos, IBlockState state, Entity entityIn)
    {
        if (((Boolean)state.getValue(LIT)).booleanValue() && entityIn instanceof EntityLivingBase && !entityIn.isImmuneToFire())
        {
            entityIn.attackEntityFrom(DamageSource.inFire, 1.0F);
        }
    }

    public void randomDisplayTick(IBlockState stateIn, World worldIn, BlockPos pos, Random rand)
    {
        if (!((Boolean)stateIn.getValue(LIT)).booleanValue())
        {
            return;
        }

        if (rand.nextInt(10) == 0)
        {
            worldIn.playSound((double)pos.getX() + 0.5D, (double)pos.getY() + 0.5D, (double)pos.getZ() + 0.5D, SoundEvents.BLOCK_FIRE_AMBIENT, SoundCategory.BLOCKS, 0.5F + rand.nextFloat(), rand.nextFloat() * 0.7F + 0.6F, false);
        }

        double x = (double)pos.getX() + 0.25D + rand.nextDouble() * 0.5D;
        double z = (double)pos.getZ() + 0.25D + rand.nextDouble() * 0.5D;
        worldIn.spawnParticle(EnumParticleTypes.SMOKE_LARGE, x, (double)pos.getY() + 0.8D, z, 0.0D, 0.04D, 0.0D, new int[0]);
    }

    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos)
    {
        return CAMPFIRE_AABB;
    }

    public boolean isOpaqueCube(IBlockState state) { return false; }

    public boolean isFullCube(IBlockState state) { return false; }

    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    public boolean canPlaceBlockAt(World worldIn, BlockPos pos)
    {
        return super.canPlaceBlockAt(worldIn, pos) && worldIn.getBlockState(pos.down()).isFullyOpaque();
    }

    public void func_189540_a(IBlockState state, World worldIn, BlockPos pos, Block blockIn)
    {
        if (!worldIn.getBlockState(pos.down()).isFullyOpaque())
        {
            this.dropBlockAsItem(worldIn, pos, state, 0);
            worldIn.setBlockToAir(pos);
        }
    }

    public IBlockState onBlockPlaced(World worldIn, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer)
    {
        return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    protected BlockStateContainer createBlockState()
    {
        return new BlockStateContainer(this, new IProperty[] {FACING, LIT});
    }

    public IBlockState getStateFromMeta(int meta)
    {
        return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)).withProperty(LIT, Boolean.valueOf((meta & 4) != 0));
    }

    public int getMetaFromState(IBlockState state)
    {
        return ((EnumFacing)state.getValue(FACING)).getHorizontalIndex() | (((Boolean)state.getValue(LIT)).booleanValue() ? 4 : 0);
    }
}
