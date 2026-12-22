package net.minecraft.world.gen.layer;

import net.minecraft.world.gen.BetaClimate;

/** Beta 1.7.3 biome placement: Beta's temperature/humidity table, mapped onto this mod's biomes. */
public class GenLayerBetaClimate extends GenLayer
{
    private final BetaClimate climate;

    public GenLayerBetaClimate(long baseSeed, long seed)
    {
        super(baseSeed);
        this.climate = new BetaClimate(seed);
    }

    /** Beta's table (tundra, savanna, desert, swampland, taiga, shrubland, forest, plains, seasonal forest, rainforest). */
    private static int biomeFor(double temp, double rain)
    {
        rain *= temp;

        if (temp < 0.1D)
        {
            return 12; // ice desert -> ice plains
        }

        if (rain < 0.2D)
        {
            if (temp < 0.5D)
            {
                return 12; // tundra -> ice plains
            }

            return temp < 0.95D ? 1 : 2; // savanna -> plains, desert
        }

        if (rain > 0.5D && temp < 0.7D)
        {
            return 4; // swampland -> forest
        }

        if (temp < 0.5D)
        {
            return 30; // taiga -> snowy forest
        }

        if (temp < 0.97D)
        {
            return rain < 0.35D ? 50 : 4; // shrubland, forest
        }

        if (rain < 0.45D)
        {
            return 1; // plains
        }

        return rain < 0.9D ? 52 : 51; // seasonal forest, rainforest
    }

    public int[] getInts(int areaX, int areaY, int areaWidth, int areaHeight)
    {
        int[] out = IntCache.getIntCache(areaWidth * areaHeight);
        double[] c = new double[2];

        for (int z = 0; z < areaHeight; ++z)
        {
            for (int x = 0; x < areaWidth; ++x)
            {
                // one cell is 4x4 blocks; sample the middle of it
                this.climate.sample((double)((areaX + x) * 4 + 2), (double)((areaY + z) * 4 + 2), c);
                out[x + z * areaWidth] = biomeFor(c[0], c[1]);
            }
        }

        return out;
    }
}
