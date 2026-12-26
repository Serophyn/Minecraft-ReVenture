
package net.minecraft.world.biome;

import net.minecraft.block.BlockCocoa;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import java.util.Random;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.world.gen.feature.WorldGenAbstractTree;
import net.minecraft.world.gen.feature.WorldGenTallGrass;
import net.minecraft.world.gen.feature.WorldGenerator;

/** Beta rainforest: a lush forest with lots of big oaks, ferns, no birch, and a fresh green grass color. */
public class BiomeRainforest extends Biome
{
    public BiomeRainforest(Biome.BiomeProperties properties)
    {
        super(properties);

        this.theBiomeDecorator.setTreesPerChunk(10);
        this.theBiomeDecorator.setGrassPerChunk(6);
        this.theBiomeDecorator.setFlowersPerChunk(0);
    }

    public WorldGenAbstractTree genBigTreeChance(Random rand)
    {
        return rand.nextInt(3) == 0 ? BIG_TREE_FEATURE : TREE_FEATURE;
    }

    public WorldGenerator getRandomWorldGenForGrass(Random rand)
    {
        return new WorldGenTallGrass(rand.nextInt(2) == 0 ? BlockTallGrass.EnumType.FERN : BlockTallGrass.EnumType.GRASS);
    }

    public void decorate(World worldIn, Random rand, BlockPos pos)
    {
        super.decorate(worldIn, rand, pos);

        /* Melon patches, about one chunk in four */
        if (rand.nextInt(4) == 0)
        {
            BlockPos center = worldIn.getHeight(pos.add(rand.nextInt(16) + 8, 0, rand.nextInt(16) + 8));

            for (int i = 0; i < 48; ++i)
            {
                BlockPos spot = center.add(rand.nextInt(6) - rand.nextInt(6), rand.nextInt(3) - rand.nextInt(3), rand.nextInt(6) - rand.nextInt(6));

                if (worldIn.isAirBlock(spot) && worldIn.getBlockState(spot.down()).getBlock() == Blocks.GRASS)
                {
                    worldIn.setBlockState(spot, Blocks.MELON_BLOCK.getDefaultState(), 2);
                }
            }
        }

        /* Cocoa pods on oak and jungle trunks */
        for (int i = 0; i < 40; ++i)
        {
            BlockPos column = pos.add(rand.nextInt(14) + 9, 0, rand.nextInt(14) + 9);

            for (int y = 62; y < 90; ++y)
            {
                BlockPos log = new BlockPos(column.getX(), y, column.getZ());

                if (worldIn.getBlockState(log).getBlock() != Blocks.LOG || rand.nextInt(4) != 0)
                {
                    continue;
                }

                EnumFacing side = EnumFacing.Plane.HORIZONTAL.random(rand);
                IBlockState cocoa = Blocks.COCOA.getDefaultState().withProperty(BlockCocoa.FACING, side.getOpposite()).withProperty(BlockCocoa.AGE, Integer.valueOf(rand.nextInt(3)));

                if (worldIn.isAirBlock(log.offset(side)) && ((BlockCocoa)Blocks.COCOA).canBlockStay(worldIn, log.offset(side), cocoa))
                {
                    worldIn.setBlockState(log.offset(side), cocoa, 2);
                }
            }
        }
    }
}
