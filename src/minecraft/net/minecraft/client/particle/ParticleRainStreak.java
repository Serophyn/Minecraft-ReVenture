package net.minecraft.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.VertexBuffer;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class ParticleRainStreak extends Particle
{
    private final float halfWidth;
    private final float halfLength;
    private final float jitter;

    public ParticleRainStreak(World worldIn, double x, double y, double z, double mx, double my, double mz,
                              float r, float g, float b, float a, float halfWidth, float halfLength, int maxAge, float jitter)
    {
        super(worldIn, x, y, z);
        this.motionX = mx;
        this.motionY = my;
        this.motionZ = mz;
        this.particleGravity = 0.0F;
        this.particleMaxAge = maxAge;
        this.particleRed = r;
        this.particleGreen = g;
        this.particleBlue = b;
        this.particleAlpha = a;
        this.halfWidth = halfWidth;
        this.halfLength = halfLength;
        this.jitter = jitter;

        // The plain white snow block texture: always opaque, and the particle colour tints it.
        this.particleTexture = Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelShapes().getTexture(Blocks.SNOW.getDefaultState());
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

        if (this.jitter > 0.0F)
        {
            this.motionY += (this.rand.nextDouble() - 0.5D) * (double)this.jitter;
            this.motionZ += (this.rand.nextDouble() - 0.5D) * (double)this.jitter;
        }

        double mx = this.motionX;
        double my = this.motionY;
        double mz = this.motionZ;
        this.moveEntity(mx, my, mz);

        // If it didn't travel as far as it wanted to, it hit something: gone.
        if (Math.abs(this.posX - (this.prevPosX + mx)) > 1.0E-4D || Math.abs(this.posY - (this.prevPosY + my)) > 1.0E-4D || Math.abs(this.posZ - (this.prevPosZ + mz)) > 1.0E-4D)
        {
            this.setExpired();
            return;
        }

        // Fell into water
        if (this.worldObj.getBlockState(new BlockPos(this.posX, this.posY, this.posZ)).getMaterial().isLiquid())
        {
            this.setExpired();
        }
    }

    public void renderParticle(VertexBuffer buffer, Entity entityIn, float partialTicks, float rotationX, float rotationZ, float rotationYZ, float rotationXY, float rotationXZ)
    {
        float cx = (float)(this.prevPosX + (this.posX - this.prevPosX) * (double)partialTicks - interpPosX);
        float cy = (float)(this.prevPosY + (this.posY - this.prevPosY) * (double)partialTicks - interpPosY);
        float cz = (float)(this.prevPosZ + (this.posZ - this.prevPosZ) * (double)partialTicks - interpPosZ);

        float dx = (float)this.motionX;
        float dy = (float)this.motionY;
        float dz = (float)this.motionZ;
        float length = MathHelper.sqrt_float(dx * dx + dy * dy + dz * dz);

        if (length < 1.0E-4F)
        {
            return;
        }

        dx /= length;
        dy /= length;
        dz /= length;

        // Sideways direction: perpendicular to both the streak and the line of sight, so it always faces you.
        float px = dy * cz - dz * cy;
        float py = dz * cx - dx * cz;
        float pz = dx * cy - dy * cx;
        float plen = MathHelper.sqrt_float(px * px + py * py + pz * pz);

        if (plen < 1.0E-4F)
        {
            return;
        }

        float s = this.halfWidth / plen;
        px *= s;
        py *= s;
        pz *= s;

        float lx = dx * this.halfLength;
        float ly = dy * this.halfLength;
        float lz = dz * this.halfLength;

        float minU = this.particleTexture.getMinU();
        float maxU = this.particleTexture.getMaxU();
        float minV = this.particleTexture.getMinV();
        float maxV = this.particleTexture.getMaxV();
        float u0 = minU + (maxU - minU) * 0.4F;
        float u1 = minU + (maxU - minU) * 0.6F;
        float v0 = minV + (maxV - minV) * 0.4F;
        float v1 = minV + (maxV - minV) * 0.6F;

        int light = this.getBrightnessForRender(partialTicks);
        int sky = light >> 16 & 65535;
        int block = light & 65535;

        float ax = cx - lx - px, ay = cy - ly - py, az = cz - lz - pz;
        float bx = cx + lx - px, by = cy + ly - py, bz = cz + lz - pz;
        float ccx = cx + lx + px, ccy = cy + ly + py, ccz = cz + lz + pz;
        float ex = cx - lx + px, ey = cy - ly + py, ez = cz - lz + pz;

        // Both windings, so it shows whether or not face culling is on.
        buffer.pos(ax, ay, az).tex((double)u0, (double)v1).color(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha).lightmap(sky, block).endVertex();
        buffer.pos(bx, by, bz).tex((double)u1, (double)v1).color(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha).lightmap(sky, block).endVertex();
        buffer.pos(ccx, ccy, ccz).tex((double)u1, (double)v0).color(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha).lightmap(sky, block).endVertex();
        buffer.pos(ex, ey, ez).tex((double)u0, (double)v0).color(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha).lightmap(sky, block).endVertex();

        buffer.pos(ex, ey, ez).tex((double)u0, (double)v0).color(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha).lightmap(sky, block).endVertex();
        buffer.pos(ccx, ccy, ccz).tex((double)u1, (double)v0).color(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha).lightmap(sky, block).endVertex();
        buffer.pos(bx, by, bz).tex((double)u1, (double)v1).color(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha).lightmap(sky, block).endVertex();
        buffer.pos(ax, ay, az).tex((double)u0, (double)v1).color(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha).lightmap(sky, block).endVertex();
    }
}