package net.minecraft.world;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeDesert;
import net.minecraft.world.biome.BiomeMesa;
import net.minecraft.world.biome.BiomeSavanna;

public class StormWeather
{
	
	/** 0 to 1: how exposed a position is to the open sky. Uses the sky light level, so tree cover barely counts but caves and buildings do. */
	/** 0 to 1: how much of the sky is open above you. Checks five columns around you, so a single hole doesn't count as outdoors. */
	public static float getExposure(World world, BlockPos pos)
	{
	    int open = 0;
	    int[][] offsets = {{0, 0}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}};

	    for (int[] offset : offsets)
	    {
	        if (isOpenToSky(world, pos.add(offset[0], 0, offset[1])))
	        {
	            ++open;
	        }
	    }

	    return (float)open / (float)offsets.length;
	}

	/** True if weather could fall onto this column: nothing solid overhead. Glass, wood, stone and doors block it, leaves don't. */
	public static boolean isOpenToSky(World world, BlockPos pos)
	{
	    int top = world.getPrecipitationHeight(pos).getY();

	    for (int y = pos.getY() + 1; y < top; ++y)
	    {
	        IBlockState state = world.getBlockState(new BlockPos(pos.getX(), y, pos.getZ()));
	        Material material = state.getMaterial();

	        if (material.blocksMovement() && material != Material.LEAVES)
	        {
	            return false;
	        }
	    }

	    return true;
	}

	/** Outside, even if there are trees overhead. */
	public static boolean isOutdoors(World world, BlockPos pos)
	{
	    return getExposure(world, pos) >= 0.5F;
	}
    public enum Type
    {
        NONE, BLIZZARD, SANDSTORM
    }

    /** True where snow falls instead of rain: ice biomes, plus anywhere high or cold enough (mountain slopes). */
    public static boolean isCold(World world, BlockPos pos)
    {
        Biome biome = world.getBiomeGenForCoords(pos);
        return biome.isSnowyBiome() || biome.getFloatTemperature(pos) < 0.15F;
    }

    /** Which storm, if any, is raging at this position. Works on both client and server. */
    public static Type getType(World world, BlockPos pos)
    {
        if (world.getThunderStrength(1.0F) <= 0.3F)
        {
            return Type.NONE;
        }

        if (isCold(world, pos))
        {
            return Type.BLIZZARD;
        }

        Biome biome = world.getBiomeGenForCoords(pos);

        if (biome instanceof BiomeDesert || biome instanceof BiomeMesa || biome instanceof BiomeSavanna)
        {
            return Type.SANDSTORM;
        }

        return Type.NONE;
    }
}