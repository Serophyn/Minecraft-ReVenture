package net.minecraft.world;

/** World generation presets chosen on the world creation screen. Saved per world in level.dat. */
public class GenPreset
{
    public static final int VANILLA = 0;
    public static final int VANILLA_PLUS = 1;
    public static final int REVENTURE = 2;
    public static final int BETA = 3;
    public static final String[] NAMES = {"Vanilla", "Vanilla+", "ReVenture", "Beta"};
    public static final String[] DESCRIPTIONS = {
        "Untouched vanilla generation",
        "Vanilla terrain with the new features and biomes (continents and oceans)",
        "Continents and oceans. No mountains, mesas, dark oak forests, normal taigas or old growth taigas",
        "Continents and oceans with only desert, plains, forest, beaches and their snowy variants"
    };

    /** Preset picked on the create screen, taken by the new world's WorldInfo. */
    public static int pending;

    /** Biome id remap table for the preset, or null when biomes are left alone. */
    public static int[] biomeTable(int preset)
    {
        if (preset != REVENTURE && preset != BETA)
        {
            return null;
        }

        int[] t = new int[256];

        for (int i = 0; i < 256; ++i)
        {
            t[i] = i;
        }

        if (preset == REVENTURE)
        {
            // mountains and their relatives -> forest / plains
            map(t, 4, 3, 20, 34);
            map(t, 1, 131, 162);
            map(t, 1, 129); // sunflower plains is a plains sub-biome: plains only
            // mesas -> desert, savannas (acacia) -> plains
            map(t, 2, 37, 38, 39, 165, 166, 167);
            map(t, 1, 35, 36, 163, 164);
            // dark oak forests -> forest
            map(t, 4, 29);
            map(t, 132, 157);
            // remove normal taigas & old growth taigas -> forest
            map(t, 4, 5, 19, 32, 33, 133, 160, 161);
            map(t, 16, 25); // stone beach (goes with hills)
            // jungles are not part of ReVenture
            map(t, 4, 21, 22, 23, 149, 151);
            // swamps -> forest (birch forests are kept)
            map(t, 4, 6, 134);
        }
        else
        {
            // only desert (2), plains (1), forest (4), beach (16), snowy: ice plains (12), cold taiga (30), cold beach (26)
            map(t, 4, 3, 20, 34, 131, 162, 5, 19, 32, 33, 133, 160, 161, 6, 134, 21, 22, 23, 149, 151, 27, 28, 155, 156, 29, 157, 132, 18);
            map(t, 2, 35, 36, 37, 38, 39, 163, 164, 165, 166, 167, 17, 130);
            map(t, 1, 129, 0, 24, 7, 14, 16, 25, 15);
            map(t, 12, 13, 140, 10, 11, 26);
            map(t, 30, 31, 158);
        }

        return t;
    }

    private static void map(int[] table, int to, int... from)
    {
        for (int id : from)
        {
            table[id] = to;
        }
    }
}