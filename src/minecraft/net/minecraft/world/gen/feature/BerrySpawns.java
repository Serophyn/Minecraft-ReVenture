package net.minecraft.world.gen.feature;

import net.minecraft.world.biome.BiomeRainforest;
import net.minecraft.world.biome.BiomeSeasonalForest;
import net.minecraft.world.biome.BiomeShrubland;
import java.util.Random;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.BlockBerryBush;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeBeach;
import net.minecraft.world.biome.BiomeDesert;
import net.minecraft.world.biome.BiomeForest;
import net.minecraft.world.biome.BiomeHills;
import net.minecraft.world.biome.BiomeJungle;
import net.minecraft.world.biome.BiomeMesa;
import net.minecraft.world.biome.BiomePlains;
import net.minecraft.world.biome.BiomeSavanna;
import net.minecraft.world.biome.BiomeSnow;
import net.minecraft.world.biome.BiomeStoneBeach;
import net.minecraft.world.biome.BiomeSwamp;
import net.minecraft.world.biome.BiomeTaiga;

public class BerrySpawns
{
    /** Global scale: 1.0 = numbers in getRarity as written, 3.0 = everything three times rarer. */
    private static final float RARITY_SCALE = 6.0F;

    /** Pink berries in caves: roughly one patch per this many chunks (RARITY_SCALE not applied). */
    private static final int CAVE_RARITY = 4;
    /** Black berries in the nether: roughly one patch per this many chunks (RARITY_SCALE not applied). */
    private static final int NETHER_RARITY = 4;

    /** Purple berries in the End: roughly one patch per this many chunks (RARITY_SCALE not applied). */
    private static final int END_RARITY = 5;

    /** Overworld caves: pink berries on cave floors below the surface. Called once per chunk. */
    public static void generateCaves(World world, Random rand, BlockPos chunkPos)
    {
        int rarity = CAVE_RARITY;

        if (rand.nextInt(rarity) != 0)
        {
            return;
        }

        for (int attempt = 0; attempt < 16; ++attempt)
        {
            BlockPos pos = chunkPos.add(rand.nextInt(16) + 8, 8 + rand.nextInt(48), rand.nextInt(16) + 8);

            while (pos.getY() > 6 && !isCaveFloor(world, pos))
            {
                pos = pos.down();
            }

            if (isCaveFloor(world, pos))
            {
                placePatch(world, rand, pos, EnumDyeColor.PINK, 3, false);
                return;
            }
        }
    }

    /** Nether: black berries on netherrack and soul sand. Called once per chunk. */
    public static void generateNether(World world, Random rand, BlockPos chunkPos)
    {
        int rarity = NETHER_RARITY;

        if (rand.nextInt(rarity) != 0)
        {
            return;
        }

        for (int attempt = 0; attempt < 16; ++attempt)
        {
            BlockPos pos = chunkPos.add(rand.nextInt(16) + 8, 33 + rand.nextInt(85), rand.nextInt(16) + 8);

            while (pos.getY() > 33 && !isNetherFloor(world, pos))
            {
                pos = pos.down();
            }

            if (isNetherFloor(world, pos))
            {
                /* One right here, so a patch is never empty */
                world.setBlockState(pos, Blocks.BERRY_BUSH.getDefaultState().withProperty(BlockBerryBush.COLOR, EnumDyeColor.BLACK), 2);
                placePatch(world, rand, pos, EnumDyeColor.BLACK, 4, true);
                return;
            }
        }
    }

    /** The End: purple berries on end stone. Called once per chunk. */
    public static void generateEnd(World world, Random rand, BlockPos chunkPos)
    {
        int rarity = END_RARITY;

        if (rand.nextInt(rarity) != 0)
        {
            return;
        }

        for (int attempt = 0; attempt < 16; ++attempt)
        {
            BlockPos pos = chunkPos.add(rand.nextInt(16) + 8, 100, rand.nextInt(16) + 8);

            while (pos.getY() > 1 && !(world.isAirBlock(pos) && world.getBlockState(pos.down()).getBlock() == Blocks.END_STONE))
            {
                pos = pos.down();
            }

            if (world.isAirBlock(pos) && world.getBlockState(pos.down()).getBlock() == Blocks.END_STONE)
            {
                IBlockState state = Blocks.BERRY_BUSH.getDefaultState().withProperty(BlockBerryBush.COLOR, EnumDyeColor.PURPLE);

                world.setBlockState(pos, state, 2);

                for (int i = 0; i < 3; ++i)
                {
                    BlockPos p = pos.add(rand.nextInt(4) - rand.nextInt(4), rand.nextInt(3) - rand.nextInt(3), rand.nextInt(4) - rand.nextInt(4));

                    if (world.isAirBlock(p) && world.getBlockState(p.down()).getBlock() == Blocks.END_STONE)
                    {
                        world.setBlockState(p, state, 2);
                    }
                }

                return;
            }
        }
    }

    private static boolean isCaveFloor(World world, BlockPos pos)
    {
        if (!world.isAirBlock(pos) || world.canSeeSky(pos))
        {
            return false;
        }

        Material m = world.getBlockState(pos.down()).getMaterial();
        return m == Material.ROCK || m == Material.GROUND;
    }

    private static boolean isNetherFloor(World world, BlockPos pos)
    {
        if (!world.isAirBlock(pos))
        {
            return false;
        }

        net.minecraft.block.Block ground = world.getBlockState(pos.down()).getBlock();
        return ground == Blocks.NETHERRACK || ground == Blocks.SOUL_SAND;
    }

    /** Scatters bushes of one color around origin, each on a valid floor within a few blocks. */
    private static void placePatch(World world, Random rand, BlockPos origin, EnumDyeColor color, int attempts, boolean nether)
    {
        IBlockState state = Blocks.BERRY_BUSH.getDefaultState().withProperty(BlockBerryBush.COLOR, color);

        for (int i = 0; i < attempts; ++i)
        {
            BlockPos p = origin.add(rand.nextInt(4) - rand.nextInt(4), rand.nextInt(3) - rand.nextInt(3), rand.nextInt(4) - rand.nextInt(4));

            if (nether ? isNetherFloor(world, p) : isCaveFloor(world, p))
            {
                world.setBlockState(p, state, 2);
            }
        }
    }

    /** Called once per chunk. Every color rolls on its own. */
    public static void generate(World world, Random rand, BlockPos chunkPos)
    {
        for (EnumDyeColor color : EnumDyeColor.values())
        {
            BlockPos pos = chunkPos.add(rand.nextInt(16) + 8, 0, rand.nextInt(16) + 8);
            int rarity = Math.round(getRarity(color, world.getBiomeGenForCoords(pos)) * RARITY_SCALE);

            if (rarity > 0 && rand.nextInt(rarity) == 0)
            {
                (new WorldGenBerryBush(color, getPatchSize(color))).generate(world, rand, pos);
            }
        }
    }

    /** Bushes tried per patch. Rare colors spawn alone or in pairs instead of clusters. */
    private static int getPatchSize(EnumDyeColor color)
    {
        switch (color)
        {
            case MAGENTA: return 1;
            case YELLOW:
            case GRAY:    return 2;
            default:      return 4;
        }
    }

    /** 0 = never in this biome. N = roughly one patch per N chunks, before RARITY_SCALE (bigger = rarer). */
    public static int getRarity(EnumDyeColor color, Biome biome)
    {
        boolean hot = biome instanceof BiomeDesert || biome instanceof BiomeMesa || biome instanceof BiomeSavanna;
        boolean forest = biome instanceof BiomeForest;
        boolean taiga = biome instanceof BiomeTaiga;
        boolean jungle = biome instanceof BiomeJungle;
        boolean rainforest = biome instanceof BiomeRainforest;
        boolean seasonal = biome instanceof BiomeSeasonalForest;
        boolean shrubland = biome instanceof BiomeShrubland;
        boolean treesy = forest || taiga || jungle || rainforest || seasonal || shrubland;           // anything with a lot of trees
        boolean snowy = biome.isSnowyBiome();
        boolean plains = biome instanceof BiomePlains || shrubland;
        boolean hills = biome instanceof BiomeHills;
        boolean beach = biome instanceof BiomeBeach || biome instanceof BiomeStoneBeach;
        boolean snowPlains = biome instanceof BiomeSnow;
        boolean lush = jungle || rainforest || seasonal || forest || biome instanceof BiomeSwamp;

        switch (color)
        {
            case ORANGE:     return hot ? 6 : 0;                  // hot biomes
            case RED:        return treesy ? 3 : 0;               // forests, taigas, jungles
            case BLUE:       return (snowy || taiga) ? 2 : 0;     // winter biomes
            case YELLOW:     return plains ? 25 : 0;              // rare in plains
            case GRAY:       return snowy ? 15 : 0;               // rare in winter biomes
            case SILVER:     return (hills || beach) ? 10 : 0;    // mountains and beaches
            case LIGHT_BLUE: return hills ? 8 : 0;                // mountains
            case CYAN:       return beach ? 8 : 0;                // beaches
            case WHITE:      return snowPlains ? 8 : 0;           // snowy plains
            case BROWN:      return (jungle || rainforest) ? 6 : 0;               // rainforests
            case LIME:       return lush ? 8 : 0;                 // lush biomes
            case GREEN:      return lush ? 8 : 0;                 // lush biomes
            case MAGENTA:    return 80;                           // rare everywhere
            default:         return 0;                            // pink (caves) and black (nether) use generateCaves/generateNether; purple (end) uses generateEnd
        }
    }
}