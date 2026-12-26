package net.minecraft.potion;

public class EffectValues
{
    // Freezing
    public static final int FREEZING_DURATION_TICKS = 60;  // refreshed every second while you are cold
    public static final int FREEZING_DAMAGE_INTERVAL = 40;  // ticks between damage hits
    public static final float FREEZING_DAMAGE = 1.0F;       // half a heart per hit
    public static final int FREEZING_WARM_LIGHT = 10;       // block light at or above this thaws you
    public static final int FREEZING_GRACE_UNPROTECTED_SECONDS = 10;    // exposure time before the effect starts, with no warm armor
    public static final int FREEZING_GRACE_FULL_WARM_SET_SECONDS = 60; // ...with four pieces of leather or diamond
    public static final boolean DEBUG_FREEZING = false; // true prints why you are (or aren't) freezing, once a second
    public static final boolean SNOW_BIOME_FREEZES = false; // false: only blizzards freeze you

    // Thorny / Glass Skin
    public static final float THORNY_CHANCE = 0.5F;
    public static final float GLASS_SKIN_CHANCE = 0.5F;
    public static final int THORNS_DAMAGE_MIN = 1;
    public static final int THORNS_DAMAGE_MAX = 4;

    // Brittle: extra damage taken per level (0.25 = +25%)
    public static final float BRITTLE_EXTRA_PER_LEVEL = 0.25F;

    // Vulnerability: fraction of armor and enchantment protection that still works. 0.0 = none at all.
    public static final float VULNERABILITY_PROTECTION_KEPT = 0.0F;

    // Numbness: how much stored damage each 1.0 of healing removes while numb. 1.0 = 1 to 1.
    public static final float NUMBNESS_HEAL_EFFICIENCY = 1.0F;
}