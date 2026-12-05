package net.minecraft.world.gen.feature;

import java.util.Random;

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
    private static final float RARITY_SCALE = 1.0F;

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
        boolean treesy = forest || taiga || jungle;           // anything with a lot of trees
        boolean snowy = biome.isSnowyBiome();
        boolean plains = biome instanceof BiomePlains;
        boolean hills = biome instanceof BiomeHills;
        boolean beach = biome instanceof BiomeBeach || biome instanceof BiomeStoneBeach;
        boolean snowPlains = biome instanceof BiomeSnow;
        boolean lush = jungle || forest || biome instanceof BiomeSwamp;

        switch (color)
        {
            case ORANGE:     return hot ? 6 : 0;                  // hot biomes
            case RED:        return treesy ? 5 : 0;               // forests, taigas, jungles
            case BLUE:       return (snowy || taiga) ? 6 : 0;     // winter biomes
            case YELLOW:     return plains ? 25 : 0;              // rare in plains
            case GRAY:       return snowy ? 25 : 0;               // rare in winter biomes
            case SILVER:     return (hills || beach) ? 10 : 0;    // mountains and beaches
            case LIGHT_BLUE: return hills ? 8 : 0;                // mountains
            case CYAN:       return beach ? 8 : 0;                // beaches
            case WHITE:      return snowPlains ? 8 : 0;           // snowy plains
            case BROWN:      return jungle ? 6 : 0;               // rainforests
            case LIME:       return lush ? 8 : 0;                 // lush biomes
            case GREEN:      return lush ? 8 : 0;                 // lush biomes
            case MAGENTA:    return 80;                           // rare everywhere
            default:         return 0;                            // pink (caves), black (nether), purple (end): later
        }
    }
}