package net.minecraft.client.renderer;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.MathHelper;

/**
 * Isometric (orthographic) camera, partly backported from Mineshot. Opened and controlled by GuiOrthoCamera.
 */
public class OrthoCamera
{
    public static final float DEFAULT_YAW = 45.0F;
    public static final float DEFAULT_PITCH = 35.264F;

    public static boolean enabled;
    public static float yaw = DEFAULT_YAW;
    public static float pitch = DEFAULT_PITCH;
    /** Height of the view in blocks */
    public static float zoom = 48.0F;
    /** How far the view has been moved away from the player, in blocks */
    public static float offsetX;
    public static float offsetZ;
    /** Where the controls want the camera to be. The values above glide toward these. */
    private static float targetYaw = DEFAULT_YAW;
    private static float targetZoom = 48.0F;
    private static float targetX;
    private static float targetZ;
    /** Higher catches up faster */
    private static final float SMOOTHING = 12.0F;
    public static boolean shotRequested;
    /** The requested screenshot is this many times the window size in each direction */
    public static int shotScale = 1;
    public static final int HIGH_QUALITY_SCALE = 4;

    /** Takes a clean picture (no buttons) on the next frame. */
    public static void requestShot(int scale)
    {
        shotScale = scale;
        shotRequested = true;
    }

    /** Back to the standard isometric view, centered on the player. */
    public static void reset()
    {
        yaw = DEFAULT_YAW;
        pitch = DEFAULT_PITCH;
        offsetX = 0.0F;
        offsetZ = 0.0F;
        targetYaw = DEFAULT_YAW;
        targetX = 0.0F;
        targetZ = 0.0F;
        zoom = targetZoom;
        shotRequested = false;
    }

    public static void applyProjection(float aspect, float farPlane)
    {
        float h = zoom * 0.5F;
        float w = h * aspect;
        float clip = Math.max(300.0F, farPlane * 1.5F);
        GlStateManager.ortho((double)(-w), (double)w, (double)(-h), (double)h, (double)(-clip), (double)clip);
    }

    /** Places the camera: tilt, then turn, then slide over to the spot being looked at. */
    public static void applyView(float eyeHeight)
    {
        GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(yaw + 180.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.translate(-offsetX, -eyeHeight, -offsetZ);
    }

    /** Glides toward where the controls point. Called once per frame. */
    public static void animate(float seconds)
    {
        float amount = 1.0F - (float)Math.exp((double)(-SMOOTHING * seconds));
        yaw += (targetYaw - yaw) * amount;
        zoom += (targetZoom - zoom) * amount;
        offsetX += (targetX - offsetX) * amount;
        offsetZ += (targetZ - offsetZ) * amount;
    }

    /** Moves the view. right and up are -1, 0 or 1 and mean directions as seen on screen. */
    public static void move(Minecraft mc, int right, int up, float seconds)
    {
        float step = zoom * 0.4F * seconds;
        pan(mc, (float)right * step, (float)up * step);
    }

    /** Moves the view so that the ground follows the mouse. The distances are in screen pixels out of viewHeight. */
    public static void drag(Minecraft mc, int dx, int dy, int viewHeight)
    {
        float blocksPerPixel = zoom / (float)viewHeight;
        // the ground looks squashed up and down when seen at a slant (limited so a flat view doesn't race off)
        float slant = Math.max(0.5F, MathHelper.sin(pitch * (float)Math.PI / 180.0F));
        pan(mc, (float)(-dx) * blocksPerPixel, (float)dy * blocksPerPixel / slant);
    }

    /** Moves the view over the ground by a number of blocks to the right and up, as seen on screen. */
    private static void pan(Minecraft mc, float right, float up)
    {
        float angle = (yaw + 180.0F) * (float)Math.PI / 180.0F;
        float sin = MathHelper.sin(angle);
        float cos = MathHelper.cos(angle);
        float limit = (float)(mc.gameSettings.renderDistanceChunks * 16);
        targetX = MathHelper.clamp_float(targetX + cos * right + sin * up, -limit, limit);
        targetZ = MathHelper.clamp_float(targetZ + sin * right - cos * up, -limit, limit);
    }

    public static void turn(float degrees)
    {
        targetYaw += degrees;

        // keep the numbers small without making the camera spin the long way round
        if (Math.abs(targetYaw) >= 720.0F)
        {
            float full = targetYaw > 0.0F ? 360.0F : -360.0F;
            targetYaw -= full;
            yaw -= full;
        }
    }

    /** scroll is positive to zoom in */
    public static void zoomBy(int scroll)
    {
        targetZoom = MathHelper.clamp_float(scroll > 0 ? targetZoom * 0.9F : targetZoom / 0.9F, 8.0F, 512.0F);
    }
}
