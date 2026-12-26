
package net.minecraft.world.biome;

/**
 * Beta shrubland: a plains-like biome with no grass, flowers or bushes,
 * and a dry yellow-green grass color.
 */
public class BiomeShrubland extends Biome
{
    public BiomeShrubland(Biome.BiomeProperties properties)
    {
        super(properties);

        this.theBiomeDecorator.setTreesPerChunk(0);
        this.theBiomeDecorator.setFlowersPerChunk(0);
        this.theBiomeDecorator.setGrassPerChunk(0);
        this.theBiomeDecorator.setDeadBushPerChunk(0);
        this.theBiomeDecorator.setMushroomsPerChunk(0);
        this.theBiomeDecorator.setReedsPerChunk(0);
        this.theBiomeDecorator.setField189870A(0.0F);
    }
}
