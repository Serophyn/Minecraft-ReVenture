package net.minecraft.client.vr;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.item.ItemSpyglass;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

/** A spyglass you hold up to your eye. Pull the wide front half out with your other hand to zoom in. */
public class Spyglass
{
    /** True while the view through the lens is being drawn. */
    public static boolean rendering;
    /** The field of view for that drawing, in degrees. */
    public static float fov;

    /* Metres to one pixel of the model */
    private static final float PX = 0.028F;
    /* The position files go from spyglass_3d to spyglass6, half a pixel apart */
    private static final float STEP = 0.5F * PX;
    private static final float LONGEST_SLIDE = 6.0F * STEP;
    /* The tube passes just beyond the end of your arm, a little high, with the eyepiece this far back along it */
    private static final float HOLD_UP = 0.04F, HOLD_AHEAD = 0.02F, BACK = 0.11F;
    private static final ResourceLocation FRAME = new ResourceLocation("textures/misc/spyglass_scope.png");

    private static Framebuffer lens;
    private static float slide;
    private static int holder = -1;
    private static boolean sliding, gripWas, ready;
    private static double slideFrom;
    private static float slideBefore;
    private static int click;

    static boolean is(ItemStack stack)
    {
        return stack != null && stack.getItem() instanceof ItemSpyglass;
    }

    /** True for the hand that is pulling on the front half, so its buttons do nothing else. */
    public static boolean claims(int hand)
    {
        return sliding && hand == 1 - holder;
    }

    static boolean inRightHand()
    {
        return holder == 1;
    }

    /** Once a frame, before the eyes are drawn: moves the front half, then draws what the lens sees. */
    static void frame(Minecraft mc, float partialTicks)
    {
        EntityPlayerSP player = mc.thePlayer;
        ready = false;
        holder = player == null || mc.currentScreen != null || player.isSpectator() ? -1
                : (is(player.getHeldItemMainhand()) ? 1 : (is(player.getHeldItemOffhand()) ? 0 : -1));

        if (holder < 0)
        {
            sliding = false;
            return;
        }

        pull();
        Vec3d[] at = VR.hand(player, partialTicks, holder);

        Vec3d up = VR.handUp(player, holder);

        if (at == null || up == null)
        {
            return;
        }

        /* Only drawn near your face, as it costs a whole extra view of the world */
        Vec3d head = player.getPositionEyes(partialTicks).add(VR.headOffset(player));

        /* The tube angles down from the way your hand points, so raising your hand to your face levels it */
        double tilt = tilt();
        Vec3d eyepiece = at[0].add(up.scale(eyeUp())).subtract(at[1].scale(eyeBack()));

        if (eyepiece.distanceTo(head) > 0.35D)
        {
            return;
        }

        fov = 35.0F - 5.0F * stage();
        look(mc, player, at[1].scale(Math.cos(tilt)).subtract(up.scale(Math.sin(tilt))).normalize(), partialTicks);
        ready = true;
    }

    /** Grip or trigger on the front half with the free hand, then move along the tube. */
    private static void pull()
    {
        int other = 1 - holder;
        Vec3d[] main = VR.roomHand(holder);
        Vec3d[] free = VR.roomHand(other);
        boolean grip = VR.buttons[other][1] || VR.buttons[other][4] || VR.trigger[other] > 0.5F;

        Vec3d up = VR.roomHandUp(holder);

        if (main == null || free == null || up == null || !grip)
        {
            sliding = false;
        }
        else
        {
            Vec3d apart = free[0].subtract(main[0]);
            Vec3d way = main[1].scale(Math.cos(tilt())).subtract(up.scale(Math.sin(tilt()))).normalize();
            double along = apart.dotProduct(way);
            Vec3d front = up.scale(eyeUp()).subtract(main[1].scale(eyeBack())).add(way.scale(9.5D * PX + slide));

            if (!sliding && !gripWas && apart.distanceTo(front) < 0.18D)
            {
                sliding = true;
                slideFrom = along;
                slideBefore = slide;
                VR.buzz(other, 1500);
            }

            if (sliding)
            {
                slide = MathHelper.clamp_float(slideBefore + (float)(along - slideFrom), 0.0F, LONGEST_SLIDE);
                int now = stage();

                if (now != click)
                {
                    click = now;
                    VR.buzz(other, 700);
                }
            }
        }

        gripWas = grip;
    }

    private static void look(Minecraft mc, EntityPlayerSP player, Vec3d way, float partialTicks)
    {
        if (lens == null)
        {
            lens = new Framebuffer(512, 512, true);
        }

        float yaw = player.rotationYaw, pitch = player.rotationPitch, lastYaw = player.prevRotationYaw, lastPitch = player.prevRotationPitch;
        int width = mc.displayWidth, height = mc.displayHeight;
        Framebuffer before = mc.getFramebuffer();

        try
        {
            rendering = true;
            player.rotationYaw = player.prevRotationYaw = (float)Math.toDegrees(Math.atan2(-way.xCoord, way.zCoord));
            player.rotationPitch = player.prevRotationPitch = (float)-Math.toDegrees(Math.asin(MathHelper.clamp_double(way.yCoord, -1.0D, 1.0D)));
            mc.displayWidth = mc.displayHeight = 512;
            mc.setFramebuffer(lens);
            lens.bindFramebuffer(true);
            GlStateManager.clear(16640);
            mc.entityRenderer.renderWorld(partialTicks, System.nanoTime() + 4000000L);
        }
        finally
        {
            rendering = false;
            player.rotationYaw = yaw;
            player.rotationPitch = pitch;
            player.prevRotationYaw = lastYaw;
            player.prevRotationPitch = lastPitch;
            mc.displayWidth = width;
            mc.displayHeight = height;
            mc.setFramebuffer(before);
            before.bindFramebuffer(true);
        }
    }

    /** Which of the seven position files the front half is at. */
    static int stage()
    {
        return Math.round(slide / STEP);
    }

    private static double tilt()
    {
        return Math.toRadians(VR.spyglassAngle());
    }

    /** Where the eyepiece is from your hand: above it, and behind it. */
    private static double eyeUp()
    {
        return HOLD_UP + BACK * Math.sin(tilt());
    }

    private static double eyeBack()
    {
        return BACK * Math.cos(tilt()) - HOLD_AHEAD;
    }

    /** Moves to the eyepiece, with z running down the tube and y toward the top of your view through it. */
    private static void toEyepiece()
    {
        GlStateManager.translate(0.0F, (float)eyeUp(), (float)eyeBack());
        GlStateManager.rotate(180.0F - VR.spyglassAngle(), 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(180.0F, 0.0F, 0.0F, 1.0F);
    }

    /** The model for a stage. Its tube runs along z, starting a pixel in and a pixel above the floor of the block. */
    private static void tube(Minecraft mc, ItemStack held, int model)
    {
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 7.0F * PX, 7.0F * PX);
        GlStateManager.scale(16.0F * PX, 16.0F * PX, 16.0F * PX);
        mc.getRenderItem().renderItem(new ItemStack(held.getItem(), 1, model), ItemCameraTransforms.TransformType.NONE);
        GlStateManager.popMatrix();
    }

    /** Someone else's spyglass, in their hand. */
    static void drawModel(Minecraft mc, ItemStack held, int model)
    {
        GlStateManager.pushMatrix();
        toEyepiece();
        tube(mc, held, model);
        GlStateManager.popMatrix();
    }

    /** Drawn in the holding hand's own space, where forward is -z. */
    static void draw(Minecraft mc, int hand)
    {
        ItemStack held = hand == 1 ? mc.thePlayer.getHeldItemMainhand() : mc.thePlayer.getHeldItemOffhand();
        GlStateManager.enableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        /* Lit like your arm, or it glows in the dark */
        int light = mc.theWorld.getCombinedLight(new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + (double)mc.thePlayer.getEyeHeight(), mc.thePlayer.posZ), 0);
        mc.entityRenderer.enableLightmap();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)(light % 65536), (float)(light / 65536));
        RenderHelper.enableStandardItemLighting();

        GlStateManager.pushMatrix();
        toEyepiece();
        tube(mc, held, 1 + (hand == holder ? stage() : 0));
        RenderHelper.disableStandardItemLighting();

        if (ready && hand == holder)
        {
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.disableAlpha();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            /* A square the size of the eyepiece: what the lens sees, then the scope's frame over it */
            GlStateManager.disableBlend();
            /* The view through the lens already has the world's light in it */
            mc.entityRenderer.disableLightmap();
            lens.bindFramebufferTexture();
            square(-0.001F, false);
            mc.entityRenderer.enableLightmap();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            mc.getTextureManager().bindTexture(FRAME);
            square(-0.0015F, true);
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableCull();
        }

        GlStateManager.popMatrix();
        mc.entityRenderer.disableLightmap();
    }

    /** A picture's first row is at the top, a framebuffer's is at the bottom. */
    private static void square(float z, boolean picture)
    {
        float[][] corner = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        GL11.glBegin(GL11.GL_QUADS);

        for (float[] c : corner)
        {
            GL11.glTexCoord2f(1.0F - c[0], picture ? 1.0F - c[1] : c[1]);
            GL11.glVertex3f((c[0] * 2.0F - 1.0F) * PX, (c[1] * 2.0F - 1.0F) * PX, z);
        }

        GL11.glEnd();
    }
}
