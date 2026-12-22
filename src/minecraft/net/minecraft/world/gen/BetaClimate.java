package net.minecraft.world.gen;

import java.util.Random;

/**
 * Beta 1.7.3 climate: temperature and humidity from large smooth simplex noise. Ported from Moderner Beta's
 * BetaClimateSampler and shared by the Beta biome layer and the Beta terrain generator.
 */
public class BetaClimate
{
    private final NoiseGeneratorSimplex[] temp = new NoiseGeneratorSimplex[4];
    private final NoiseGeneratorSimplex[] rain = new NoiseGeneratorSimplex[4];
    private final NoiseGeneratorSimplex[] detail = new NoiseGeneratorSimplex[2];

    public BetaClimate(long seed)
    {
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

    /** out[0] = temperature (0..1), out[1] = humidity (0..1), before Beta multiplies them together. */
    public void sample(double bx, double bz, double[] out)
    {
        double t = octaves(this.temp, bx, bz, 0.025D, 0.25D);
        double r = octaves(this.rain, bx, bz, 0.05D, 1.0D / 3.0D);
        double d = octaves(this.detail, bx, bz, 0.25D, 1.0D / 1.7D) * 1.1D + 0.5D;
        t = (t * 0.15D + 0.7D) * 0.99D + d * 0.01D;
        r = (r * 0.15D + 0.5D) * 0.998D + d * 0.002D;
        t = 1.0D - (1.0D - t) * (1.0D - t);
        out[0] = Math.max(0.0D, Math.min(1.0D, t));
        out[1] = Math.max(0.0D, Math.min(1.0D, r));
    }
}
