package net.minecraft.item;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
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
            case PURPLE: // teleports you to where you are looking (25 blocks), 10% chance of another dimension
                purpleLookTeleport(target);
                break;
            default: // red: nothing. light blue (slow falling): not added yet.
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
            case PURPLE: // teleports you 25 blocks up
                purpleUpTeleport(target);
                break;
            default: // cyan (gilled): not added yet. Red has none.
                break;
        }
    }

    /* ---------------- Purple ---------------- */

    public static final double PURPLE_RANGE = 25.0D;
    public static final int PURPLE_UP_BLOCKS = 25;
    public static final float PURPLE_DIMENSION_CHANCE = 0.10F;

    private static boolean hasRoom(World world, BlockPos pos)
    {
        return pos.getY() > 0 && pos.getY() < 254 && world.isAirBlock(pos) && world.isAirBlock(pos.up());
    }

    private static void moveTo(EntityLivingBase target, double x, double y, double z)
    {
        World world = target.worldObj;
        world.playSound(null, target.posX, target.posY, target.posZ, SoundEvents.ENTITY_ENDERMEN_TELEPORT, SoundCategory.PLAYERS, 1.0F, 1.0F);
        target.fallDistance = 0.0F;
        target.setPositionAndUpdate(x, y, z);
        world.playSound(null, x, y, z, SoundEvents.ENTITY_ENDERMEN_TELEPORT, SoundCategory.PLAYERS, 1.0F, 1.0F);
    }

    private static void purpleLookTeleport(EntityLivingBase target)
    {
        World world = target.worldObj;

        if (world.isRemote)
        {
            return;
        }

        // 10% chance (players only) to be sent to one of the other dimensions instead
        if (target instanceof EntityPlayerMP && target.getRNG().nextFloat() < PURPLE_DIMENSION_CHANCE)
        {
            int[] dims = new int[] {0, -1, 1};
            int current = world.provider.getDimensionType().getId();
            int choice;

            do
            {
                choice = dims[target.getRNG().nextInt(dims.length)];
            }
            while (choice == current);

            target.changeDimension(choice);
            return;
        }

        RayTraceResult hit = target.rayTrace(PURPLE_RANGE, 1.0F);
        double x;
        double y;
        double z;

        if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK)
        {
            BlockPos pos = hit.getBlockPos().offset(hit.sideHit);

            // ran into a wall or ceiling: step back toward the player until there is room, then up
            for (int i = 0; i < 4 && !hasRoom(world, pos); ++i)
            {
                pos = pos.up();
            }

            if (!hasRoom(world, pos))
            {
                return;
            }

            x = (double)pos.getX() + 0.5D;
            y = (double)pos.getY();
            z = (double)pos.getZ() + 0.5D;
        }
        else
        {
            Vec3d eye = target.getPositionEyes(1.0F);
            Vec3d look = target.getLook(1.0F);
            x = eye.xCoord + look.xCoord * PURPLE_RANGE;
            y = eye.yCoord + look.yCoord * PURPLE_RANGE - (double)target.getEyeHeight();
            z = eye.zCoord + look.zCoord * PURPLE_RANGE;
            BlockPos pos = new BlockPos(x, y, z);

            if (!hasRoom(world, pos))
            {
                return;
            }
        }

        moveTo(target, x, y, z);
    }

    private static void purpleUpTeleport(EntityLivingBase target)
    {
        World world = target.worldObj;

        if (world.isRemote)
        {
            return;
        }

        // 25 blocks up, or as high as there is room if something is in the way
        for (int up = PURPLE_UP_BLOCKS; up > 0; --up)
        {
            BlockPos pos = new BlockPos(target.posX, target.posY + (double)up, target.posZ);

            if (hasRoom(world, pos))
            {
                moveTo(target, target.posX, (double)pos.getY(), target.posZ);
                return;
            }
        }
    }

    private static void give(EntityLivingBase target, Potion potion, int seconds, int amplifier, int levelBonus, float timeMultiplier)
    {
        target.addPotionEffect(new PotionEffect(potion, Math.round((float)seconds * 20.0F * timeMultiplier), amplifier + levelBonus));
    }
}