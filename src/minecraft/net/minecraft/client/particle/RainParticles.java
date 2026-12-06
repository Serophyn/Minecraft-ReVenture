package net.minecraft.client.particle;

import java.util.Random;


import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSoundBlizzard;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.StormWeather;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

public class RainParticles
{
    /** Master switch: false brings back vanilla rain and no storms. */
    public static final boolean ENABLED = true;

    private static final int RADIUS = 14;                 // how far around you particles spawn
    private static final int RAIN_DROPS_AT_FULL = 80;     // rain drops per tick in heavy rain
    private static final int BLIZZARD_PARTICLES = 150;
    private static final int BLIZZARD_RADIUS = 6;
    private static final double BLIZZARD_SPEED = 1.2D;    // blocks per tick, sideways
    private static final int SANDSTORM_PARTICLES = 140;   // per tick at full sandstorm
    private static final float BLIZZARD_VISIBILITY = 16.0F;   // blocks you can see in a full blizzard
    private static final float SANDSTORM_VISIBILITY = 10.0F;  // blocks you can see in a full sandstorm
    private static final float[] BLIZZARD_FOG = {0.86F, 0.90F, 0.95F};
    private static final float[] SANDSTORM_FOG = {0.80F, 0.66F, 0.42F};
    private static float daylight = 1.0F;
    private static final float[] STORM_COLOR_OUT = new float[3];
    public static final boolean BLIZZARD_IGNORES_ARMOR = false;
    private static final float INDOOR_VISIBILITY = 100.0F; // blocks you can see through the fog while sheltered (outdoors it's 28 or 36)
    private static float exposure = 1.0F;
    
    private static MovingSoundBlizzard blizzardSound;

    public static boolean isBlizzardActive()
    {
        return stormType == StormWeather.Type.BLIZZARD && stormStrength > 0.02F;
    }

    private static int soundCooldown = 0;

    private static void updateSound(Minecraft mc)
    {
        if (soundCooldown > 0)
        {
            --soundCooldown;
        }

        boolean stopped = blizzardSound == null || blizzardSound.isDonePlaying() || !mc.getSoundHandler().isSoundPlaying(blizzardSound);

        if (isBlizzardActive() && stopped && soundCooldown == 0)
        {
            blizzardSound = new MovingSoundBlizzard();
            mc.getSoundHandler().playSound(blizzardSound);
            soundCooldown = 0; // at least 2 seconds before a restart
        }
    }

    private static final Random RAND = new Random();

    private static float stormStrength;   // smoothed 0 to 1
    private static StormWeather.Type stormType = StormWeather.Type.NONE;

    public static boolean isActive(Minecraft mc)
    {
        return ENABLED && mc.gameSettings.particleSetting != 2;
    }

    public static float getStormStrength()
    {
        return stormStrength;
    }

    public static float[] getStormColor()
    {
        float[] base = stormType == StormWeather.Type.SANDSTORM ? SANDSTORM_FOG : BLIZZARD_FOG;
        STORM_COLOR_OUT[0] = base[0] * daylight;
        STORM_COLOR_OUT[1] = base[1] * daylight;
        STORM_COLOR_OUT[2] = base[2] * daylight;
        return STORM_COLOR_OUT;
    }

    public static float getStormVisibility()
    {
        float outdoors = stormType == StormWeather.Type.SANDSTORM ? SANDSTORM_VISIBILITY : BLIZZARD_VISIBILITY;
        return outdoors + (INDOOR_VISIBILITY - outdoors) * (1.0F - exposure);
    }

    public static float getExposure()
    {
        return exposure;
    }

    private static void updateStorm(World world, Entity viewer)
    {
        float day = MathHelper.clamp_float(MathHelper.cos(world.getCelestialAngle(1.0F) * ((float)Math.PI * 2.0F)) * 2.0F + 0.5F, 0.0F, 1.0F);
        daylight += ((0.15F + 0.85F * day) - daylight) * 0.1F;

        BlockPos feet = new BlockPos(viewer);
        BlockPos eye = new BlockPos(viewer.posX, viewer.posY + (double)viewer.getEyeHeight(), viewer.posZ);
        StormWeather.Type type = StormWeather.getType(world, feet);
        float target = 0.0F;

        if (type != StormWeather.Type.NONE)
        {
            target = world.getThunderStrength(1.0F);
            stormType = type;
        }

        // Shelter doesn't remove the storm, it only pushes the fog back (see getStormVisibility).
        exposure += (StormWeather.getExposure(world, eye) - exposure) * 0.05F;
        stormStrength += (target - stormStrength) * 0.05F;

        if (stormStrength < 0.001F)
        {
            stormStrength = 0.0F;
        }
    }
    
    /** Called every client tick from EntityRenderer.updateRenderer. */
    public static void spawn(Minecraft mc)
    {
        World world = mc.theWorld;
        Entity viewer = mc.getRenderViewEntity();

        if (!ENABLED || world == null || viewer == null)
        {
            stormStrength = 0.0F;
            return;
        }

        updateStorm(world, viewer);
        updateSound(mc);

        if (!isActive(mc))
        {
            return;
        }

        spawnRain(mc, world, viewer);
        spawnStorm(mc, world, viewer);
    }

    private static int randomRound(float amount)
    {
        return (int)amount + (RAND.nextFloat() < amount - (float)(int)amount ? 1 : 0);
    }

    private static void spawnRain(Minecraft mc, World world, Entity viewer)
    {
        float strength = world.getRainStrength(1.0F);

        if (strength <= 0.0F)
        {
            return;
        }

        float amount = strength * strength * (float)RAIN_DROPS_AT_FULL;

        if (mc.gameSettings.particleSetting == 1 || !mc.gameSettings.fancyGraphics)
        {
            amount *= 0.5F;
        }

        int drops = randomRound(amount);

        for (int i = 0; i < drops; ++i)
        {
            double x = viewer.posX + (RAND.nextDouble() * 2.0D - 1.0D) * (double)RADIUS;
            double z = viewer.posZ + (RAND.nextDouble() * 2.0D - 1.0D) * (double)RADIUS;
            BlockPos column = new BlockPos(x, viewer.posY, z);
            BlockPos ground = world.getPrecipitationHeight(column);
            Biome biome = world.getBiomeGenForCoords(column);

            // Rain only, not snow, and only where the biome rains
            if (!biome.canRain() || biome.getFloatTemperature(ground) < 0.15F)
            {
                continue;
            }

            double y = viewer.posY + 4.0D + RAND.nextDouble() * 10.0D;

            // Don't start drops underground or under a roof
            if (y <= (double)(ground.getY() + 1) || !world.canSeeSky(new BlockPos(x, y, z)))
            {
                continue;
            }

            mc.effectRenderer.addEffect(new ParticleRainStreak(world, x, y, z,
                0.02D + RAND.nextDouble() * 0.01D, -(0.55D + RAND.nextDouble() * 0.2D), 0.0D,
                0.6F, 0.7F, 1.0F, 0.35F, 0.012F, 0.30F, 45, 0.0F));
        }
    }

    private static boolean isInStorm(World world, BlockPos pos)
    {
        return StormWeather.isOpenToSky(world, pos) && StormWeather.getType(world, pos) == stormType;
    }

    private static void spawnStorm(Minecraft mc, World world, Entity viewer)
    {
    	
        if (stormStrength < 0.05F)
        {
            return;
        }

        boolean sand = stormType == StormWeather.Type.SANDSTORM;
        float amount = stormStrength * (float)(sand ? SANDSTORM_PARTICLES : BLIZZARD_PARTICLES);

        if (mc.gameSettings.particleSetting == 1 || !mc.gameSettings.fancyGraphics)
        {
            amount *= 0.5F;
        }

        int count = randomRound(amount);

        if (sand)
        {
            for (int i = 0; i < count; ++i)
            {
                double x = viewer.posX + (RAND.nextDouble() * 2.0D - 1.0D) * (double)RADIUS;
                double y = viewer.posY - 3.0D + RAND.nextDouble() * 11.0D;
                double z = viewer.posZ + (RAND.nextDouble() * 2.0D - 1.0D) * (double)RADIUS;

                if (!isInStorm(world, new BlockPos(x, y, z)))
                {
                    continue;
                }

                mc.effectRenderer.addEffect(new ParticleRainStreak(world, x, y, z,
                    -0.75D + RAND.nextDouble() * 0.15D, -0.02D - RAND.nextDouble() * 0.04D, 0.2D + RAND.nextDouble() * 0.1D,
                    0.85F, 0.70F, 0.45F, 0.5F, 0.035F, 0.7F, 30, 0.03F));
            }

            return;
        }

        // Blizzard: flakes arrive in gusty clumps that all move the same way.
        int clumps = Math.max(1, count / 10);
        int perClump = Math.max(1, count / clumps);

        for (int c = 0; c < clumps; ++c)
        {
            // Spawn mostly upwind of you so the clumps sweep across your view
            double cx = viewer.posX + RAND.nextDouble() * 2.0D * (double)BLIZZARD_RADIUS - (double)BLIZZARD_RADIUS * 0.4D;
            double cy = viewer.posY - 2.0D + RAND.nextDouble() * 8.0D;
            double cz = viewer.posZ + (RAND.nextDouble() * 2.0D - 1.0D) * (double)BLIZZARD_RADIUS;

            double vx = -(BLIZZARD_SPEED * 0.8D + RAND.nextDouble() * BLIZZARD_SPEED * 0.4D);
            double vy = -0.10D - RAND.nextDouble() * 0.08D;
            double vz = 0.25D + RAND.nextDouble() * 0.15D;

            for (int i = 0; i < perClump; ++i)
            {
                double x = cx + RAND.nextGaussian() * 1.6D;
                double y = cy + RAND.nextGaussian() * 1.0D;
                double z = cz + RAND.nextGaussian() * 1.6D;

                if (!isInStorm(world, new BlockPos(x, y, z)))
                {
                    continue;
                }

                mc.effectRenderer.addEffect(new ParticleSnowflake(world, x, y, z,
                    vx + RAND.nextGaussian() * 0.04D, vy + RAND.nextGaussian() * 0.02D, vz + RAND.nextGaussian() * 0.03D,
                    24, 0.04F));
            }
        }
    }
}