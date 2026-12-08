package net.minecraft.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;

public class BerryEffectTable
{
    /** Shared by every berry, jam and raisin, so you can't chain-eat or swap colors to skip it. */
    public static final int COOLDOWN_TICKS = 100;

    public static void startCooldown(EntityPlayer player)
    {
    	Item[][] groups = new Item[][] {Items.BERRIES_BY_COLOR, Items.JAM_BY_COLOR, Items.RAISIN_JAM_BY_COLOR, Items.RAISINS_BY_COLOR};

        for (Item[] group : groups)
        {
            for (Item item : group)
            {
                if (item != null)
                {
                    player.getCooldownTracker().setCooldown(item, COOLDOWN_TICKS);
                }
            }
        }
    }

    /** second = false gives the berry's first effect, true gives the flipped (second) effect. */
    public static void apply(EntityPlayer player, EnumDyeColor color, boolean second, int levelBonus, float timeMultiplier)
    {
        if (second)
        {
            applySecond(player, color, levelBonus, timeMultiplier);
        }
        else
        {
            applyFirst(player, color, levelBonus, timeMultiplier);
        }
    }

    private static void applyFirst(EntityPlayer player, EnumDyeColor color, int bonus, float mult)
    {
        switch (color)
        {
            case ORANGE: // sets you on fire
                player.setFire(Math.max(1, Math.round(5.0F * mult)));
                break;
            case BLUE:
                give(player, MobEffects.REGENERATION, 10, 0, bonus, mult);
                break;
            case YELLOW:
                give(player, MobEffects.HASTE, 30, 0, bonus, mult);
                break;
            case GRAY:
                give(player, MobEffects.SPEED, 30, 0, bonus, mult);
                break;
            case SILVER:
                give(player, MobEffects.WEAKNESS, 30, 0, bonus, mult);
                break;
            case BLACK: // wither III
                give(player, MobEffects.WITHER, 3, 2, bonus, mult);
                break;
            case PINK:
                give(player, MobEffects.BLINDNESS, 10, 0, bonus, mult);
                break;
            case CYAN:
                give(player, MobEffects.WATER_BREATHING, 60, 0, bonus, mult);
                break;
            case BROWN:
                give(player, MobEffects.RESISTANCE, 30, 0, bonus, mult);
                break;
            case LIME: // instant damage: 6 HP, doubled per extra level
                player.attackEntityFrom(DamageSource.magic, 6.0F * (float)(1 << bonus));
                break;
            case GREEN:
                give(player, MobEffects.JUMP_BOOST, 30, 0, bonus, mult);
                break;
            case WHITE:
                give(player, MobEffects.NUMBNESS, 10, 0, bonus, mult);
                break;
            case MAGENTA:
                give(player, MobEffects.THORNY, 30, 0, bonus, mult);
                break;
            default: // red: nothing. light blue (slow falling) and purple: not added yet.
                break;
        }
    }

    private static void applySecond(EntityPlayer player, EnumDyeColor color, int bonus, float mult)
    {
        switch (color)
        {
            case ORANGE:
                give(player, MobEffects.FIRE_RESISTANCE, 60, 0, bonus, mult);
                break;
            case BLUE:
                give(player, MobEffects.POISON, 10, 0, bonus, mult);
                break;
            case YELLOW:
                give(player, MobEffects.MINING_FATIGUE, 30, 0, bonus, mult);
                break;
            case GRAY:
                give(player, MobEffects.SLOWNESS, 30, 0, bonus, mult);
                break;
            case SILVER:
                give(player, MobEffects.STRENGTH, 30, 0, bonus, mult);
                break;
            case BLACK: // regeneration III
                give(player, MobEffects.REGENERATION, 10, 2, bonus, mult);
                break;
            case PINK:
                give(player, MobEffects.NIGHT_VISION, 60, 0, bonus, mult);
                break;
            case LIGHT_BLUE:
                give(player, MobEffects.LEVITATION, 8, 0, bonus, mult);
                break;
            case BROWN:
                give(player, MobEffects.BRITTLE, 30, 0, bonus, mult);
                break;
            case LIME: // instant health
                player.heal(6.0F * (float)(1 << bonus));
                break;
            case GREEN:
                give(player, MobEffects.ENCUMBERED, 30, 0, bonus, mult);
                break;
            case WHITE:
                give(player, MobEffects.VULNERABILITY, 30, 0, bonus, mult);
                break;
            case MAGENTA:
                give(player, MobEffects.GLASS_SKIN, 30, 0, bonus, mult);
                break;
            default: // cyan (gilled) and purple: not added yet. Red has none.
                break;
        }
    }

    private static void give(EntityPlayer player, Potion potion, int seconds, int amplifier, int levelBonus, float timeMultiplier)
    {
        player.addPotionEffect(new PotionEffect(potion, Math.round((float)seconds * 20.0F * timeMultiplier), amplifier + levelBonus));
    }
}