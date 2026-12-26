
package net.minecraft.world.biome;

/** Beta seasonal forest: a forest with oak trees only (no birch) and small mushrooms in the shade. */

public class BiomeSeasonalForest extends Biome
{
    public BiomeSeasonalForest(Biome.BiomeProperties properties)
    {
        super(properties);

        this.theBiomeDecorator.setTreesPerChunk(8);
        this.theBiomeDecorator.setGrassPerChunk(2);
        this.theBiomeDecorator.setFlowersPerChunk(1);
        this.theBiomeDecorator.setMushroomsPerChunk(4);
    }
}
