package net.minecraft.world.gen.layer;

import java.util.Random;
import net.minecraft.world.gen.NoiseGeneratorSimplex;

/**
 * Beta 1.7.3 style biome placement: temperature and humidity come from large smooth simplex noise (ported from
 * Moderner Beta's BetaClimateSampler) and a fixed temperature/humidity table picks the biome.
 */
public class GenLayerBetaClimate extends GenLayer
{
    private final NoiseGeneratorSimplex[] temp = new NoiseGeneratorSimplex[4];
    private final NoiseGeneratorSimplex[] rain = new NoiseGeneratorSimplex[4];
    private final NoiseGeneratorSimplex[] detail = new NoiseGeneratorSimplex[2];

    public GenLayerBetaClimate(long baseSeed, long seed)
    {
        super(baseSeed);
        Random tr = new Random(seed * 9871L);
        Random rr = new Random(seed * 39811L);
        Random dr = new Random(seed * 543321L);

        for (int i = 0; i < 4; ++i)
        {
            this.temp[i] = new NoiseGeneratorSimplex(tr);
            this.rain[i] = new NoiseGeneratorSimplex(rr);
        }

        for (int i = 0; i < 2; ++i)
        {
            this.detail[i] = new NoiseGeneratorSimplex(dr);
        }
    }

    private static double octaves(NoiseGeneratorSimplex[] noises, double x, double z, double scale, double lacunarity)
    {
        scale /= 1.5D;
        double total = 0.0D;
        double amplitude = 1.0D;
        double frequency = 1.0D;

        for (int i = 0; i < noises.length; ++i)
        {
            total += noises[i].getValue(x * scale * frequency, z * scale * frequency) * (0.55D / amplitude);
            frequency *= lacunarity;
            amplitude *= 0.5D;
        }

        return total;
    }

    /** Beta's climate table, mapped to the biomes the Beta preset allows. */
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
            return rain < 0.35D ? 1 : 4; // shrubland -> plains, forest
        }

        return rain < 0.45D ? 1 : 4; // plains, seasonal forest / rainforest -> forest
    }

    public int[] getInts(int areaX, int areaY, int areaWidth, int areaHeight)
    {
        int[] out = IntCache.getIntCache(areaWidth * areaHeight);

        for (int z = 0; z < areaHeight; ++z)
        {
            for (int x = 0; x < areaWidth; ++x)
            {
                // one cell is 4x4 blocks; sample the middle of it
                double bx = (double)((areaX + x) * 4 + 2);
                double bz = (double)((areaY + z) * 4 + 2);
                double t = octaves(this.temp, bx, bz, 0.025D, 0.25D);
                double r = octaves(this.rain, bx, bz, 0.05D, 1.0D / 3.0D);
                double d = octaves(this.detail, bx, bz, 0.25D, 1.0D / 1.7D) * 1.1D + 0.5D;
                t = (t * 0.15D + 0.7D) * 0.99D + d * 0.01D;
                r = (r * 0.15D + 0.5D) * 0.998D + d * 0.002D;
                t = 1.0D - (1.0D - t) * (1.0D - t);
                t = Math.max(0.0D, Math.min(1.0D, t));
                r = Math.max(0.0D, Math.min(1.0D, r));
                out[x + z * areaWidth] = biomeFor(t, r);
            }
        }

        return out;
    }
}
