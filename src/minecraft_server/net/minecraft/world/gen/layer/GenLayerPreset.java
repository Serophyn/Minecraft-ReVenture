package net.minecraft.world.gen.layer;

/** Remaps biome ids according to the world generation preset. */
public class GenLayerPreset extends GenLayer
{
    private final int[] table;

    public GenLayerPreset(long seed, GenLayer parent, int[] table)
    {
        super(seed);
        this.parent = parent;
        this.table = table;
    }

    public int[] getInts(int areaX, int areaY, int areaWidth, int areaHeight)
    {
        int[] in = this.parent.getInts(areaX, areaY, areaWidth, areaHeight);
        int[] out = IntCache.getIntCache(areaWidth * areaHeight);

        for (int i = 0; i < areaWidth * areaHeight; ++i)
        {
            int id = in[i];
            out[i] = id >= 0 && id < this.table.length ? this.table[id] : id;
        }

        return out;
    }
}
