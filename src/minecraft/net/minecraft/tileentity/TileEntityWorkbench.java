package net.minecraft.tileentity;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

/** The items left lying on a crafting table, for using it by hand. The idea comes from ImmersiveMC. */
public class TileEntityWorkbench extends TileEntity
{
    public static final String CHANNEL = "RV|Craft";
    /* The slot number that means "take what it makes" */
    public static final int RESULT = 9;

    public final ItemStack[] items = new ItemStack[9];
    /* Which way was "up the grid" when the first thing was put down */
    public EnumFacing away = EnumFacing.NORTH;

    public boolean isEmpty()
    {
        for (ItemStack stack : this.items)
        {
            if (stack != null)
            {
                return false;
            }
        }

        return true;
    }

    public void readFromNBT(NBTTagCompound compound)
    {
        super.readFromNBT(compound);
        java.util.Arrays.fill(this.items, null);
        NBTTagList list = compound.getTagList("Items", 10);

        for (int i = 0; i < list.tagCount(); ++i)
        {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            int slot = tag.getByte("Slot");

            if (slot >= 0 && slot < 9)
            {
                this.items[slot] = ItemStack.loadItemStackFromNBT(tag);
            }
        }

        this.away = EnumFacing.getHorizontal(compound.getByte("Away"));
    }

    public NBTTagCompound func_189515_b(NBTTagCompound compound)
    {
        super.func_189515_b(compound);
        NBTTagList list = new NBTTagList();

        for (int i = 0; i < 9; ++i)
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
        compound.setByte("Away", (byte)this.away.getHorizontalIndex());
        return compound;
    }

    public NBTTagCompound func_189517_E_()
    {
        return this.func_189515_b(new NBTTagCompound());
    }

    public SPacketUpdateTileEntity func_189518_D_()
    {
        return new SPacketUpdateTileEntity(this.pos, 101, this.func_189517_E_());
    }

    public static ItemStack result(World world, ItemStack[] items)
    {
        return CraftingManager.getInstance().findMatchingRecipe(matrix(items), world);
    }

    private static InventoryCrafting matrix(ItemStack[] items)
    {
        InventoryCrafting matrix = new InventoryCrafting(new Container()
        {
            public boolean canInteractWith(EntityPlayer player)
            {
                return false;
            }
        }, 3, 3);

        for (int i = 0; i < 9; ++i)
        {
            matrix.setInventorySlotContents(i, ItemStack.copyItemStack(items[i]));
        }

        return matrix;
    }

    private static boolean stacks(ItemStack onto, ItemStack added, int count)
    {
        return onto.isItemEqual(added) && ItemStack.areItemStackTagsEqual(onto, added) && onto.stackSize + count <= onto.getMaxStackSize();
    }

    /** A player used a square or grabbed the result. Runs on the server, which checks everything. */
    public static void handle(EntityPlayerMP player, PacketBuffer data)
    {
        BlockPos pos = data.readBlockPos();
        int slot = data.readByte();
        EnumFacing facing = EnumFacing.getHorizontal(data.readByte());
        World world = player.worldObj;

        if (slot < 0 || slot > RESULT || player.isSpectator() || !player.isEntityAlive() || player.getDistanceSqToCenter(pos) > 64.0D || !world.isBlockLoaded(pos)
                || world.getBlockState(pos).getBlock() != Blocks.CRAFTING_TABLE || !world.isBlockModifiable(player, pos) || !(world.getTileEntity(pos) instanceof TileEntityWorkbench))
        {
            return;
        }

        TileEntityWorkbench table = (TileEntityWorkbench)world.getTileEntity(pos);
        int current = player.inventory.currentItem;
        ItemStack held = player.inventory.mainInventory[current];

        if (slot == RESULT)
        {
            table.craft(player, held);
        }
        else if (held != null)
        {
            if (table.isEmpty())
            {
                table.away = facing;
            }

            if (table.items[slot] == null)
            {
                table.items[slot] = held.splitStack(1);
            }
            else if (stacks(table.items[slot], held, 1))
            {
                ++table.items[slot].stackSize;
                --held.stackSize;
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
        else
        {
            player.inventory.mainInventory[current] = table.items[slot];
            table.items[slot] = null;
        }

        player.inventoryContainer.detectAndSendChanges();
        table.markDirty();
        IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);
    }

    private void craft(EntityPlayerMP player, ItemStack held)
    {
        ItemStack made = result(this.worldObj, this.items);

        if (made == null)
        {
            return;
        }

        if (held != null && !stacks(held, made, made.stackSize))
        {
            Popup.send(player, "Empty your hand to grab that");
            return;
        }

        made = made.copy();
        made.onCrafting(this.worldObj, player, made.stackSize);
        ItemStack[] left = CraftingManager.getInstance().getRemainingItems(matrix(this.items), this.worldObj);

        for (int i = 0; i < 9; ++i)
        {
            if (this.items[i] != null && --this.items[i].stackSize <= 0)
            {
                this.items[i] = null;
            }

            ItemStack back = i < left.length ? left[i] : null;

            if (back != null)
            {
                if (this.items[i] == null)
                {
                    this.items[i] = back;
                }
                else if (!player.inventory.addItemStackToInventory(back))
                {
                    player.dropItem(back, false);
                }
            }
        }

        if (held == null)
        {
            player.inventory.mainInventory[player.inventory.currentItem] = made;
        }
        else
        {
            held.stackSize += made.stackSize;
        }
    }
}
