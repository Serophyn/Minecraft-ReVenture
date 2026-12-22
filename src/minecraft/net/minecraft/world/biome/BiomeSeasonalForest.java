package net.minecraft.world.biome;

/** Beta seasonal forest: a forest with oak trees only (no birch) and small mushrooms in the shade. */
public class BiomeSeasonalForest extends Biome
{
    public BiomeSeasonalForest(Biome.BiomeProperties properties)
    {
        super(properties);
        this.theBiomeDecorator.treesPerChunk = 8;
        this.theBiomeDecorator.grassPerChunk = 2;
        this.theBiomeDecorator.flowersPerChunk = 1;
        this.theBiomeDecorator.mushroomsPerChunk = 4;
    }
}
