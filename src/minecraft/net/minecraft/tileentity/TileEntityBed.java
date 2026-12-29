package net.minecraft.tileentity;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;

public class TileEntityBed extends TileEntity
{
    private EnumDyeColor color = EnumDyeColor.RED;

    public void setColor(EnumDyeColor color)
    {
        this.color = color;
        this.markDirty();

        if (this.worldObj != null && this.pos != null)
        {
            IBlockState state = this.worldObj.getBlockState(this.pos);
            this.worldObj.notifyBlockUpdate(this.pos, state, state, 3);
        }
    }

    public EnumDyeColor getColor()
    {
        return this.color;
    }

    public void setItemValues(ItemStack stack)
    {
        this.color = EnumDyeColor.byMetadata(stack.getMetadata());
    }

    @Override
    public void readFromNBT(NBTTagCompound compound)
    {
        super.readFromNBT(compound);

        if (compound.hasKey("color"))
        {
            this.color = EnumDyeColor.byMetadata(compound.getInteger("color"));
        }
    }

    @Override
    public NBTTagCompound func_189515_b(NBTTagCompound compound)
    {
        super.func_189515_b(compound);
        compound.setInteger("color", this.color.getMetadata());
        return compound;
    }

    public NBTTagCompound writeToNBT(NBTTagCompound compound)
    {
        return this.func_189515_b(compound);
    }

    /** What goes out with chunk data. Without the color here, beds come back red after rejoining. */
    public NBTTagCompound func_189517_E_()
    {
        return this.func_189515_b(new NBTTagCompound());
    }

    @Override
    public SPacketUpdateTileEntity func_189518_D_()
    {
        return new SPacketUpdateTileEntity(this.pos, 11, this.func_189517_E_());
    }
}