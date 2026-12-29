package net.minecraft.client;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import net.minecraft.block.BlockCampfire;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Tall smoke over lit campfires that sit on a hay bale, so they can be used as markers. Vanilla particles only appear within 32 blocks,
 * so this keeps its own list of the campfires in loaded chunks and adds the puffs itself.
 */
public final class CampfireSmoke
{
    /* How high the column reaches is roughly RISE times LIFE */
    private static final double RISE = 0.12D;
    private static final int LIFE = 400;
    private static final int TICKS_BETWEEN_PUFFS = 7;
    private static final int CHUNKS_PER_TICK = 4;

    private static final Set<BlockPos> FIRES = new HashSet<BlockPos>();
    private static World world;
    private static int cursor;
    private static int ticks;

    private CampfireSmoke()
    {
    }

    public static void tick(Minecraft mc)
    {
        if (mc.theWorld != world)
        {
            world = mc.theWorld;
            FIRES.clear();
            cursor = 0;
        }

        if (mc.theWorld == null || mc.thePlayer == null || mc.isGamePaused())
        {
            return;
        }

        search(mc);

        if (++ticks % TICKS_BETWEEN_PUFFS != 0)
        {
            return;
        }

        for (Iterator<BlockPos> iterator = FIRES.iterator(); iterator.hasNext();)
        {
            BlockPos pos = iterator.next();

            if (!isSignalFire(mc.theWorld, pos))
            {
                iterator.remove();
            }
            else
            {
                mc.effectRenderer.addEffect(new Puff(mc.theWorld, pos.getX() + 0.3D + Math.random() * 0.4D, pos.getY() + 1.0D, pos.getZ() + 0.3D + Math.random() * 0.4D));
            }
        }
    }

    /** Lit, with a hay bale underneath. Any other campfire just keeps its ordinary smoke. */
    private static boolean isSignalFire(World level, BlockPos pos)
    {
        return isLit(level.getBlockState(pos)) && level.getBlockState(pos.down()).getBlock() == Blocks.HAY_BLOCK;
    }

    private static boolean isLit(IBlockState state)
    {
        return state.getBlock() instanceof BlockCampfire && ((Boolean)state.getValue(BlockCampfire.LIT)).booleanValue();
    }

    /** Looks through a few chunks each tick, going round the whole render distance every few seconds. */
    private static void search(Minecraft mc)
    {
        WorldClient level = mc.theWorld;
        int range = Math.min(16, mc.gameSettings.renderDistanceChunks);
        int width = range * 2 + 1;
        int playerX = MathHelper.floor_double(mc.thePlayer.posX) >> 4;
        int playerZ = MathHelper.floor_double(mc.thePlayer.posZ) >> 4;

        for (int n = 0; n < CHUNKS_PER_TICK; ++n)
        {
            cursor = (cursor + 1) % (width * width);
            Chunk chunk = level.getChunkFromChunkCoords(playerX + cursor % width - range, playerZ + cursor / width - range);

            for (ExtendedBlockStorage section : chunk.getBlockStorageArray())
            {
                if (section == null || section.isEmpty())
                {
                    continue;
                }

                for (int i = 0; i < 4096; ++i)
                {
                    int x = i & 15;
                    int y = i >> 8;
                    int z = i >> 4 & 15;

                    if (isLit(section.get(x, y, z)))
                    {
                        BlockPos pos = new BlockPos(chunk.xPosition * 16 + x, section.getYLocation() + y, chunk.zPosition * 16 + z);

                        if (isSignalFire(level, pos))
                        {
                            FIRES.add(pos);
                        }
                    }
                }
            }
        }
    }

    /** One cloud of smoke: rises, spreads, and fades out near the top. */
    private static final class Puff extends Particle
    {
        private final float startScale;

        private Puff(World worldIn, double x, double y, double z)
        {
            super(worldIn, x, y, z, 0.0D, 0.0D, 0.0D);
            this.motionX = (Math.random() - 0.5D) * 0.012D;
            this.motionY = RISE * (0.9D + Math.random() * 0.2D);
            this.motionZ = (Math.random() - 0.5D) * 0.012D;
            float shade = 0.62F + (float)Math.random() * 0.2F;
            this.particleRed = shade;
            this.particleGreen = shade;
            this.particleBlue = shade;
            this.particleAlpha = 0.9F; // set before adding, so it is drawn see-through
            this.startScale = 5.0F + (float)Math.random() * 2.0F;
            this.particleScale = this.startScale;
            this.particleMaxAge = LIFE - (int)(Math.random() * 60.0D);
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

            float done = (float)this.particleAge / (float)this.particleMaxAge;
            this.particleScale = this.startScale * (1.0F + done * 1.8F);
            this.particleAlpha = done < 0.6F ? 0.9F : 0.9F * (1.0F - done) / 0.4F;
            this.setParticleTextureIndex(7 - (int)(done * 5.0F));
            this.setPosition(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);

            /* a roof stops the smoke */
            if (this.worldObj.getBlockState(new BlockPos(this.posX, this.posY, this.posZ)).isOpaqueCube())
            {
                this.setExpired();
            }
        }

        /* stays readable against the sky at night */
        public int getBrightnessForRender(float partialTicks)
        {
            int light = super.getBrightnessForRender(partialTicks);
            return light & 0xFF0000 | Math.max(light & 0xFFFF, 160);
        }
    }
}
