package net.minecraft.client.vr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArrow;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemCarrotOnAStick;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemFlintAndSteel;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemShield;
import net.minecraft.item.ItemSlingshot;
import net.minecraft.item.ItemSpyglass;

import org.lwjgl.opengl.GL11;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;

/**
 * How each kind of item sits in your hand. Apart from handled items, the numbers are Vivecraft's for 1.10.2
 * (LGPL, see jopenvr/VIVECRAFT-LICENSE.md). Drawn in the hand's own space, where forward is -z.
 */
public class HeldItemPose
{
    /* The slingshot's size, and how far above the hand its middle sits */
    private static final float SIZE = 0.35F, GRIP = 0.09F;

    /** True while a slingshot is being drawn in a tracked hand. */
    public static boolean inHand;
    /** Set while drawing another player who is pulling a slingshot back. */
    static boolean stretched;

    /** A band from each prong to the pulling hand, given in this hand's own space. */
    static void bands(double x, double y, double z)
    {
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableDepth();
        /* Darker in the dark, like everything else */
        float shade = Math.max(0.15F, net.minecraft.client.Minecraft.getMinecraft().thePlayer.getBrightness(1.0F));
        GlStateManager.color(0.6F * shade, 0.17F * shade, 0.17F * shade, 1.0F);
        GL11.glLineWidth(20.0F);
        GL11.glBegin(GL11.GL_LINES);

        for (int side = -1; side <= 1; side += 2)
        {
            /* The prongs are a quarter of the sprite out from the middle and near its top */
            GL11.glVertex3f(side * 0.25F * SIZE, GRIP + 0.4F * SIZE, 0.04F);
            GL11.glVertex3f((float)x, (float)y, (float)z);
        }

        GL11.glEnd();
        GL11.glLineWidth(1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    static void render(Minecraft mc, net.minecraft.client.entity.AbstractClientPlayer player, ItemStack stack, int hand, boolean wand)
    {
        Item item = stack.getItem();
        int side = hand == 1 ? 1 : -1;

        /* Our arm ends a little further back than Vivecraft's */
        GlStateManager.translate(0.0F, 0.0F, 0.03F);

        if (player.isHandActive() && player.getActiveItemStack() == stack && stack.getItemUseAction() == EnumAction.BLOCK)
        {
            GlStateManager.scale(1.2F, 1.2F, 1.2F);
            GlStateManager.rotate(side * 0.0F, 0.0F, 0.0F, 0.0F);
        }

        if (item instanceof ItemBlock)
        {
            if (mc.getRenderItem().shouldRenderItemIn3D(stack))
            {
                /* A cube on the end of the arm, its underside just below the arm's */
                GlStateManager.translate(0.0F, 0.02F, -0.05F);
                GlStateManager.scale(0.14F, 0.14F, 0.14F);
            }
            else if (((ItemBlock)item).getBlock() == Blocks.TORCH)
            {
                GlStateManager.translate(0.0F, 0.05F, -0.2F);
                GlStateManager.scale(0.6F, 0.6F, 0.6F);
                GlStateManager.rotate(90.0F, 0.0F, 1.0F, 0.0F);
                GlStateManager.rotate(-75.0F, 0.0F, 0.0F, 1.0F);
            }
            else
            {
                flat();
            }
        }
        else if (item instanceof ItemSword || item instanceof ItemFishingRod || item instanceof ItemCarrotOnAStick
                 || item == Items.STICK || item == Items.BONE || item == Items.BLAZE_ROD)
        {
            gripped(false);
        }
        else if (item instanceof ItemTool || item instanceof ItemHoe || item instanceof ItemArrow
                 || item instanceof ItemShears || item instanceof ItemFlintAndSteel)
        {
            gripped(true);
        }
        else if (item instanceof ItemShield)
        {
            GlStateManager.scale(0.4F, 0.4F, 0.4F);
            GlStateManager.rotate(side * 90.0F, 0.0F, 1.0F, 0.0F);
            GlStateManager.translate(0.5F, 0.5F, 0.6F);
        }
      
        else if (item instanceof ItemSlingshot)
        {
            /* Upright in your fist, fork facing where you point. The bands are drawn separately */
            GlStateManager.translate(0.0F, GRIP, 0.0F);
            GlStateManager.scale(SIZE, SIZE, SIZE);
            /* While you pull, the sprite without a string, as the bands are real here */
            inHand = stretched || player == mc.thePlayer && VRGestures.stretching();
            mc.getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.NONE);
            inHand = false;
            return;
        }
        else if (stack.getItemUseAction() == EnumAction.BOW)
        {
            /* Upright, limbs above and below your fist, arrow along where you point */
            GlStateManager.translate(-0.012F, 0.0F, 0.23F);
            GlStateManager.rotate(wand ? 45.0F : 84.4F, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(-90.0F, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(90.0F, 0.0F, 0.0F, 1.0F);
        }
        else
        {
            flat();
        }

        mc.getItemRenderer().renderItemSide(player, stack, ItemCameraTransforms.TransformType.NONE, hand == 0);
    }

    /* How steeply a handle stands up from where your hand points, in degrees */
    private static final float RAISE = 60.0F;
    /* From the middle of the item down its handle to where it's held, and where in your fist that goes */
    private static final float HANDLE = 0.21F, FIST = 0.03F;

    /**
     * Puts the handle through your fist, with the rest rising up and forward. Item pictures run corner to corner,
     * so that diagonal is the handle.
     */
    private static void gripped(boolean turnHead)
    {
        double raise = Math.toRadians(RAISE);
        GlStateManager.translate(0.0F, (float)(Math.sin(raise) * HANDLE), FIST - (float)(Math.cos(raise) * HANDLE));
        GlStateManager.scale(0.6F, 0.6F, 0.6F);
        GlStateManager.rotate(RAISE - 45.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(90.0F, 0.0F, 1.0F, 0.0F);

        if (turnHead)
        {
            /* Over about its handle, so the working edge faces away from you */
            GlStateManager.rotate(180.0F, 1.0F, 1.0F, 0.0F);
        }
    }

    /** Standing upright above the end of the arm, facing you. */
    private static void flat()
    {
        GlStateManager.translate(0.0F, 0.095F, 0.0F);
        GlStateManager.scale(0.14F, 0.14F, 0.14F);
    }
}
