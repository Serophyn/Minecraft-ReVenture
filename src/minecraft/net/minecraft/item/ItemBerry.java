package net.minecraft.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.init.Items;

public class ItemBerry extends ItemFood
{
    private final EnumDyeColor color;
    private static final int BERRY_COOLDOWN_TICKS = 100; // 5 seconds shared between ALL berries

    public ItemBerry(EnumDyeColor color)
    {
        super(2, 0.3F, false);
        this.color = color;
        this.setAlwaysEdible(); // can be eaten when your hunger bar is full
    }

    protected void onFoodEaten(ItemStack stack, World worldIn, EntityPlayer player)
    {
        super.onFoodEaten(stack, worldIn, player);
        
        for (Item berry : Items.BERRIES_BY_COLOR)
        {
            if (berry != null)
            {
                player.getCooldownTracker().setCooldown(berry, BERRY_COOLDOWN_TICKS);
            }
        }

        if (worldIn.isRemote)
        {
            return;
        }

        switch (this.color)
        {
            case ORANGE: // sets you on fire
                player.setFire(5);
                break;
            case BLUE: // regeneration
                give(player, MobEffects.REGENERATION, 10, 0);
                break;
            case YELLOW: // haste
                give(player, MobEffects.HASTE, 30, 0);
                break;
            case GRAY: // speed
                give(player, MobEffects.SPEED, 30, 0);
                break;
            case SILVER: // weakness
                give(player, MobEffects.WEAKNESS, 30, 0);
                break;
            case BLACK: // wither 3 (amplifier 2), kept short because it hurts a lot
                give(player, MobEffects.WITHER, 3, 2);
                break;
            case PINK: // blindness
                give(player, MobEffects.BLINDNESS, 10, 0);
                break;
            case CYAN: // water breathing
                give(player, MobEffects.WATER_BREATHING, 60, 0);
                break;
            case BROWN: // resistance
                give(player, MobEffects.RESISTANCE, 30, 0);
                break;
            case LIME: // instant damage (same as Instant Damage I: 3 hearts)
                player.attackEntityFrom(DamageSource.magic, 6.0F);
                break;
            case GREEN: // jump boost
                give(player, MobEffects.JUMP_BOOST, 30, 0);
                break;
            default:
            case WHITE: // numbness
                give(player, MobEffects.NUMBNESS, 10, 0);
                break;
            case MAGENTA: // thorny
                give(player, MobEffects.THORNY, 30, 0);
                break;
                // red: nothing.
        }
    }

    private static void give(EntityPlayer player, Potion potion, int seconds, int amplifier)
    {
        player.addPotionEffect(new PotionEffect(potion, seconds * 20, amplifier));
    }
}