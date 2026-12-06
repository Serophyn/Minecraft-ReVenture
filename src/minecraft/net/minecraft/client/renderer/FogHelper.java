package net.minecraft.client.renderer;

import java.nio.FloatBuffer;

import net.minecraft.client.Minecraft;

public class FogHelper
{
    private static final FloatBuffer BUFFER = GLAllocation.createDirectFloatBuffer(16);

    /** Additive glow layers must not add the fog color on top of themselves, so black the fog out while they draw. */
    public static void blackFog()
    {
        set(0.0F, 0.0F, 0.0F);
    }

    public static void restoreFog()
    {
        EntityRenderer renderer = Minecraft.getMinecraft().entityRenderer;
        set(renderer.getFogColorRed(), renderer.getFogColorGreen(), renderer.getFogColorBlue());
    }

    private static void set(float r, float g, float b)
    {
        BUFFER.clear();
        BUFFER.put(r).put(g).put(b).put(1.0F);
        BUFFER.flip();
        GlStateManager.glFog(2918, BUFFER);
    }
}