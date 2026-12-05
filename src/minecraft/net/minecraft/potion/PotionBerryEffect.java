package net.minecraft.potion;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

public class PotionBerryEffect extends Potion
{
    private final boolean freezing;

    public PotionBerryEffect(boolean isBad, int color, boolean freezing)
    {
        super(isBad, color);
        this.freezing = freezing;
    }

    public boolean isReady(int duration, int amplifier)
    {
        return this.freezing && duration % EffectValues.FREEZING_DAMAGE_INTERVAL == 0;
    }

    public void performEffect(EntityLivingBase entity, int amplifier)
    {
        if (this.freezing)
        {
            entity.attackEntityFrom(DamageSource.freeze, EffectValues.FREEZING_DAMAGE);
        }
    }
}