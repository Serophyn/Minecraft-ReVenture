package net.minecraft.item;

import net.minecraft.entity.EntityLivingBase;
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

    /** second = false gives the berry's first effect, true gives the flipped (second) effect. Works on any living thing. */
    public static void apply(EntityLivingBase target, EnumDyeColor color, boolean second, int levelBonus, float timeMultiplier)
    {
        if (second)
        {
            applySecond(target, color, levelBonus, timeMultiplier);
        }
        else
        {
            applyFirst(target, color, levelBonus, timeMultiplier);
        }
    }

    private static void applyFirst(EntityLivingBase target, EnumDyeColor color, int bonus, float mult)
    {
        switch (color)
        {
            case ORANGE: // sets you on fire
                target.setFire(Math.max(1, Math.round(5.0F * mult)));
                break;
            case BLUE:
                give(target, MobEffects.REGENERATION, 10, 0, bonus, mult);
                break;
            case YELLOW:
                give(target, MobEffects.HASTE, 30, 0, bonus, mult);
                break;
            case GRAY:
                give(target, MobEffects.SPEED, 30, 0, bonus, mult);
                break;
            case SILVER:
                give(target, MobEffects.WEAKNESS, 30, 0, bonus, mult);
                break;
            case BLACK: // wither III
                give(target, MobEffects.WITHER, 3, 2, bonus, mult);
                break;
            case PINK:
                give(target, MobEffects.BLINDNESS, 10, 0, bonus, mult);
                break;
            case CYAN:
                give(target, MobEffects.WATER_BREATHING, 60, 0, bonus, mult);
                break;
            case BROWN:
                give(target, MobEffects.RESISTANCE, 30, 0, bonus, mult);
                break;
            case LIME: // instant damage: 6 HP, doubled per extra level
                target.attackEntityFrom(DamageSource.magic, 6.0F * (float)(1 << bonus));
                break;
            case GREEN:
                give(target, MobEffects.JUMP_BOOST, 30, 0, bonus, mult);
                break;
            case WHITE:
                give(target, MobEffects.NUMBNESS, 10, 0, bonus, mult);
                break;
            case MAGENTA:
                give(target, MobEffects.THORNY, 30, 0, bonus, mult);
                break;
            default: // red: nothing. light blue (slow falling) and purple: not added yet.
                break;
        }
    }

    private static void applySecond(EntityLivingBase target, EnumDyeColor color, int bonus, float mult)
    {
        switch (color)
        {
            case ORANGE:
                give(target, MobEffects.FIRE_RESISTANCE, 60, 0, bonus, mult);
                break;
            case BLUE:
                give(target, MobEffects.POISON, 10, 0, bonus, mult);
                break;
            case YELLOW:
                give(target, MobEffects.MINING_FATIGUE, 30, 0, bonus, mult);
                break;
            case GRAY:
                give(target, MobEffects.SLOWNESS, 30, 0, bonus, mult);
                break;
            case SILVER:
                give(target, MobEffects.STRENGTH, 30, 0, bonus, mult);
                break;
            case BLACK: // regeneration III
                give(target, MobEffects.REGENERATION, 10, 2, bonus, mult);
                break;
            case PINK:
                give(target, MobEffects.NIGHT_VISION, 60, 0, bonus, mult);
                break;
            case LIGHT_BLUE:
                give(target, MobEffects.LEVITATION, 8, 0, bonus, mult);
                break;
            case BROWN:
                give(target, MobEffects.BRITTLE, 30, 0, bonus, mult);
                break;
            case LIME: // instant health
                target.heal(6.0F * (float)(1 << bonus));
                break;
            case GREEN:
                give(target, MobEffects.ENCUMBERED, 30, 0, bonus, mult);
                break;
            case WHITE:
                give(target, MobEffects.VULNERABILITY, 30, 0, bonus, mult);
                break;
            case MAGENTA:
                give(target, MobEffects.GLASS_SKIN, 30, 0, bonus, mult);
                break;
            default: // cyan (gilled) and purple: not added yet. Red has none.
                break;
        }
    }

    private static void give(EntityLivingBase target, Potion potion, int seconds, int amplifier, int levelBonus, float timeMultiplier)
    {
        target.addPotionEffect(new PotionEffect(potion, Math.round((float)seconds * 20.0F * timeMultiplier), amplifier + levelBonus));
    }
}