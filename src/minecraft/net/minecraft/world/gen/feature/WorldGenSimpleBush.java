package net.minecraft.world.gen.feature;

import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class WorldGenSimpleBush extends WorldGenerator
{
    public boolean generate(World worldIn, Random rand, BlockPos position)
    {
        for (int i = 0; i < 6; ++i)
        {
            BlockPos pos = position.add(rand.nextInt(5) - rand.nextInt(5), 0, rand.nextInt(5) - rand.nextInt(5));
            pos = worldIn.getHeight(pos);

            if (worldIn.isAirBlock(pos) && Blocks.BUSH.canPlaceBlockAt(worldIn, pos))
            {
                worldIn.setBlockState(pos, Blocks.BUSH.getDefaultState(), 2);
            }
        }

        return true;
    }
}