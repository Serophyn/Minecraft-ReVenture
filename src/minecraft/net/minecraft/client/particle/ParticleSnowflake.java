package net.minecraft.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class ParticleSnowflake extends Particle
{
    private final float jitter;

    public ParticleSnowflake(World worldIn, double x, double y, double z, double mx, double my, double mz, int maxAge, float jitter)
    {
        super(worldIn, x, y, z);
        this.motionX = mx;
        this.motionY = my;
        this.motionZ = mz;
        this.particleGravity = 0.0F;
        this.particleMaxAge = maxAge;
        this.particleScale = 0.8F + this.rand.nextFloat() * 0.5F; // flake size
        this.particleRed = 1.0F;
        this.particleGreen = 1.0F;
        this.particleBlue = 1.0F;
        this.particleAlpha = 0.9F;
        this.jitter = jitter;
        this.particleTexture = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite("minecraft:particle/snowflake");
    }

    /** Layer 1 = the block texture atlas. */
    public int getFXLayer()
    {
        return 1;
    }

    public void onUpdate()
    {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;

        if (this.particleAge++ >= this.particleMaxAge)
        {
            this.setExpired();
            return;
        }

        // Gusty turbulence
        this.motionY += (this.rand.nextDouble() - 0.5D) * (double)this.jitter;
        this.motionZ += (this.rand.nextDouble() - 0.5D) * (double)this.jitter;

        double mx = this.motionX;
        double my = this.motionY;
        double mz = this.motionZ;
        this.moveEntity(mx, my, mz);

        // Didn't travel as far as it wanted to: it hit something.
        if (Math.abs(this.posX - (this.prevPosX + mx)) > 1.0E-4D || Math.abs(this.posY - (this.prevPosY + my)) > 1.0E-4D || Math.abs(this.posZ - (this.prevPosZ + mz)) > 1.0E-4D)
        {
            this.setExpired();
            return;
        }

        if (this.worldObj.getBlockState(new BlockPos(this.posX, this.posY, this.posZ)).getMaterial().isLiquid())
        {
            this.setExpired();
        }
    }
}