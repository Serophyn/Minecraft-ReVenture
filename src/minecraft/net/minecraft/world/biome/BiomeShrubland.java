package net.minecraft.world.biome;

/** Beta shrubland: a plains-like biome with no grass, flowers or bushes at all, and a dry yellow-green grass color. */
public class BiomeShrubland extends Biome
{
    public BiomeShrubland(Biome.BiomeProperties properties)
    {
        super(properties);
        this.theBiomeDecorator.treesPerChunk = 0;
        this.theBiomeDecorator.flowersPerChunk = 0;
        this.theBiomeDecorator.grassPerChunk = 0;
        this.theBiomeDecorator.deadBushPerChunk = 0;
        this.theBiomeDecorator.mushroomsPerChunk = 0;
        this.theBiomeDecorator.reedsPerChunk = 0;
        this.theBiomeDecorator.field_189870_A = 0.0F;
    }
}
