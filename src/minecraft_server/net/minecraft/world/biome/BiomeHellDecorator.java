package net.minecraft.world.biome;

import java.util.Random;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class BiomeHellDecorator extends BiomeDecorator
{
    public void decorate(World worldIn, Random random, Biome biome, BlockPos pos)
    {
        /* The nether skips the usual decorating, so black berries have to be placed from here */
        net.minecraft.world.gen.feature.BerrySpawns.generateNether(worldIn, random, pos);
    }
}
