package net.minecraft.entity.projectile;

import javax.annotation.Nullable;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.IBerryFood;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;

public class EntitySlingshotProjectile extends EntityThrowable
{
    private static final DataParameter<Integer> AMMO_ID = EntityDataManager.<Integer>createKey(EntitySlingshotProjectile.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> AMMO_META = EntityDataManager.<Integer>createKey(EntitySlingshotProjectile.class, DataSerializers.VARINT);

    private ItemStack ammo;

    public EntitySlingshotProjectile(World worldIn)
    {
        super(worldIn);
    }

    public EntitySlingshotProjectile(World worldIn, double x, double y, double z)
    {
        super(worldIn, x, y, z);
    }
    
    private static final float HARDNESS_TO_DAMAGE = 0.5F; // damage per point of block hardness
    private static final float MAX_BLOCK_DAMAGE = 16.0F;  // 10 hearts

    private float blockDamage(ItemBlock itemBlock)
    {
        IBlockState state = itemBlock.getBlock().getDefaultState();
        float hardness = state.getBlockHardness(this.worldObj, this.getPosition());

        if (hardness < 0.0F)
        {
            hardness = 40.0F; // unbreakable blocks hit as hard as obsidian
        }

        float speed = (float)MathHelper.sqrt_double(this.motionX * this.motionX + this.motionY * this.motionY + this.motionZ * this.motionZ);
        float power = MathHelper.clamp_float(speed / 2.2F, 0.25F, 1.0F);
        return Math.min(MAX_BLOCK_DAMAGE, 1.0F + hardness * HARDNESS_TO_DAMAGE) * power;
    }

    public EntitySlingshotProjectile(World worldIn, EntityLivingBase thrower, ItemStack ammo)
    {
        super(worldIn, thrower);
        this.setAmmo(ammo);
    }

    protected void entityInit()
    {
        super.entityInit();
        this.dataManager.register(AMMO_ID, Integer.valueOf(0));
        this.dataManager.register(AMMO_META, Integer.valueOf(0));
    }

    public void setAmmo(@Nullable ItemStack stack)
    {
        this.ammo = stack;
        this.dataManager.set(AMMO_ID, Integer.valueOf(stack == null ? 0 : Item.getIdFromItem(stack.getItem())));
        this.dataManager.set(AMMO_META, Integer.valueOf(stack == null ? 0 : stack.getMetadata()));
    }

    /** What the client draws in flight. */
    @Nullable
    public ItemStack getAmmoForRender()
    {
        Item item = Item.getItemById(((Integer)this.dataManager.get(AMMO_ID)).intValue());
        return item == null ? null : new ItemStack(item, 1, ((Integer)this.dataManager.get(AMMO_META)).intValue());
    }

    protected float getGravityVelocity()
    {
        return 0.04F;
    }

    protected void onImpact(RayTraceResult result)
    {
        if (this.worldObj.isRemote)
        {
            return;
        }

        EntityLivingBase thrower = this.getThrower();
        boolean used = false;

        if (this.ammo != null)
        {
            Item item = this.ammo.getItem();

            if (result.typeOfHit == RayTraceResult.Type.ENTITY && result.entityHit != null)
            {
            	float damage = item instanceof ItemBlock ? this.blockDamage((ItemBlock)item) : 1.0F;
            	result.entityHit.attackEntityFrom(DamageSource.causeThrownDamage(this, thrower), damage);

                if (item instanceof IBerryFood && result.entityHit instanceof EntityLivingBase)
                {
                    ((IBerryFood)item).applyTo((EntityLivingBase)result.entityHit);
                    used = true;
                }
            }
            else if (result.typeOfHit == RayTraceResult.Type.BLOCK)
            {
                if (item instanceof ItemBlock && thrower instanceof EntityPlayer)
                {
                    // Placed against the face we hit, as if the player had right-clicked there.
                    used = item.onItemUse(this.ammo, (EntityPlayer)thrower, this.worldObj, result.getBlockPos(), EnumHand.OFF_HAND, result.sideHit, 0.5F, 0.5F, 0.5F) == EnumActionResult.SUCCESS;
                }
                else if (item instanceof IBerryFood)
                {
                    used = true; // splat
                }
            }

            if (!used)
            {
                this.entityDropItem(this.ammo, 0.0F);
            }
        }

        this.setDead();
    }

    public void writeEntityToNBT(NBTTagCompound compound)
    {
        super.writeEntityToNBT(compound);

        if (this.ammo != null)
        {
            compound.setTag("Ammo", this.ammo.writeToNBT(new NBTTagCompound()));
        }
    }

    public void readEntityFromNBT(NBTTagCompound compound)
    {
        super.readEntityFromNBT(compound);
        this.setAmmo(ItemStack.loadItemStackFromNBT(compound.getCompoundTag("Ammo")));
    }
}