package net.minecraft.client.audio;

import net.minecraft.client.particle.RainParticles;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;

public class MovingSoundBlizzard extends MovingSound
{
    public MovingSoundBlizzard()
    {
        super(new SoundEvent(new ResourceLocation("weather.blizzard")), SoundCategory.WEATHER);
        this.repeat = true;
        this.repeatDelay = 0;
        this.volume = Math.max(0.05F, targetVolume()); // a sound that starts at zero volume is skipped
        this.attenuationType = ISound.AttenuationType.NONE;
    }

    /** Full volume outside, down to a quarter when sheltered. The storm itself stays at full strength indoors. */
    private static float targetVolume()
    {
        return 0.9F * RainParticles.getStormStrength() * (0.25F + 0.75F * RainParticles.getExposure());
    }

    public void update()
    {
        if (!RainParticles.isBlizzardActive())
        {
            this.donePlaying = true;
            return;
        }

        // Ease toward the target so stepping through a door fades instead of jumping.
        this.volume += (Math.max(0.02F, targetVolume()) - this.volume) * 0.1F;
    }
}