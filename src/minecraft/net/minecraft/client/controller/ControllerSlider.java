package net.minecraft.client.controller;

import net.minecraft.client.Minecraft;

/** A slider that can be nudged with left and right on a controller. */
public interface ControllerSlider
{
    /** Moves the knob. Negative is left; one notch is the smallest useful change. */
    void controllerStep(Minecraft mc, int notches);
}
