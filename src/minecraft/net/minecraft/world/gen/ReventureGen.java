package net.minecraft.world.gen;

import java.util.Random;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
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

    public ReventureGen(long seed)
    {
        this.pathNoise = new NoiseGeneratorSimplex(new Random(seed * 31L + 17L));
        this.wideNoise = new NoiseGeneratorSimplex(new Random(seed * 131L + 5L));
        this.bedNoise = new NoiseGeneratorSimplex(new Random(seed * 71L + 3L));
        this.riverNoise = new NoiseGeneratorSimplex(new Random(seed * 53L + 11L));
        this.warpA = new NoiseGeneratorSimplex(new Random(seed * 97L + 29L));
        this.warpB = new NoiseGeneratorSimplex(new Random(seed * 193L + 41L));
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

    /**
     * Surface rivers, in the style of the Cascades river carver: a noise-defined river line (not a biome) cuts a V-shaped gorge
     * that widens with height, down to a floor just under sea level. Under thick ground it becomes a cave tunnel with a rock roof.
     */
    public void cutRivers(int chunkX, int chunkZ, ChunkPrimer primer, int seaLevel)
    {
        IBlockState air = Blocks.AIR.getDefaultState();
        IBlockState water = Blocks.WATER.getDefaultState();
        IBlockState gravel = Blocks.GRAVEL.getDefaultState();
        int waterY = seaLevel - 1;
        int floor = waterY - 4;

        for (int x = 0; x < 16; ++x)
        {
            for (int z = 0; z < 16; ++z)
            {
                double wx = (double)(chunkX * 16 + x);
                double wz = (double)(chunkZ * 16 + z);
                double dx = this.warpA.getValue(wx * 0.008D, wz * 0.008D) * 40.0D;
                double dz = this.warpB.getValue(wx * 0.008D + 100.0D, wz * 0.008D) * 40.0D;
                // distance to the river line, roughly in blocks
                double dist = Math.abs(this.riverNoise.getValue((wx + dx) * 0.0017D, (wz + dz) * 0.0017D)) / 0.0035D;

                if (dist > 14.0D)
                {
                    continue;
                }

                int top = topSolid(primer, x, z);

                if (top <= waterY)
                {
                    continue;
                }

                boolean tunnel = top - floor > 24;
                int maxY = tunnel ? floor + 9 : top;

                for (int y = floor; y <= maxY; ++y)
                {
                    double half = tunnel ? (y <= floor + 6 ? 3.0D : 3.0D - (double)(y - floor - 6)) : 2.0D + (double)(y - floor) * 0.35D;

                    if (dist > half)
                    {
                        continue;
                    }

                    primer.setBlockState(x, y, z, y == floor ? gravel : (y <= waterY ? water : air));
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
