package net.minecraft.client.vr;

import java.io.IOException;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.controller.OnScreenKeyboard;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** The controller keyboard, floating within reach, typed on by tapping it with your hands. */
class VRKeyboard
{
    /* Metres to one pixel of the keyboard */
    private static final float PX = 0.0023F;

    private static Vec3d middle, right, up, out;
    private static final boolean[] ready = new boolean[2];
    private static GuiButton lit;
    private static long litUntil;

    /** Once a frame, outside of any drawing. */
    static void update(Minecraft mc, float[] head, float[][] hands)
    {
        GuiScreen screen = mc.currentScreen;

        if (screen == null || !OnScreenKeyboard.isOpen() || head == null)
        {
            middle = null;
            return;
        }

        /* Placed once, below and ahead of you, leaning back like a lectern */
        if (middle == null)
        {
            Vec3d ahead = new Vec3d(-head[2], 0.0D, -head[10]).normalize();
            middle = new Vec3d(head[3], head[7] - 0.35D, head[11]).add(ahead.scale(0.45D));
            right = new Vec3d(-ahead.zCoord, 0.0D, ahead.xCoord);
            up = ahead.scale(0.77D).addVector(0.0D, 0.64D, 0.0D);
            out = ahead.scale(-0.64D).addVector(0.0D, 0.77D, 0.0D);
            ready[0] = ready[1] = false;
        }

        List<List<GuiButton>> rows = OnScreenKeyboard.layout(screen);

        for (int hand = 0; hand < 2; ++hand)
        {
            float[] h = hands[hand];

            if (h == null)
            {
                continue;
            }

            /* A little in front of the controller, where a fingertip would be */
            Vec3d from = new Vec3d(h[3] - h[2] * 0.04D, h[7] - h[6] * 0.04D, h[11] - h[10] * 0.04D).subtract(middle);
            double depth = from.dotProduct(out);

            if (depth > 0.03D)
            {
                ready[hand] = true;
            }
            else if (ready[hand] && depth <= 0.01D && depth > -0.08D)
            {
                ready[hand] = false;
                double x = from.dotProduct(right) / PX + OnScreenKeyboard.WIDTH / 2.0D;
                double y = OnScreenKeyboard.HEIGHT / 2.0D - from.dotProduct(up) / PX;
                GuiButton key = find(rows, x, y);

                if (key != null)
                {
                    lit = key;
                    litUntil = Minecraft.getSystemTime() + 150L;
                    VR.buzz(hand, 2000);
                    key.playPressSound(mc.getSoundHandler());

                    try
                    {
                        OnScreenKeyboard.tap(screen, key);
                    }
                    catch (IOException e)
                    {
                        throw new RuntimeException(e);
                    }

                    /* Enter may have closed the screen, and Shift changes the keys */
                    return;
                }
            }
        }
    }

    private static GuiButton find(List<List<GuiButton>> rows, double x, double y)
    {
        for (List<GuiButton> row : rows)
        {
            for (GuiButton key : row)
            {
                if (x >= key.xPosition && x < key.xPosition + key.getButtonWidth() && y >= key.yPosition && y < key.yPosition + 20)
                {
                    return key;
                }
            }
        }

        return null;
    }

    /** Drawn in the tracked room's own space. */
    static void draw(Minecraft mc)
    {
        if (middle == null || mc.currentScreen == null)
        {
            return;
        }

        java.nio.FloatBuffer matrix = BufferUtils.createFloatBuffer(16);

        for (Vec3d axis : new Vec3d[] {right.scale(PX), up.scale(-PX), out.scale(PX)})
        {
            matrix.put((float)axis.xCoord).put((float)axis.yCoord).put((float)axis.zCoord).put(0.0F);
        }

        matrix.put((float)middle.xCoord).put((float)middle.yCoord).put((float)middle.zCoord).put(1.0F);
        matrix.flip();
        GlStateManager.pushMatrix();
        GL11.glMultMatrix(matrix);
        GlStateManager.translate(-OnScreenKeyboard.WIDTH / 2.0F, -OnScreenKeyboard.HEIGHT / 2.0F, 0.0F);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.disableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        Gui.drawRect(-4, -4, OnScreenKeyboard.WIDTH + 4, OnScreenKeyboard.HEIGHT + 4, -1073741824);
        boolean flash = Minecraft.getSystemTime() < litUntil;

        for (List<GuiButton> row : OnScreenKeyboard.layout(mc.currentScreen))
        {
            for (GuiButton key : row)
            {
                boolean on = flash && lit != null && lit.xPosition == key.xPosition && lit.yPosition == key.yPosition;
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                key.drawButton(mc, on ? key.xPosition + 1 : -1000, on ? key.yPosition + 1 : -1000);
            }
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableCull();
        GlStateManager.enableDepth();
        GlStateManager.popMatrix();
    }
}
