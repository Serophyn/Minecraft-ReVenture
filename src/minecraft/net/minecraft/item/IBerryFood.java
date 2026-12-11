package net.minecraft.item;

import net.minecraft.entity.EntityLivingBase;

public interface IBerryFood
{
    /** Gives the effect to something that was hit by this berry (the slingshot uses it). */
    void applyTo(EntityLivingBase target);
}