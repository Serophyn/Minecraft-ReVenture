package net.minecraft.world.gen.layer;

/** Turns the old layer system's oceans into land, so only the continent map decides where the sea is. */
public class GenLayerNoOcean extends GenLayer
{
    public GenLayerNoOcean(long baseSeed, GenLayer parent)
    {
        super(baseSeed);
        this.parent = parent;
    }

    public int[] getInts(int areaX, int areaY, int areaWidth, int areaHeight)
    {
        int[] in = this.parent.getInts(areaX, areaY, areaWidth, areaHeight);
        int[] out = IntCache.getIntCache(areaWidth * areaHeight);

        for (int z = 0; z < areaHeight; ++z)
        {
            for (int x = 0; x < areaWidth; ++x)
            {
                int value = in[x + z * areaWidth];

                if (value == 0 || value == 24)
                {
                    this.initChunkSeed((long)(x + areaX), (long)(z + areaY));
                    value = 1 + this.nextInt(4); // one of the four climate groups
                }

                out[x + z * areaWidth] = value;
            }
        }

        return out;
    }
}
