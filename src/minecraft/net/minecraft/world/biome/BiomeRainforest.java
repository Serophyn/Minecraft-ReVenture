package net.minecraft.world.biome;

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
        this.theBiomeDecorator.treesPerChunk = 10;
        this.theBiomeDecorator.grassPerChunk = 6;
        this.theBiomeDecorator.flowersPerChunk = 0;
    }

    public WorldGenAbstractTree genBigTreeChance(Random rand)
    {
        return rand.nextInt(3) == 0 ? BIG_TREE_FEATURE : TREE_FEATURE; // vanilla: 1 in 10 is a big oak
    }

    public WorldGenerator getRandomWorldGenForGrass(Random rand)
    {
        return new WorldGenTallGrass(rand.nextInt(2) == 0 ? BlockTallGrass.EnumType.FERN : BlockTallGrass.EnumType.GRASS);
    }
}
