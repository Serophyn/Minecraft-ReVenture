package net.minecraft.potion;

import java.util.Random;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.StormWeather;
import net.minecraft.world.World;

public class BerryEffects
{
    /* ---------------- Freezing ---------------- */

    /** Called every tick from EntityPlayer.onUpdate. Checks once a second, server side only. */
	/** Called every tick from EntityPlayer.onUpdate. Checks once a second, server side only. */
	public static void tickFreezing(EntityPlayer player)
	{
	    World world = player.worldObj;

	    if (world.isRemote || player.ticksExisted % 20 != 0 || player.isSpectator())
	    {
	        return;
	    }

	    // Creative players are immune, and lose any freezing they already had.
	    if (player.capabilities.isCreativeMode)
	    {
	        player.removePotionEffect(MobEffects.FREEZING);
	        player.freezeExposure = 0;
	        return;
	    }

	    // Damage over time lives here, not in the potion, so refreshing the effect never resets its timer.
	    if (player.isPotionActive(MobEffects.FREEZING) && player.ticksExisted % EffectValues.FREEZING_DAMAGE_INTERVAL == 0)
	    {
	        player.attackEntityFrom(DamageSource.freeze, EffectValues.FREEZING_DAMAGE);
	    }

	    BlockPos pos = new BlockPos(player.posX, player.posY + 0.5D, player.posZ);

	    // Warm enough (torch, fire, lava, furnace...): thaw out.
	    if (world.getLightFor(EnumSkyBlock.BLOCK, pos) >= EffectValues.FREEZING_WARM_LIGHT)
	    {
	        player.removePotionEffect(MobEffects.FREEZING);
	        player.freezeExposure = 0;
	        return;
	    }

	    boolean outside = world.canSeeSky(pos);
	    boolean blizzard = inBlizzard(world, pos);
	    boolean snowBiome = world.getBiomeGenForCoords(pos).isSnowyBiome();
	    int warm = countWarmArmor(player);

	    // Plain freezing: only real snow biomes, only without any warm armor. A blizzard gets everyone, warm armor just takes longer.
	    boolean exposed = blizzard || (EffectValues.SNOW_BIOME_FREEZES && snowBiome && outside && warm == 0);

	    if (EffectValues.DEBUG_FREEZING)
	    {
	        System.out.println("[Freezing] blizzard=" + blizzard + " snowBiome=" + snowBiome + " outside=" + outside + " warmArmor=" + warm + " exposed=" + exposed + " exposure=" + player.freezeExposure);
	    }

	    if (!exposed)
	    {
	        player.freezeExposure = Math.max(0, player.freezeExposure - 40);
	        return;
	    }

	    player.freezeExposure += 20;

	    int graceSeconds = EffectValues.FREEZING_GRACE_UNPROTECTED_SECONDS
	        + (EffectValues.FREEZING_GRACE_FULL_WARM_SET_SECONDS - EffectValues.FREEZING_GRACE_UNPROTECTED_SECONDS) * warm / 4;

	    if (player.freezeExposure >= graceSeconds * 20)
	    {
	        player.addPotionEffect(new PotionEffect(MobEffects.FREEZING, EffectValues.FREEZING_DURATION_TICKS, 0, false, true));
	    }
	}	
	
	/** Outside in a blizzard. Uses canSeeSky, so standing under a tree or a roof still thaws you. */
	private static boolean inBlizzard(World world, BlockPos pos)
	{
	    return StormWeather.getType(world, pos) == StormWeather.Type.BLIZZARD && world.canSeeSky(pos);
	}

	/** Leather and diamond count as warm. Iron, chainmail, gold and copper are metal and just conduct the cold. */
	private static int countWarmArmor(EntityPlayer player)
	{
	    int count = 0;

	    for (ItemStack piece : player.inventory.armorInventory)
	    {
	        if (piece != null && piece.getItem() instanceof ItemArmor)
	        {
	            ItemArmor.ArmorMaterial material = ((ItemArmor)piece.getItem()).getArmorMaterial();

	            if (material == ItemArmor.ArmorMaterial.LEATHER || material == ItemArmor.ArmorMaterial.DIAMOND)
	            {
	                ++count;
	            }
	        }
	    }

	    return count;
	}

    /* ---------------- Thorny / Glass Skin ---------------- */

    /** Called from EnchantmentHelper.applyThornEnchantments (melee hits only, like the real enchantment). */
    public static void applyThornEffects(EntityLivingBase victim, Entity attacker)
    {
        if (victim == null || attacker == null || victim.worldObj.isRemote)
        {
            return;
        }

        Random rand = victim.getRNG();

        // Thorny: whoever hit you takes thorns damage.
        if (victim.isPotionActive(MobEffects.THORNY) && rand.nextFloat() < EffectValues.THORNY_CHANCE)
        {
            attacker.attackEntityFrom(DamageSource.causeThornsDamage(victim), thornsDamage(rand));
        }

        // Glass Skin: you take thorns damage for hitting anything.
        if (attacker instanceof EntityLivingBase && ((EntityLivingBase)attacker).isPotionActive(MobEffects.GLASS_SKIN) && rand.nextFloat() < EffectValues.GLASS_SKIN_CHANCE)
        {
            attacker.attackEntityFrom(DamageSource.causeThornsDamage(victim), thornsDamage(rand));
        }
    }

    private static float thornsDamage(Random rand)
    {
        return (float)(EffectValues.THORNS_DAMAGE_MIN + rand.nextInt(EffectValues.THORNS_DAMAGE_MAX - EffectValues.THORNS_DAMAGE_MIN + 1));
    }

    /* ---------------- Vulnerability / Brittle ---------------- */

    /** Vulnerability: keeps only a fraction of whatever armor or enchantments absorbed. */
    public static float scaleProtection(EntityLivingBase entity, float before, float after)
    {
        if (!entity.isPotionActive(MobEffects.VULNERABILITY))
        {
            return after;
        }

        return before - (before - after) * EffectValues.VULNERABILITY_PROTECTION_KEPT;
    }

    /** Brittle: take extra damage. */
    public static float applyBrittle(EntityLivingBase entity, float damage)
    {
        PotionEffect effect = entity.getActivePotionEffect(MobEffects.BRITTLE);

        if (effect == null)
        {
            return damage;
        }

        return damage * (1.0F + EffectValues.BRITTLE_EXTRA_PER_LEVEL * (float)(effect.getAmplifier() + 1));
    }

    /* ---------------- Numbness ---------------- */

    /** Returns true if the damage was swallowed into the stored pool instead of hurting you. */
    public static boolean absorbNumbness(EntityLivingBase entity, DamageSource source, float damage)
    {
        if (damage <= 0.0F || !entity.isPotionActive(MobEffects.NUMBNESS) || source == DamageSource.outOfWorld || source == DamageSource.numbnessEnd)
        {
            return false;
        }

        entity.numbnessStoredDamage += damage;
        return true;
    }

    public static boolean hasNumbnessDebt(EntityLivingBase entity)
    {
        return entity.isPotionActive(MobEffects.NUMBNESS) && entity.numbnessStoredDamage > 0.0F;
    }

    /** Healing (saturation regen, regeneration...) pays down stored damage first. Returns the healing left over. */
    public static float payDownNumbness(EntityLivingBase entity, float healAmount)
    {
        if (healAmount <= 0.0F || EffectValues.NUMBNESS_HEAL_EFFICIENCY <= 0.0F || !hasNumbnessDebt(entity))
        {
            return healAmount;
        }

        float paid = Math.min(entity.numbnessStoredDamage, healAmount * EffectValues.NUMBNESS_HEAL_EFFICIENCY);
        entity.numbnessStoredDamage -= paid;
        return healAmount - paid / EffectValues.NUMBNESS_HEAL_EFFICIENCY;
    }

    /** The effect ended: everything you stored lands at once. */
    public static void releaseNumbness(EntityLivingBase entity)
    {
        float stored = entity.numbnessStoredDamage;
        entity.numbnessStoredDamage = 0.0F;

        if (stored > 0.0F && !entity.worldObj.isRemote)
        {
            entity.hurtResistantTime = 0; // make sure invulnerability frames don't eat part of it
            entity.attackEntityFrom(DamageSource.numbnessEnd, stored);
        }
    }
}