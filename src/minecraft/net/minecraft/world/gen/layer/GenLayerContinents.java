package net.minecraft.world.gen.layer;

/**
 * Separate continents. The world is split into one region per continent, and the borders between regions are
 * always sea, so two continents never touch. The borders and coasts are bent by noise to look natural.
 */
public class GenLayerContinents extends GenLayer
{
    /** Typical width of a continent in blocks. */
    private static final double SIZE = 10000.0D;
    /** Typical width of the sea between continents. Raising it spreads them out without shrinking them. */
    private static final double OCEAN = 6000.0D;
    private static final double SPACING = SIZE + OCEAN;
    private static final double STRAIT = OCEAN / SPACING * 0.8D;
    /** How ragged the coasts are. */
    private static final double WARP = 0.6D;
    private static final int BEACH_WIDTH = 6;
    /** Mushroom islands: grid size and island radius in blocks. */
    private static final double MUSHROOM_GRID = 2200.0D;
    private static final double MUSHROOM_RADIUS = 140.0D;
    private final long worldNoise;
    /** Slides the map so a continent's center is at 0,0. */
    private double shiftX;
    private double shiftZ;

    public GenLayerContinents(long baseSeed, GenLayer parent, long seed)
    {
        super(baseSeed);
        this.parent = parent;
        this.worldNoise = seed;
        /* Pick the spot deepest inside the home continent and put it at 0,0 */
        double cx = this.centerX(0, 0);
        double cz = this.centerZ(0, 0);
        double best = -100.0D;
        double bestX = cx;
        double bestZ = cz;

        for (int i = -12; i <= 12; ++i)
        {
            for (int j = -12; j <= 12; ++j)
            {
                double x = cx + (double)i * SPACING / 16.0D;
                double z = cz + (double)j * SPACING / 16.0D;
                /* The lowest of five points, so there is solid land all around */
                double depth = this.landAt(x, z);
                depth = Math.min(depth, Math.min(this.landAt(x + 300.0D, z), this.landAt(x - 300.0D, z)));
                depth = Math.min(depth, Math.min(this.landAt(x, z + 300.0D), this.landAt(x, z - 300.0D)));

                if (depth > best)
                {
                    best = depth;
                    bestX = x;
                    bestZ = z;
                }
            }
        }

        this.shiftX = bestX;
        this.shiftZ = bestZ;
    }

    public int[] getInts(int areaX, int areaY, int areaWidth, int areaHeight)
    {
        int[] in = this.parent.getInts(areaX, areaY, areaWidth, areaHeight);
        int[] out = IntCache.getIntCache(areaWidth * areaHeight);
        int margin = BEACH_WIDTH;
        int wide = areaWidth + margin * 2;
        double[] land = new double[wide * (areaHeight + margin * 2)];

        for (int z = 0; z < areaHeight + margin * 2; ++z)
        {
            for (int x = 0; x < wide; ++x)
            {
                land[x + z * wide] = this.land(areaX + x - margin, areaY + z - margin);
            }
        }

        for (int z = 0; z < areaHeight; ++z)
        {
            for (int x = 0; x < areaWidth; ++x)
            {
                int i = x + z * areaWidth;
                int at = x + margin + (z + margin) * wide;
                int value = in[i];

                if (land[at] < 0.0D)
                {
                    int mushroom = land[at] < -0.02D ? this.mushroom(areaX + x, areaY + z) : 0;
                    value = mushroom != 0 ? mushroom : (land[at] < -0.07D ? 24 : 0); // deep ocean, ocean
                }
                else if (land[at - margin] < 0.0D || land[at + margin] < 0.0D || land[at - margin * wide] < 0.0D || land[at + margin * wide] < 0.0D)
                {
                    boolean snowy = value == 12 || value == 30 || value == 31 || value == 13;
                    value = snowy ? 26 : 16; // cold beach, beach
                }
                else if (value == 0 || value == 24 || value == 10 || value == 14 || value == 15)
                {
                    value = 1; // leftover ocean and mushroom biomes don't belong inland
                }

                out[i] = value;
            }
        }

        return out;
    }

    /** Above zero is land. */
    private double land(int cellX, int cellZ)
    {
        return this.landAt((double)cellX * 4.0D + this.shiftX, (double)cellZ * 4.0D + this.shiftZ);
    }

    private double landAt(double x, double z)
    {
        double bentX = (x + this.warp(x, z, 0)) / SPACING;
        double bentZ = (z + this.warp(x, z, 10)) / SPACING;
        int gridX = (int)Math.floor(bentX);
        int gridZ = (int)Math.floor(bentZ);
        double[] distance = new double[25];
        long[] owner = new long[25];
        int closest = 0;
        double coast = -100.0D;

        for (int n = 0; n < 25; ++n)
        {
            int i = gridX + n % 5 - 2;
            int j = gridZ + n / 5 - 2;
            double dx = bentX - this.centerX(i, j) / SPACING;
            double dz = bentZ - this.centerZ(i, j) / SPACING;
            distance[n] = Math.sqrt(dx * dx + dz * dz);
            /* Some sites join a neighbor, which makes big and oddly shaped continents */
            double join = this.value(i, j, 23);
            int ownerX = join < -0.5D ? i + 1 : i;
            int ownerZ = join >= -0.5D && join < -0.15D ? j + 1 : j;
            owner[n] = (long)ownerX << 32 | (long)ownerZ & 4294967295L;

            if (distance[n] < distance[closest])
            {
                closest = n;
            }
        }

        double other = 100.0D;

        for (int n = 0; n < 25; ++n)
        {
            if (owner[n] != owner[closest])
            {
                other = Math.min(other, distance[n]);
                continue;
            }

            int i = gridX + n % 5 - 2;
            int j = gridZ + n / 5 - 2;
            double size = this.value(i, j, 22);
            /* A wide spread of sizes: from islands to very large */
            double radius = (0.55D + size * Math.abs(size) * 0.4D) * SIZE / SPACING;
            coast = Math.max(coast, radius - distance[n]);
        }

        /* Some regions are left as open sea, except the one holding spawn */
        int homeI = gridX + closest % 5 - 2;
        int homeJ = gridZ + closest / 5 - 2;

        if ((homeI != 0 || homeJ != 0) && this.value(homeI, homeJ, 24) < -0.72D)
        {
            return -0.2D;
        }

        return Math.min(other - distance[closest] - STRAIT, coast);
    }

    private double centerX(int i, int j)
    {
        return ((double)i + 0.5D + this.value(i, j, 20) * 0.42D) * SPACING;
    }

    private double centerZ(int i, int j)
    {
        return ((double)j + 0.5D + this.value(i, j, 21) * 0.42D) * SPACING;
    }

    /** Island biome at this cell of open sea, or 0 for none. */
    private int mushroom(int cellX, int cellZ)
    {
        double x = (double)cellX * 4.0D;
        double z = (double)cellZ * 4.0D;
        int i = (int)Math.floor(x / MUSHROOM_GRID);
        int j = (int)Math.floor(z / MUSHROOM_GRID);
        double dx = x - ((double)i + 0.5D + this.value(i, j, 30) * 0.35D) * MUSHROOM_GRID;
        double dz = z - ((double)j + 0.5D + this.value(i, j, 31) * 0.35D) * MUSHROOM_GRID;
        double edge = Math.sqrt(dx * dx + dz * dz) + this.warp(x * 6.0D, z * 6.0D, 40) * 0.05D;

        if (this.value(i, j, 32) < 0.0D || edge > MUSHROOM_RADIUS)
        {
            return 0;
        }

        return edge > MUSHROOM_RADIUS - 16.0D ? 15 : 14; // shore, island
    }

    /** How far a point is pushed sideways, in blocks. */
    private double warp(double x, double z, int channel)
    {
        double px = x / SPACING * 2.5D;
        double pz = z / SPACING * 2.5D;
        double sum = 0.0D;
        double amp = 1.0D;

        for (int octave = 0; octave < 4; ++octave)
        {
            sum += amp * this.noise(px, pz, channel + octave);
            px *= 2.0D;
            pz *= 2.0D;
            amp *= 0.5D;
        }

        return sum / 1.875D * WARP * SPACING;
    }

    private double noise(double x, double z, int channel)
    {
        int x0 = (int)Math.floor(x);
        int z0 = (int)Math.floor(z);
        double fx = x - (double)x0;
        double fz = z - (double)z0;
        fx = fx * fx * (3.0D - 2.0D * fx);
        fz = fz * fz * (3.0D - 2.0D * fz);
        double a = this.value(x0, z0, channel);
        double b = this.value(x0 + 1, z0, channel);
        double c = this.value(x0, z0 + 1, channel);
        double d = this.value(x0 + 1, z0 + 1, channel);
        double top = a + (b - a) * fx;
        return top + (c + (d - c) * fx - top) * fz;
    }

    /** A fixed random number from -1 to 1 for this seed, position and channel. */
    private double value(int x, int z, int channel)
    {
        long h = this.worldNoise + (long)x * 341873128712L + (long)z * 132897987541L + (long)channel * 9871234567L;
        h = (h ^ h >>> 30) * -4658895280553007687L;
        h = (h ^ h >>> 27) * -7723592293110705685L;
        h ^= h >>> 31;
        return (double)(h >>> 11) / (double)(1L << 53) * 2.0D - 1.0D;
    }
}
