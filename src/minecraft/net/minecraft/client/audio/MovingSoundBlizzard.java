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
        this.volume = Math.max(0.05F, 0.9F * RainParticles.getStormStrength()); // a sound that starts at zero volume is skipped
        this.attenuationType = ISound.AttenuationType.NONE;
    }

    public void update()
    {
    	
    	this.volume = 0.9F * RainParticles.getStormStrength() * (0.25F + 0.75F * RainParticles.getExposure());
    	
        if (!RainParticles.isBlizzardActive())
        {
            this.donePlaying = true;
            return;
        }

        this.volume = 0.9F * RainParticles.getStormStrength();
    }
}