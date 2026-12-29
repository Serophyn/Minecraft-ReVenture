package net.minecraft.tileentity;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ContainerRepair;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

/** The two things lying on an anvil, kept there until someone takes them. */
public class TileEntityAnvil extends TileEntity
{
    public static final String CHANNEL = "RV|Anvil";
    public final ItemStack[] items = new ItemStack[2];
    /* A name typed for the first item, used when it's forged. Null keeps what it has */
    public String name;

    public NBTTagCompound func_189515_b(NBTTagCompound compound)
    {
        super.func_189515_b(compound);
        NBTTagList list = new NBTTagList();

        for (int i = 0; i < this.items.length; ++i)
        {
            if (this.items[i] != null)
            {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setByte("Slot", (byte)i);
                this.items[i].writeToNBT(tag);
                list.appendTag(tag);
            }
        }

        compound.setTag("Items", list);

        if (this.name != null)
        {
            compound.setString("Rename", this.name);
        }

        return compound;
    }

    public void readFromNBT(NBTTagCompound compound)
    {
        super.readFromNBT(compound);
        java.util.Arrays.fill(this.items, null);
        this.name = compound.hasKey("Rename", 8) ? compound.getString("Rename") : null;
        NBTTagList list = compound.getTagList("Items", 10);

        for (int i = 0; i < list.tagCount(); ++i)
        {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            int slot = tag.getByte("Slot");

            if (slot >= 0 && slot < this.items.length)
            {
                this.items[slot] = ItemStack.loadItemStackFromNBT(tag);
            }
        }
    }

    public NBTTagCompound func_189517_E_()
    {
        return this.func_189515_b(new NBTTagCompound());
    }

    public SPacketUpdateTileEntity func_189518_D_()
    {
        return new SPacketUpdateTileEntity(this.pos, 101, this.func_189517_E_());
    }

    /** Saves, and shows everyone nearby what's on the anvil now. */
    public void changed()
    {
        if (this.items[0] == null)
        {
            this.name = null;
        }

        this.markDirty();
        IBlockState state = this.worldObj.getBlockState(this.pos);
        this.worldObj.notifyBlockUpdate(this.pos, state, state, 3);
    }

    /** Runs on the server, which checks everything: someone used the anvil with what's in their hand. */
    public static void handle(EntityPlayerMP player, PacketBuffer data)
    {
        BlockPos pos = data.readBlockPos();
        World world = player.worldObj;

        if (player.isSpectator() || !player.isEntityAlive() || player.getDistanceSqToCenter(pos) > 64.0D || !world.isBlockLoaded(pos)
                || world.getBlockState(pos).getBlock() != Blocks.ANVIL || !world.isBlockModifiable(player, pos) || !(world.getTileEntity(pos) instanceof TileEntityAnvil))
        {
            return;
        }

        TileEntityAnvil anvil = (TileEntityAnvil)world.getTileEntity(pos);

        /* A grab from the air names what was taken: 0 or 1 for an item, 2 for the result */
        if (data.readableBytes() > 0)
        {
            byte what = data.readByte();

            if (what == 3)
            {
                anvil.rename(data.readStringFromBuffer(30));
            }
            else
            {
                anvil.grab(player, what);
            }
        }
        else
        {
            anvil.use(player);
        }
    }

    private void rename(String typed)
    {
        if (this.items[0] != null)
        {
            this.name = net.minecraft.util.ChatAllowedCharacters.filterAllowedCharacters(typed);
            this.changed();
        }
    }

    private void grab(EntityPlayerMP player, int what)
    {
        int current = player.inventory.currentItem;

        if (player.inventory.mainInventory[current] != null || what < 0 || what > 2)
        {
            return;
        }

        if (what == 2)
        {
            if (this.items[0] == null || this.items[1] == null && this.name == null)
            {
                return;
            }

            this.forge(player, current);
        }
        else
        {
            player.inventory.mainInventory[current] = this.items[what];
            this.items[what] = null;
        }

        player.inventoryContainer.detectAndSendChanges();
        this.changed();
    }

    private void use(EntityPlayerMP player)
    {
        int current = player.inventory.currentItem;
        ItemStack held = player.inventory.mainInventory[current];

        if (held != null)
        {
            if (this.items[0] == null)
            {
                this.items[0] = held.splitStack(1);
            }
            else if (this.items[1] == null)
            {
                this.items[1] = held.splitStack(1);
            }
            else if (this.items[1].stackSize < this.items[1].getMaxStackSize() && this.items[1].isItemEqual(held) && ItemStack.areItemStackTagsEqual(held, this.items[1]))
            {
                /* More of the same material, for a bigger repair */
                held.splitStack(1);
                ++this.items[1].stackSize;
            }
            else
            {
                return;
            }

            if (held.stackSize <= 0)
            {
                player.inventory.mainInventory[current] = null;
            }
        }
        else if (this.items[0] != null && this.items[1] != null)
        {
            this.forge(player, current);
        }
        else
        {
            int slot = this.items[1] != null ? 1 : 0;
            player.inventory.mainInventory[current] = this.items[slot];
            this.items[slot] = null;
        }

        player.inventoryContainer.detectAndSendChanges();
        this.changed();
    }

    private void forge(EntityPlayerMP player, int current)
    {
        ContainerRepair menu = new ContainerRepair(player.inventory, this.worldObj, this.pos, player);

        /* With no name typed the anvil would wipe one the item already has */
        if (this.name != null)
        {
            menu.updateItemName(this.name);
        }
        else if (this.items[0].hasDisplayName())
        {
            menu.updateItemName(this.items[0].getDisplayName());
        }

        Slot output = menu.getSlot(2);

        if (!output.getHasStack() && this.items[1] == null)
        {
            Popup.send(player, "That name changes nothing");
            this.name = null;
        }
        else if (!output.getHasStack())
        {
            Popup.send(player, "Those don't combine");
            player.inventory.mainInventory[current] = this.items[1];
            this.items[1] = null;
        }
        else if (!output.canTakeStack(player))
        {
            Popup.send(player, "You need " + menu.maximumCost + " levels for that");
        }
        else
        {
            ItemStack result = output.getStack().copy();
            output.onPickupFromSlot(player, result);
            player.inventory.mainInventory[current] = result;
            this.name = null;
        }
    }
}
