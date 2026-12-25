package net.minecraft.block;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Snow logging. Snow layers on stairs and bottom slabs are normal snow blocks that "sink" down to fit
 * the block below. Fences and walls can't have a second block inside them, so they store their own snow layer count.
 * Grass and flowers only draw snow, based on the snow around them.
 */
public class SnowShapes
{
    public static final PropertyInteger SNOW = PropertyInteger.create("snow", 0, 7);

    /** From this many layers, snow on stairs stops following the steps and has a flat top. */
    public static final int FLATTEN_AT = 4;

    /** Top of the snow in one quarter, relative to the snow block's floor. */
    public static double top(double height, int layers)
    {
        return (layers >= FLATTEN_AT ? 0.0D : height) + (double)layers * 0.125D;
    }

    /**
     * For the snow layer at pos: the height of the surface under each quarter of the block, relative to the
     * snow block's floor (0 = normal, -0.5 = half a block lower). Index is x + z * 2. Null if nothing sinks.
     */
    @Nullable
    public static double[] surfaceBelow(IBlockAccess world, BlockPos pos)
    {
        BlockPos down = pos.down();
        IBlockState below = world.getBlockState(down);
        Block block = below.getBlock();

        if (block instanceof BlockStairs)
        {
            double[] heights = new double[4];
            boolean sunk = false;
            List<AxisAlignedBB> boxes = BlockStairs.getCollisionBoxList(below.getActualState(world, down));

            for (int i = 0; i < 4; ++i)
            {
                double x = 0.25D + (double)(i & 1) * 0.5D;
                double z = 0.25D + (double)(i >> 1) * 0.5D;
                double top = 0.0D;

                for (AxisAlignedBB box : boxes)
                {
                    if (x > box.minX && x < box.maxX && z > box.minZ && z < box.maxZ)
                    {
                        top = Math.max(top, box.maxY);
                    }
                }

                heights[i] = top - 1.0D;
                sunk |= heights[i] < 0.0D;
            }

            return sunk ? heights : null;
        }
        else if (block instanceof BlockSlab && !((BlockSlab)block).isDouble() && below.getValue(BlockSlab.HALF) == BlockSlab.EnumBlockHalf.BOTTOM)
        {
            return new double[] { -0.5D, -0.5D, -0.5D, -0.5D};
        }
        else if (block == Blocks.SNOW_LAYER && ((Integer)below.getValue(BlockSnow.LAYERS)).intValue() == 8)
        {
            /* A full pile on stairs is flat, so nothing above it sinks */
            if (world.getBlockState(down.down()).getBlock() instanceof BlockStairs)
            {
                return null;
            }

            /* Snow stacked on a full pile that is itself sunk */
            return surfaceBelow(world, down);
        }
        else
        {
            return null;
        }
    }

    public static boolean canHoldSnow(IBlockState state)
    {
        return state.getBlock() instanceof BlockFence || state.getBlock() instanceof BlockWall;
    }

    /** Snow layers inside a fence or wall, 0 for none or for any other block. */
    public static int layers(IBlockState state)
    {
        return canHoldSnow(state) ? ((Integer)state.getValue(SNOW)).intValue() : 0;
    }

    public static IBlockState snowState(int layers)
    {
        return Blocks.SNOW_LAYER.getDefaultState().withProperty(BlockSnow.LAYERS, Integer.valueOf(layers));
    }

    /** Is the ground under this block something snow can rest on? */
    public static boolean hasSnowGround(IBlockAccess world, BlockPos pos)
    {
        IBlockState below = world.getBlockState(pos.down());
        return below.getMaterial() == Material.LEAVES || below.isOpaqueCube() && below.getMaterial().blocksMovement();
    }

    public static void setLayers(World world, BlockPos pos, IBlockState state, int layers)
    {
        world.setBlockState(pos, state.withProperty(SNOW, Integer.valueOf(layers)), 2);
    }

    private static void setAny(World world, BlockPos pos, IBlockState state, int layers)
    {
        if (canStore(state))
        {
            setStored(world, pos, layers);
        }
        else
        {
            setLayers(world, pos, state, layers);
        }
    }

    /** Adds one layer to the fence or wall at pos, if there is one with room for it. */
    public static boolean addSnow(World world, BlockPos pos)
    {
        IBlockState state = world.getBlockState(pos);

        if ((canHoldSnow(state) || canStore(state)) && layers(world, pos, state) < 7 && hasSnowGround(world, pos))
        {
            int layers = layers(world, pos, state) + 1;

            if (layers > 1 && !world.checkNoEntityCollision(new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + (layers - 1) * 0.125D, pos.getZ() + 1)))
            {
                return false;
            }

            setAny(world, pos, state, layers);
            return true;
        }
        else
        {
            return false;
        }
    }

    /**
     * Which fence or wall a right click with snow should go into: the ground under it, its base, or the snow
     * already inside it. Null if none.
     */
    @Nullable
    public static BlockPos placeTarget(World world, BlockPos pos, EnumFacing facing, float hitY)
    {
        IBlockState state = world.getBlockState(pos);

        if (state.getBlock() instanceof BlockDoublePlant && !canStore(state))
        {
            return pos.down();
        }

        if (canStore(state) && !(state.getBlock() instanceof BlockFenceGate))
        {
            return pos;
        }

        if (canHoldSnow(state) || canStore(state))
        {
            boolean base = facing.getAxis() != EnumFacing.Axis.Y && hitY <= 0.25F;
            boolean onSnow = facing == EnumFacing.UP && layers(world, pos, state) > 0 && hitY <= (float)layers(world, pos, state) * 0.125F + 0.01F;
            return base || onSnow ? pos : null;
        }
        else
        {
            return facing == EnumFacing.UP && (canHoldSnow(world.getBlockState(pos.up())) || canStore(world.getBlockState(pos.up()))) ? pos.up() : null;
        }
    }

    @Nullable
    public static RayTraceResult traceBox(BlockPos pos, Vec3d start, Vec3d end, AxisAlignedBB box)
    {
        RayTraceResult hit = box.calculateIntercept(start.subtract(pos.getX(), pos.getY(), pos.getZ()), end.subtract(pos.getX(), pos.getY(), pos.getZ()));
        return hit == null ? null : new RayTraceResult(hit.hitVec.addVector(pos.getX(), pos.getY(), pos.getZ()), hit.sideHit, pos);
    }

    @Nullable
    public static RayTraceResult nearer(Vec3d start, @Nullable RayTraceResult a, @Nullable RayTraceResult b)
    {
        if (a == null || b == null)
        {
            return a == null ? b : a;
        }

        return a.hitVec.squareDistanceTo(start) <= b.hitVec.squareDistanceTo(start) ? a : b;
    }

    /** Ray trace against the sunk snow layer at pos, if there is one. */
    @Nullable
    public static RayTraceResult traceSunkSnow(World world, BlockPos pos, Vec3d start, Vec3d end)
    {
        IBlockState state = world.getBlockState(pos);

        if (state.getBlock() != Blocks.SNOW_LAYER)
        {
            return null;
        }

        double[] heights = surfaceBelow(world, pos);

        if (heights == null)
        {
            return null;
        }

        int layers = ((Integer)state.getValue(BlockSnow.LAYERS)).intValue();
        RayTraceResult best = null;

        for (int i = 0; i < 4; ++i)
        {
            double x = (double)(i & 1) * 0.5D;
            double z = (double)(i >> 1) * 0.5D;
            best = nearer(start, best, traceBox(pos, start, end, new AxisAlignedBB(x, heights[i], z, x + 0.5D, top(heights[i], layers), z + 0.5D)));
        }

        return best;
    }

    /** Is the player looking at the snow in this fence or wall, rather than the fence or wall itself? */
    public static boolean aimsAtSnow(World world, BlockPos pos, EntityPlayer player)
    {
        IBlockState state = world.getBlockState(pos);
        int layers = layers(world, pos, state);

        if (layers == 0)
        {
            return false;
        }

        Vec3d start = new Vec3d(player.posX, player.posY + (double)player.getEyeHeight(), player.posZ);
        Vec3d look = player.getLook(1.0F);
        Vec3d end = start.addVector(look.xCoord * 6.0D, look.yCoord * 6.0D, look.zCoord * 6.0D);
        RayTraceResult hit = state.collisionRayTrace(world, pos, start, end);
        return hit != null && hit.hitVec.yCoord - (double)pos.getY() <= (double)layers * 0.125D + 0.001D;
    }

    /** Breaks just the snow out of a fence or wall, with the same drops as a snow layer. */
    public static void breakSnow(World world, BlockPos pos, EntityPlayer player)
    {
        IBlockState state = world.getBlockState(pos);
        int layers = layers(world, pos, state);

        if (!world.isRemote && !player.capabilities.isCreativeMode && player.canHarvestBlock(snowState(layers)))
        {
            Block.spawnAsEntity(world, pos, new ItemStack(Items.SNOWBALL, layers + 1));
        }

        setAny(world, pos, state, 0);
    }

    /** Gates and plants have no spare block data, so their snow is stored in the chunk. */
    public static boolean canStore(IBlockState state)
    {
        Block block = state.getBlock();

        if (block instanceof BlockDoublePlant)
        {
            return state.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.LOWER;
        }

        return block instanceof BlockFenceGate || block instanceof BlockTallGrass || block instanceof BlockFlower;
    }

    public static int stored(IBlockAccess world, BlockPos pos)
    {
        if (world instanceof World)
        {
            return ((World)world).getChunkFromBlockCoords(pos).getSnow(pos);
        }

        return world instanceof net.minecraft.world.ChunkCache ? ((net.minecraft.world.ChunkCache)world).getSnow(pos) : 0;
    }

    /** Snow layers inside whatever is at pos, stored either way. */
    public static int layers(IBlockAccess world, BlockPos pos, IBlockState state)
    {
        return canStore(state) ? stored(world, pos) : layers(state);
    }

    public static boolean plantHasSnow(IBlockAccess world, BlockPos pos)
    {
        return stored(world, pos) > 0;
    }

    public static void setStored(World world, BlockPos pos, int layers)
    {
        world.getChunkFromBlockCoords(pos).setSnow(pos, layers);
        IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);

        if (world instanceof net.minecraft.world.WorldServer)
        {
            net.minecraft.server.management.PlayerChunkMapEntry entry = ((net.minecraft.world.WorldServer)world).getPlayerChunkMap().getEntry(pos.getX() >> 4, pos.getZ() >> 4);

            if (entry != null)
            {
                net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
                tag.setInteger("Layers", layers);
                entry.sendPacket(new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 100, tag));
            }
        }
    }

    public static RayTraceResult traceStored(World world, BlockPos pos, Vec3d start, Vec3d end, @Nullable RayTraceResult hit)
    {
        int layers = stored(world, pos);
        return layers == 0 ? hit : nearer(start, hit, traceBox(pos, start, end, new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, (double)layers * 0.125D, 1.0D)));
    }

    public static void addStoredCollision(World world, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> boxes)
    {
        int layers = stored(world, pos);

        if (layers > 1)
        {
            AxisAlignedBB box = new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, (double)(layers - 1) * 0.125D, 1.0D).offset(pos);

            if (entityBox.intersectsWith(box))
            {
                boxes.add(box);
            }
        }
    }

    public static void meltStored(World world, BlockPos pos)
    {
        if (stored(world, pos) > 0 && world.getLightFor(EnumSkyBlock.BLOCK, pos) > 11)
        {
            setStored(world, pos, 0);
        }
    }

    /** Natural snowfall and world generation: snow into fences and walls, and on the ground under trees. */
    public static void snowColumn(World world, BlockPos top)
    {
        if (!world.canSnowAt(top, false))
        {
            return;
        }

        /* Plants don't count towards the surface height, so one may be at the top position itself */
        BlockPos pos = canStore(world.getBlockState(top)) ? top : top.down();
        IBlockState state = world.getBlockState(pos);

        if (canHoldSnow(state) || canStore(state))
        {
            if (layers(world, pos, state) == 0 && world.getLightFor(EnumSkyBlock.BLOCK, pos) < 10)
            {
                addSnow(world, pos);
            }
        }
        else if (state.getMaterial() == Material.LEAVES)
        {
            for (int i = 0; i < 32 && pos.getY() > 1; ++i)
            {
                pos = pos.down();
                state = world.getBlockState(pos);

                if (state.getMaterial() == Material.AIR)
                {
                    if (world.getBlockState(pos.down()).isOpaqueCube() && !isTree(world.getBlockState(pos.down())) && world.canSnowAt(pos, true))
                    {
                        world.setBlockState(pos, Blocks.SNOW_LAYER.getDefaultState(), 2);
                        return;
                    }
                }
                else if (!isTree(state))
                {
                    return;
                }
            }
        }
    }

    private static boolean isTree(IBlockState state)
    {
        return state.getMaterial() == Material.LEAVES || state.getBlock() instanceof BlockLog;
    }
}
