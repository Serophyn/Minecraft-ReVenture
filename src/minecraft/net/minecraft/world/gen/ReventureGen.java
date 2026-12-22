package net.minecraft.world.gen;

import java.util.Random;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkPrimer;

/** Terrain features of the ReVenture generation preset: underground rivers and waterfalls into ponds. */
public class ReventureGen
{
    private final NoiseGeneratorSimplex pathNoise;
    private final NoiseGeneratorSimplex wideNoise;
    private final NoiseGeneratorSimplex bedNoise;
    private final NoiseGeneratorSimplex riverNoise;
    private final NoiseGeneratorSimplex warpA;
    private final NoiseGeneratorSimplex warpB;
    private final NoiseGeneratorSimplex riverNoise2;
    private final NoiseGeneratorSimplex warpC;
    private final NoiseGeneratorSimplex warpD;

    public ReventureGen(long seed)
    {
        this.worldSeed = seed;
        this.pathNoise = new NoiseGeneratorSimplex(new Random(seed * 31L + 17L));
        this.wideNoise = new NoiseGeneratorSimplex(new Random(seed * 131L + 5L));
        this.bedNoise = new NoiseGeneratorSimplex(new Random(seed * 71L + 3L));
        this.riverNoise = new NoiseGeneratorSimplex(new Random(seed * 53L + 11L));
        this.warpA = new NoiseGeneratorSimplex(new Random(seed * 97L + 29L));
        this.warpB = new NoiseGeneratorSimplex(new Random(seed * 193L + 41L));
        this.riverNoise2 = new NoiseGeneratorSimplex(new Random(seed * 337L + 59L));
        this.warpC = new NoiseGeneratorSimplex(new Random(seed * 419L + 71L));
        this.warpD = new NoiseGeneratorSimplex(new Random(seed * 523L + 83L));
    }

    private static int topSolid(ChunkPrimer primer, int x, int z)
    {
        for (int y = 255; y > 0; --y)
        {
            IBlockState s = primer.getBlockState(x, y, z);

            if (s.getBlock() != Blocks.AIR && s.getMaterial() != Material.WATER && s.getMaterial() != Material.ICE)
            {
                return y;
            }
        }

        return 0;
    }

    private static final int WIDE = 48;
    private long worldSeed;

    private static float[] chamfer(boolean[] target)
    {
        float[] d = new float[WIDE * WIDE];

        for (int i = 0; i < d.length; ++i)
        {
            d[i] = target[i] ? 0.0F : 99.0F;
        }

        for (int z = 0; z < WIDE; ++z)
        {
            for (int x = 0; x < WIDE; ++x)
            {
                int i = x + z * WIDE;

                if (x > 0) d[i] = Math.min(d[i], d[i - 1] + 1.0F);

                if (z > 0)
                {
                    d[i] = Math.min(d[i], d[i - WIDE] + 1.0F);
                    if (x > 0) d[i] = Math.min(d[i], d[i - WIDE - 1] + 1.414F);
                    if (x < WIDE - 1) d[i] = Math.min(d[i], d[i - WIDE + 1] + 1.414F);
                }
            }
        }

        for (int z = WIDE - 1; z >= 0; --z)
        {
            for (int x = WIDE - 1; x >= 0; --x)
            {
                int i = x + z * WIDE;

                if (x < WIDE - 1) d[i] = Math.min(d[i], d[i + 1] + 1.0F);

                if (z < WIDE - 1)
                {
                    d[i] = Math.min(d[i], d[i + WIDE] + 1.0F);
                    if (x < WIDE - 1) d[i] = Math.min(d[i], d[i + WIDE + 1] + 1.414F);
                    if (x > 0) d[i] = Math.min(d[i], d[i + WIDE - 1] + 1.414F);
                }
            }
        }

        return d;
    }

    private static long hash64(long a, long b, long salt)
    {
        long h = a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL + salt * 0x165667B19E3779F9L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return h;
    }

    /** One jittered point per grid cell (so they are evenly spaced, never clumped); true if (x,z) is within r2 of it. */
    private boolean gridPoint(int x, int z, int cell, long salt, double chance, int r2)
    {
        int cx = Math.floorDiv(x, cell);
        int cz = Math.floorDiv(z, cell);
        long h = hash64((long)cx, (long)cz, this.worldSeed + salt);

        if ((double)((h >>> 40) & 1023L) / 1023.0D > chance)
        {
            return false;
        }

        int px = cx * cell + 4 + (int)((h & 0xFFFFL) % (long)(cell - 8));
        int pz = cz * cell + 4 + (int)(((h >>> 16) & 0xFFFFL) % (long)(cell - 8));
        int dx = x - px;
        int dz = z - pz;
        return dx * dx + dz * dz <= r2;
    }

    private double jitter(int x, int y, int z)
    {
        long h = hash64((long)x, (long)y * 7919L + (long)z * 104729L, this.worldSeed + 99L);
        return (double)(h & 1023L) / 1023.0D - 0.5D;
    }

    /**
     * Vanilla river biomes become cave rivers. The channel follows the vanilla river layout, so these rivers fork and
     * meander like normal rivers; width, depth and ceiling height vary along the way. The cross-section is rounded
     * (an ellipse with per-block jitter), not a pointed arch, and the banks slope up gradually. Under thick ground it is a
     * tunnel with a rock roof; under low ground it is an open channel. Skylights and ceiling waterfalls appear on
     * a spaced-out grid.
     */
    public void cutRivers(int chunkX, int chunkZ, ChunkPrimer primer, Biome[] wide, int seaLevel)
    {
        boolean[] river = new boolean[WIDE * WIDE];
        boolean[] land = new boolean[WIDE * WIDE];
        boolean any = false;

        for (int i = 0; i < river.length; ++i)
        {
            river[i] = wide[i] == Biomes.RIVER || wide[i] == Biomes.FROZEN_RIVER;
            land[i] = !river[i];
            any |= river[i];
        }

        if (!any)
        {
            return;
        }

        float[] dOut = chamfer(river);
        float[] dIn = chamfer(land);
        IBlockState air = Blocks.AIR.getDefaultState();
        IBlockState water = Blocks.WATER.getDefaultState();
        IBlockState gravel = Blocks.GRAVEL.getDefaultState();
        IBlockState sand = Blocks.SAND.getDefaultState();
        IBlockState fall = Blocks.FLOWING_WATER.getDefaultState().withProperty(BlockLiquid.LEVEL, Integer.valueOf(8));
        IBlockState spring = Blocks.FLOWING_WATER.getDefaultState();
        int waterY = seaLevel - 1;

        for (int x = 0; x < 16; ++x)
        {
            for (int z = 0; z < 16; ++z)
            {
                int i = (x + 16) + (z + 16) * WIDE;
                double sd = river[i] ? (double)dIn[i] : -(double)dOut[i];

                if (sd < -3.0D)
                {
                    continue;
                }

                int wx = chunkX * 16 + x;
                int wz = chunkZ * 16 + z;
                double widen = this.wideNoise.getValue((double)wx * 0.05D, (double)wz * 0.05D) * 1.4D + this.bedNoise.getValue((double)wx * 0.02D + 7.0D, (double)wz * 0.02D) * 0.8D;
                double eff = sd + widen;

                if (eff <= 0.3D)
                {
                    continue;
                }

                int top = topSolid(primer, x, z);

                if (top < waterY - 8)
                {
                    continue;
                }

                double w0 = 3.4D + 1.1D * this.bedNoise.getValue((double)wx * 0.03D, (double)wz * 0.03D + 50.0D);
                double hc = 6.0D + 2.5D * this.pathNoise.getValue((double)wx * 0.025D, (double)wz * 0.025D + 90.0D);
                double depth = 4.3D + 0.8D * this.bedNoise.getValue((double)wx * 0.04D + 20.0D, (double)wz * 0.04D);
                int roof = top - waterY;
                boolean open = roof < 9;
                double hcol = open ? (double)(roof + 3) : Math.min(hc, (double)(roof - 3));
                int lowest = Integer.MAX_VALUE;
                int airTop = Integer.MIN_VALUE;

                for (int y = waterY - 6; y <= waterY + 14; ++y)
                {
                    double v = (double)(y - waterY);
                    double q;

                    if (v > 0.0D)
                    {
                        if (v >= hcol)
                        {
                            continue;
                        }

                        q = v / hcol;
                    }
                    else
                    {
                        q = -v / depth;

                        if (q >= 1.0D)
                        {
                            continue;
                        }
                    }

                    double need = w0 * (1.0D - Math.sqrt(1.0D - q * q));

                    if (eff + this.jitter(wx, y, wz) * 1.4D < need)
                    {
                        continue;
                    }

                    if (y > waterY)
                    {
                        if (y > top)
                        {
                            continue;
                        }

                        primer.setBlockState(x, y, z, air);
                        airTop = Math.max(airTop, y);
                    }
                    else
                    {
                        primer.setBlockState(x, y, z, water);
                    }

                    lowest = Math.min(lowest, y);
                }

                if (lowest != Integer.MAX_VALUE && lowest > 1)
                {
                    IBlockState below = primer.getBlockState(x, lowest - 1, z);

                    if (below.getBlock() != Blocks.AIR && below.getMaterial() != Material.WATER)
                    {
                        primer.setBlockState(x, lowest - 1, z, ((wx + wz) & 3) == 0 ? sand : gravel);
                    }
                }

                if (!open && airTop > waterY && eff > 1.2D)
                {
                    if (this.gridPoint(wx, wz, 22, 11L, 0.7D, 2))
                    {
                        // skylight: a shaft straight up to the surface
                        for (int y = waterY + 1; y <= top; ++y)
                        {
                            primer.setBlockState(x, y, z, air);
                        }
                    }
                    else if (airTop >= waterY + 4 && this.gridPoint(wx, wz, 26, 23L, 0.8D, 0))
                    {
                        // ceiling waterfall: a spring in the roof pouring down into the river
                        if (primer.getBlockState(x, airTop + 1, z).getBlock() != Blocks.AIR)
                        {
                            primer.setBlockState(x, airTop + 1, z, spring);

                            for (int y = airTop; y > waterY; --y)
                            {
                                primer.setBlockState(x, y, z, fall);
                            }
                        }
                    }
                }
            }
        }
    }

    /** Beta had no beach biomes: sand simply sits wherever the ground is near or under sea level. */
    public void betaShores(ChunkPrimer primer, int seaLevel)
    {
        IBlockState sand = Blocks.SAND.getDefaultState();
        IBlockState gravel = Blocks.GRAVEL.getDefaultState();

        for (int x = 0; x < 16; ++x)
        {
            for (int z = 0; z < 16; ++z)
            {
                int top = topSolid(primer, x, z);

                if (top > seaLevel + 1)
                {
                    continue;
                }

                IBlockState fill = top < seaLevel - 6 ? gravel : sand;

                for (int y = top; y > top - 3 && y > 0; --y)
                {
                    IBlockState s = primer.getBlockState(x, y, z);

                    if (s.getBlock() == Blocks.GRASS || s.getBlock() == Blocks.DIRT)
                    {
                        primer.setBlockState(x, y, z, fill);
                    }
                }
            }
        }
    }

    /** Carves winding river tunnels (air over a shallow water bed) into solid stone, away from the surface. */
    public void carveRivers(int chunkX, int chunkZ, ChunkPrimer primer)
    {
        IBlockState air = Blocks.AIR.getDefaultState();
        IBlockState water = Blocks.WATER.getDefaultState();
        IBlockState gravel = Blocks.GRAVEL.getDefaultState();
        IBlockState sand = Blocks.SAND.getDefaultState();

        for (int x = 0; x < 16; ++x)
        {
            for (int z = 0; z < 16; ++z)
            {
                double wx = (double)(chunkX * 16 + x);
                double wz = (double)(chunkZ * 16 + z);
                double v = Math.abs(this.pathNoise.getValue(wx * 0.006D, wz * 0.006D));
                double w = 0.025D + 0.02D * Math.max(0.0D, this.wideNoise.getValue(wx * 0.02D, wz * 0.02D));

                if (v >= w)
                {
                    continue;
                }

                double depth = 1.0D - v / w; // 0 at the bank, 1 mid-river
                int bed = 24 + (int)(this.bedNoise.getValue(wx * 0.01D, wz * 0.01D) * 5.0D);
                int ceiling = bed + 4 + (int)(depth * 2.0D);
                int waterTop = bed + (int)(depth * 2.0D);
                int top = 0;
                boolean ocean = false;

                for (int y = 255; y > 0; --y)
                {
                    IBlockState s = primer.getBlockState(x, y, z);

                    if (s.getBlock() != Blocks.AIR)
                    {
                        top = y;
                        ocean = s.getMaterial() == Material.WATER;
                        break;
                    }
                }

                if (ocean || top < ceiling + 6)
                {
                    continue;
                }

                for (int y = bed; y <= ceiling; ++y)
                {
                    primer.setBlockState(x, y, z, y <= waterTop ? water : air);
                }

                primer.setBlockState(x, bed - 1, z, depth > 0.5D ? gravel : sand);
            }
        }
    }

    /** A spring on a cliff edge: water pours off the edge into a small pond at the bottom. */
    public void waterfalls(World world, Random rand, BlockPos base)
    {
        if (rand.nextInt(3) != 0)
        {
            return;
        }

        for (int attempt = 0; attempt < 12; ++attempt)
        {
            BlockPos top = world.getHeight(base.add(3 + rand.nextInt(10), 0, 3 + rand.nextInt(10))).down();
            EnumFacing dir = EnumFacing.getHorizontal(rand.nextInt(4));
            BlockPos nb = top.offset(dir);
            int ny = world.getHeight(nb).getY() - 1;
            int drop = top.getY() - ny;
            Biome biome = world.getBiomeGenForCoords(top);

            if (drop < 4 || drop > 16 || biome.getTemperature() < 0.15F || biome.getRainfall() <= 0.0F)
            {
                continue;
            }

            Material m = world.getBlockState(top).getMaterial();

            if ((m != Material.GRASS && m != Material.GROUND && m != Material.ROCK) || !world.isAirBlock(nb) || !world.isAirBlock(nb.down()))
            {
                continue;
            }

            world.setBlockState(top, Blocks.FLOWING_WATER.getDefaultState(), 2);
            BlockPos landing = new BlockPos(nb.getX(), ny, nb.getZ());

            for (int dx = -1; dx <= 1; ++dx)
            {
                for (int dz = -1; dz <= 1; ++dz)
                {
                    for (int dy = 0; dy <= 1; ++dy)
                    {
                        BlockPos p = landing.add(dx, -dy, dz);
                        Material pm = world.getBlockState(p).getMaterial();

                        if (pm == Material.GRASS || pm == Material.GROUND || pm == Material.SAND || pm == Material.ROCK)
                        {
                            world.setBlockState(p, Blocks.WATER.getDefaultState(), 2);
                        }
                    }

                    BlockPos above = landing.add(dx, 1, dz);

                    if (world.getBlockState(above).getMaterial() == Material.PLANTS || world.getBlockState(above).getMaterial() == Material.VINE)
                    {
                        world.setBlockToAir(above);
                    }
                }
            }

            return;
        }
    }
}
