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
        this.wideNoise = new NoiseGeneratorSimplex(new Random(seed * 131L + 50000L));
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

    private static double clamp01(double v)
    {
        return v < 0.0D ? 0.0D : (v > 1.0D ? 1.0D : v);
    }

    private static double smoothstep(double edge0, double edge1, double x)
    {
        if (edge1 == edge0)
        {
            return x >= edge1 ? 1.0D : 0.0D;
        }

        double t = clamp01((x - edge0) / (edge1 - edge0));
        return t * t * (3.0D - 2.0D * t);
    }

    private static float[] smoothField(float[] src)
    {
        float[] cur = src;

        for (int pass = 0; pass < 3; ++pass)
        {
            float[] dst = new float[WIDE * WIDE];

            for (int z = 0; z < WIDE; ++z)
            {
                int z0 = Math.max(0, z - 1);
                int z1 = Math.min(WIDE - 1, z + 1);

                for (int x = 0; x < WIDE; ++x)
                {
                    int x0 = Math.max(0, x - 1);
                    int x1 = Math.min(WIDE - 1, x + 1);

                    double sum = cur[x + z * WIDE] * 4.0D
                            + cur[x0 + z * WIDE] * 2.0D
                            + cur[x1 + z * WIDE] * 2.0D
                            + cur[x + z0 * WIDE] * 2.0D
                            + cur[x + z1 * WIDE] * 2.0D
                            + cur[x0 + z0 * WIDE]
                            + cur[x1 + z0 * WIDE]
                            + cur[x0 + z1 * WIDE]
                            + cur[x1 + z1 * WIDE];
                    dst[x + z * WIDE] = (float)(sum / 16.0D);
                }
            }

            cur = dst;
        }

        return cur;
    }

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

        return smoothField(d);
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

    private boolean isSafeSkylightSpot(ChunkPrimer primer, int x, int z, int top, int waterY)
    {
        if (top - waterY < 14)
        {
            return false;
        }

        int minNeighborTop = top;
        int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

        for (int[] o : offsets)
        {
            int nx = x + o[0];
            int nz = z + o[1];

            if (nx < 0 || nx >= 16 || nz < 0 || nz >= 16)
            {
                return false;
            }

            int nTop = topSolid(primer, nx, nz);

            if (nTop < waterY + 10)
            {
                return false;
            }

            if (nTop < minNeighborTop)
            {
                minNeighborTop = nTop;
            }
        }

        return (top - minNeighborTop) <= 4;
    }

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
        IBlockState fall = Blocks.FLOWING_WATER.getDefaultState().withProperty(BlockLiquid.LEVEL, Integer.valueOf(8));
        IBlockState spring = Blocks.FLOWING_WATER.getDefaultState();
        int waterY = seaLevel - 1;

        int[][] topCache = new int[16][16];

        for (int x = 0; x < 16; ++x)
        {
            for (int z = 0; z < 16; ++z)
            {
                topCache[x][z] = topSolid(primer, x, z);
            }
        }

        int chunkHighCount = 0;
        int chunkMaxRoof = 0;

        for (int x = 0; x < 16; x += 2)
        {
            for (int z = 0; z < 16; z += 2)
            {
                int r = topCache[x][z] - waterY;

                if (r > chunkMaxRoof)
                {
                    chunkMaxRoof = r;
                }

                if (r >= 18)
                {
                    ++chunkHighCount;
                }
            }
        }

        double bigMountainFactor = smoothstep(18.0D, 42.0D, (double)chunkMaxRoof) * smoothstep(10.0D, 36.0D, (double)chunkHighCount);

        for (int x = 0; x < 16; ++x)
        {
            for (int z = 0; z < 16; ++z)
            {
                int i = (x + 16) + (z + 16) * WIDE;
                double sd = river[i] ? (double)dIn[i] : -(double)dOut[i];

                if (sd < -32.0D)
                {
                    continue;
                }

                int wx = chunkX * 16 + x;
                int wz = chunkZ * 16 + z;
                int top = topCache[x][z];

                if (top < waterY - 8)
                {
                    continue;
                }

                int massSum = top;
                int massCount = 1;

                for (int dx = -3; dx <= 3; dx += 3)
                {
                    for (int dz = -3; dz <= 3; dz += 3)
                    {
                        if (dx == 0 && dz == 0)
                        {
                            continue;
                        }

                        int nx = x + dx;
                        int nz = z + dz;

                        if (nx >= 0 && nx < 16 && nz >= 0 && nz < 16)
                        {
                            massSum += topCache[nx][nz];
                            ++massCount;
                        }
                    }
                }

                double avgTop = (double)massSum / (double)massCount;
                double massRoof = Math.max(0.0D, avgTop - (double)waterY);
                double massFactor = smoothstep(10.0D, 38.0D, massRoof);

                // Flush water-level shoreline right next to the river (sd around 0..-4.5), then step up smoothly
                if (top > waterY && top - waterY <= 14)
                {
                    double shoreDist = Math.max(0.0D, -sd);
                    double shoreStep = smoothstep(3.5D, 24.0D, shoreDist);
                    double target = (double)waterY + shoreStep * 8.0D;
                    int newTop = Math.max(waterY, (int)Math.round(target));

                    if (top > newTop)
                    {
                        IBlockState surf = primer.getBlockState(x, top, z);
                        IBlockState fill = primer.getBlockState(x, top - 1, z);

                        for (int y = top; y > newTop; --y)
                        {
                            primer.setBlockState(x, y, z, air);
                        }

                        primer.setBlockState(x, newTop, z, surf);

                        for (int y = newTop - 1; y >= newTop - 3 && y > 0; --y)
                        {
                            IBlockState cur = primer.getBlockState(x, y, z);

                            if (cur.getBlock() == Blocks.STONE || cur.getBlock() == Blocks.AIR)
                            {
                                primer.setBlockState(x, y, z, fill);
                            }
                        }

                        top = newTop;
                    }
                }

                if (sd < -4.5D && top <= waterY + 1)
                {
                    continue;
                }

                int roof = top - waterY;
                double mountainFactor = smoothstep(12.0D, 40.0D, (double)roof);
                double corridorBias = bigMountainFactor * (this.riverNoise.getValue((double)wx * 0.0022D, (double)wz * 0.0022D) * 0.5D + 0.5D) * 3.5D;
                double maxReach = -10.0D - massFactor * 16.0D - bigMountainFactor * 8.0D;

                if (sd < maxReach)
                {
                    continue;
                }

                double angleMask = smoothstep(0.18D, 0.55D, Math.abs(this.warpC.getValue((double)wx * 0.004D, (double)wz * 0.004D)));
                double wx2 = (double)wx + this.warpC.getValue((double)wx * 0.008D, (double)wz * 0.008D) * 70.0D;
                double wz2 = (double)wz + this.warpD.getValue((double)wx * 0.008D + 80.0D, (double)wz * 0.008D) * 70.0D;
                double branchLine = Math.abs(this.riverNoise2.getValue(wx2 * 0.0038D, wz2 * 0.0038D));
                double branchBoost = (1.0D - smoothstep(0.0D, 0.022D, branchLine)) * angleMask * (1.2D + massFactor * 1.8D);

                double swell = this.wideNoise.getValue((double)wx * 0.009D, (double)wz * 0.009D) * 0.5D + 0.5D;
                double widen = 2.0D + swell * 1.1D + massFactor * 2.8D + branchBoost + corridorBias * 0.5D;
                double eff = sd + widen;

                if (river[i])
                {
                    eff = Math.max(eff, 2.6D + massFactor * 1.6D);
                }

                double minEff = 0.35D + bigMountainFactor * 0.55D;

                if (eff <= minEff)
                {
                    continue;
                }

                double openBlend = 1.0D - smoothstep(8.0D, 15.0D, Math.min((double)roof, avgTop - (double)waterY));
                int deepDrop = (int)Math.round(mountainFactor * 3.5D + bigMountainFactor * 1.5D);
                double hc = 6.2D + mountainFactor * 3.5D + bigMountainFactor * 1.5D;
                double c = smoothstep(minEff, 4.5D, eff);
                int depthCol = Math.max(2, (int)Math.round(2.0D + 1.2D * c + mountainFactor * 1.5D));
                int lowest = waterY - depthCol + 1 - deepDrop;
                int airTop = waterY;

                for (int y = lowest; y <= waterY; ++y)
                {
                    primer.setBlockState(x, y, z, water);
                }

                int openTop = top;
                int maxTunnelAir = Math.max(5, roof - 5 - deepDrop);
                int tunnelAir = Math.max(5, (int)Math.round(Math.min(hc, (double)maxTunnelAir) * (0.75D + 0.25D * c)));
                int tunnelTop = Math.min(top - 5, waterY + tunnelAir);
                int targetTop = (int)Math.round((double)tunnelTop * (1.0D - openBlend) + (double)openTop * openBlend);

                for (int y = waterY + 1; y <= targetTop && y <= top; ++y)
                {
                    double hFrac = (double)(y - waterY) / (double)Math.max(1, targetTop - waterY);
                    double domeEase = (1.0D - openBlend) * (hFrac * hFrac * (0.3D - mountainFactor * 0.1D));
                    double slopeAllowance = openBlend * 1.1D * (double)(y - waterY);
                    double needed = 0.8D + domeEase - slopeAllowance;

                    if (eff >= needed)
                    {
                        primer.setBlockState(x, y, z, air);
                        airTop = y;
                    }
                }

                if (lowest > 1)
                {
                    IBlockState below = primer.getBlockState(x, lowest - 1, z);

                    if (below.getBlock() != Blocks.AIR && below.getMaterial() != Material.WATER)
                    {
                        primer.setBlockState(x, lowest - 1, z, gravel);
                    }
                }

                if (openBlend < 0.2D && airTop > waterY && eff > 1.4D)
                {
                    if (this.gridPoint(wx, wz, 18, 11L, 0.85D, 1) && isSafeSkylightSpot(primer, x, z, top, waterY))
                    {
                        for (int y = waterY + 1; y <= top; ++y)
                        {
                            primer.setBlockState(x, y, z, air);
                        }
                    }
                    else if (airTop >= waterY + 4 && this.gridPoint(wx, wz, 28, 23L, 0.65D, 0))
                    {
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
                double v = Math.abs(this.pathNoise.getValue(wx * 0.003D, wz * 0.003D));
                double w = 0.052D + 0.018D * Math.max(0.0D, this.wideNoise.getValue(wx * 0.007D, wz * 0.007D));

                if (v >= w)
                {
                    continue;
                }

                double profile = smoothstep(0.0D, 0.75D, 1.0D - v / w);
                int bed = 24 + (int)Math.round(this.bedNoise.getValue(wx * 0.006D, wz * 0.006D) * 4.0D);
                int waterTop = bed + 1 + (int)Math.round(profile);
                int ceiling = waterTop + 5 + (int)Math.round(profile * 2.0D);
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

                if (ocean || top < ceiling + 4)
                {
                    continue;
                }

                for (int y = bed; y <= ceiling; ++y)
                {
                    primer.setBlockState(x, y, z, y <= waterTop ? water : air);
                }

                primer.setBlockState(x, bed - 1, z, profile > 0.5D ? gravel : sand);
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