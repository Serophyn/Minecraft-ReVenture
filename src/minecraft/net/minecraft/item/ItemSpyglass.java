package net.minecraft.item;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class ItemSpyglass extends Item
{
    public static float zoomMultiplier = 0.2F;

    public ItemSpyglass()
    {
        this.maxStackSize = 1;
        this.setCreativeTab(CreativeTabs.TOOLS);
    }
    /** True if the main-hand arm should be raised for zooming, false for the off-hand arm. */
    public static boolean zoomsWithMainHand(EntityPlayer player)
    {
        // Right-click use: raise whichever hand is actually using the spyglass.
        if (player.isHandActive() && player.getActiveItemStack() != null && player.getActiveItemStack().getItem() instanceof ItemSpyglass)
        {
            return player.getActiveHand() == EnumHand.MAIN_HAND;
        }

        // Hotkey: the main hand if it holds a spyglass, otherwise the off hand (where the visual spyglass is drawn).
        ItemStack main = player.getHeldItemMainhand();
        return main != null && main.getItem() instanceof ItemSpyglass;
    }

    /** True while right-click-holding a spyglass OR holding the zoom hotkey with a spyglass in your inventory. */
    public static boolean isUsingSpyglass(EntityPlayer player)
    {
        if (player == null)
        {
            return false;
        }

        /* In a headset you look through the lens of the one in your hand instead */
        if (player == net.minecraft.client.Minecraft.getMinecraft().thePlayer && net.minecraft.client.vr.VR.isActive())
        {
            return false;
        }

        if (player.isHandActive() && player.getActiveItemStack() != null && player.getActiveItemStack().getItem() instanceof ItemSpyglass)
        {
            return true;
        }

        return isKeyZooming(player);
    }

    /** Hotkey held, no GUI open, spyglass anywhere in the inventory. Local player only. */
    private static boolean isKeyZooming(EntityPlayer player)
    {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        return player == mc.thePlayer && mc.currentScreen == null && mc.gameSettings.keyBindSpyglass.isKeyDown() && findSpyglass(player) != null;
    }

    /** First spyglass in the hotbar, main inventory or offhand, or null. */
    public static ItemStack findSpyglass(EntityPlayer player)
    {
        for (ItemStack stack : player.inventory.mainInventory)
        {
            if (stack != null && stack.getItem() instanceof ItemSpyglass)
            {
                return stack;
            }
        }

        for (ItemStack stack : player.inventory.offHandInventory)
        {
            if (stack != null && stack.getItem() instanceof ItemSpyglass)
            {
                return stack;
            }
        }

        return null;
    }

    /** What to draw in the offhand (third person only). Local player while zooming: a carried spyglass. Otherwise the real offhand item. */
    public static ItemStack getVisualOffhand(EntityLivingBase entity)
    {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();

        if (entity != mc.thePlayer || !(entity instanceof EntityPlayer))
        {
            return entity.getHeldItemOffhand();
        }

        EntityPlayer player = (EntityPlayer)entity;
        ItemStack main = player.getHeldItemMainhand();

        if (main != null && main.getItem() instanceof ItemSpyglass)
        {
            return player.getHeldItemOffhand();
        }

        if (!isUsingSpyglass(player))
        {
            return player.getHeldItemOffhand();
        }

        ItemStack spyglass = findSpyglass(player);
        return spyglass != null ? spyglass : player.getHeldItemOffhand();
    }

    public static void adjustZoom(int wheelDelta)
    {
        if (wheelDelta > 0)
        {
            zoomMultiplier -= 0.04F;
        }
        else if (wheelDelta < 0)
        {
            zoomMultiplier += 0.04F;
        }

        zoomMultiplier = MathHelper.clamp_float(zoomMultiplier, 0.05F, 0.5F);
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack)
    {
        return 72000;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(ItemStack itemStackIn, World worldIn, EntityPlayer playerIn, EnumHand hand)
    {
        zoomMultiplier = 0.2F;
        playerIn.setActiveHand(hand);
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, itemStackIn);
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World worldIn, EntityLivingBase entityLiving, int timeLeft)
    {
        if (worldIn.isRemote)
        {
            net.minecraft.client.Minecraft.getMinecraft().renderGlobal.setDisplayListEntitiesDirty();
        }
    }
}