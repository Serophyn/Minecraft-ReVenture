package net.minecraft.world.gen.feature;

import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBerryBush;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class WorldGenBerryBush extends WorldGenerator
{
    private static final int SPREAD = 4; // patch radius in blocks

    private final EnumDyeColor color;
    private final int attempts;          // bushes tried per patch

    public WorldGenBerryBush(EnumDyeColor color, int attempts)
    {
        this.color = color;
        this.attempts = attempts;
    }

    public boolean generate(World worldIn, Random rand, BlockPos position)
    {
        IBlockState state = Blocks.BERRY_BUSH.getDefaultState().withProperty(BlockBerryBush.COLOR, this.color);
        int placed = 0;

        for (int i = 0; i < this.attempts; ++i)
        {
            BlockPos top = worldIn.getHeight(position.add(rand.nextInt(SPREAD) - rand.nextInt(SPREAD), 0, rand.nextInt(SPREAD) - rand.nextInt(SPREAD)));

            // walk down through tree canopies and snow to find the ground
            for (int dy = 0; dy < 24; ++dy)
            {
                BlockPos pos = top.down(dy);

                if (canGrowAt(worldIn, pos))
                {
                    worldIn.setBlockState(pos, state, 2);
                    ++placed;
                    break;
                }
            }
        }

        return placed > 0;
    }

    private static boolean canGrowAt(World world, BlockPos pos)
    {
        Block here = world.getBlockState(pos).getBlock();

        if (!world.isAirBlock(pos) && here != Blocks.SNOW_LAYER)
        {
            return false;
        }

        Block ground = world.getBlockState(pos.down()).getBlock();
        return ground == Blocks.GRASS || ground == Blocks.DIRT || ground == Blocks.SAND
            || ground == Blocks.HARDENED_CLAY || ground == Blocks.STAINED_HARDENED_CLAY;
    }
}