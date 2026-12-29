package net.minecraft.item;

import javax.annotation.Nullable;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntitySlingshotProjectile;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

public class ItemSlingshot extends Item
{
    /** Ticks to full power. The charge sprites switch at 0, 0.5 and 1.0 of this. */
    public static final int FULL_CHARGE_TICKS = 20;

    /** Letting go before this many ticks just cancels the shot. */
    public static final int MIN_CHARGE_TICKS = 3;

    public ItemSlingshot()
    {
        this.maxStackSize = 1;
        this.setMaxDamage(256);
        this.setCreativeTab(CreativeTabs.COMBAT);

        this.addPropertyOverride(new ResourceLocation("pull"), new IItemPropertyGetter()
        {
            public float apply(ItemStack stack, @Nullable World worldIn, @Nullable EntityLivingBase entityIn)
            {
                if (entityIn == null)
                {
                    return 0.0F;
                }

                ItemStack active = entityIn.getActiveItemStack();
                float pulled = net.minecraft.client.vr.VRGestures.pullOf(entityIn);

                if (pulled >= 0.0F && active == stack)
                {
                    return pulled;
                }

                return active != null && active.getItem() instanceof ItemSlingshot ? (float)(stack.getMaxItemUseDuration() - entityIn.getItemInUseCount()) / (float)ItemSlingshot.FULL_CHARGE_TICKS : 0.0F;
            }
        });

        this.addPropertyOverride(new ResourceLocation("vr"), new IItemPropertyGetter()
        {
            public float apply(ItemStack stack, @Nullable World worldIn, @Nullable EntityLivingBase entityIn)
            {
                return net.minecraft.client.vr.HeldItemPose.inHand ? 1.0F : 0.0F;
            }
        });

        this.addPropertyOverride(new ResourceLocation("pulling"), new IItemPropertyGetter()
        {
            public float apply(ItemStack stack, @Nullable World worldIn, @Nullable EntityLivingBase entityIn)
            {
                return entityIn != null && entityIn.isHandActive() && entityIn.getActiveItemStack() == stack ? 1.0F : 0.0F;
            }
        });
    }

    public EnumAction getItemUseAction(ItemStack stack)
    {
        return EnumAction.BOW; // keeps the bow pose in third person
    }

    public int getMaxItemUseDuration(ItemStack stack)
    {
        return 72000;
    }

    public ActionResult<ItemStack> onItemRightClick(ItemStack itemStackIn, World worldIn, EntityPlayer playerIn, EnumHand hand)
    {
        // Ammo is whatever you are holding in your offhand.
        if (hand != EnumHand.MAIN_HAND || playerIn.getHeldItemOffhand() == null)
        {
            return new ActionResult<ItemStack>(EnumActionResult.FAIL, itemStackIn);
        }

        playerIn.setActiveHand(hand);
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, itemStackIn);
    }

    public void onPlayerStoppedUsing(ItemStack stack, World worldIn, EntityLivingBase entityLiving, int timeLeft)
    {
        if (!(entityLiving instanceof EntityPlayer))
        {
            return;
        }

        EntityPlayer player = (EntityPlayer)entityLiving;
        ItemStack ammo = player.getHeldItemOffhand();
        int charge = this.getMaxItemUseDuration(stack) - timeLeft;

        float draw = player.vrDraw;
        player.vrDraw = -1.0F;

        if (ammo == null || charge < MIN_CHARGE_TICKS || draw >= 0.0F && draw < 0.1F)
        {
            return;
        }

        float power = Math.min(1.0F, (float)charge / (float)FULL_CHARGE_TICKS);

        /* In a headset only the length of the pull counts */
        if (draw >= 0.0F)
        {
            power = draw;
        }

        if (!worldIn.isRemote)
        {
            ItemStack shot = ammo.copy();
            shot.stackSize = 1;

            EntitySlingshotProjectile projectile = new EntitySlingshotProjectile(worldIn, player, shot);
            projectile.setHeadingFromThrower(player, player.rotationPitch, player.rotationYaw, 0.0F, 0.6F + power * 1.6F, 1.0F);
            worldIn.spawnEntityInWorld(projectile);

            if (!player.capabilities.isCreativeMode)
            {
                --ammo.stackSize;

                if (ammo.stackSize <= 0)
                {
                    player.inventory.deleteStack(ammo);
                }

                stack.damageItem(1, player);
            }
        }

        worldIn.playSound((EntityPlayer)null, player.posX, player.posY, player.posZ, SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.NEUTRAL, 0.6F, 1.4F / (itemRand.nextFloat() * 0.4F + 0.8F));
    }
}