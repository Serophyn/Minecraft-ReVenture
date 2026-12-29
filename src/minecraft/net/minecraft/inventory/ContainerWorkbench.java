package net.minecraft.inventory;

import javax.annotation.Nullable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class ContainerWorkbench extends Container
{
    /** The crafting matrix inventory (3x3). */
    public InventoryCrafting craftMatrix = new InventoryCrafting(this, 3, 3);
    public IInventory craftResult = new InventoryCraftResult();
    private final World worldObj;

    /** Position of the workbench */
    private final BlockPos pos;

    public ContainerWorkbench(InventoryPlayer playerInventory, World worldIn, BlockPos posIn)
    {
        this.worldObj = worldIn;
        this.pos = posIn;

        /* The grid is the table's own, so things stay on it */
        if (!worldIn.isRemote && worldIn.getTileEntity(posIn) instanceof net.minecraft.tileentity.TileEntityWorkbench)
        {
            net.minecraft.tileentity.TileEntityWorkbench table = (net.minecraft.tileentity.TileEntityWorkbench)worldIn.getTileEntity(posIn);

            if (table.isEmpty())
            {
                table.away = playerInventory.player.getHorizontalFacing();
            }

            this.craftMatrix = new Stored(table);
        }
        this.addSlotToContainer(new SlotCrafting(playerInventory.player, this.craftMatrix, this.craftResult, 0, 124, 35));

        for (int i = 0; i < 3; ++i)
        {
            for (int j = 0; j < 3; ++j)
            {
                this.addSlotToContainer(new Slot(this.craftMatrix, j + i * 3, 30 + j * 18, 17 + i * 18));
            }
        }

        for (int k = 0; k < 3; ++k)
        {
            for (int i1 = 0; i1 < 9; ++i1)
            {
                this.addSlotToContainer(new Slot(playerInventory, i1 + k * 9 + 9, 8 + i1 * 18, 84 + k * 18));
            }
        }

        for (int l = 0; l < 9; ++l)
        {
            this.addSlotToContainer(new Slot(playerInventory, l, 8 + l * 18, 142));
        }

        this.onCraftMatrixChanged(this.craftMatrix);
    }

    /**
     * Callback for when the crafting matrix is changed.
     */
    public void onCraftMatrixChanged(IInventory inventoryIn)
    {
        this.craftResult.setInventorySlotContents(0, CraftingManager.getInstance().findMatchingRecipe(this.craftMatrix, this.worldObj));
    }

    /**
     * Called when the container is closed.
     */
    public void onContainerClosed(EntityPlayer playerIn)
    {
        super.onContainerClosed(playerIn);

        if (!this.worldObj.isRemote && !(this.craftMatrix instanceof Stored))
        {
            for (int i = 0; i < 9; ++i)
            {
                ItemStack itemstack = this.craftMatrix.removeStackFromSlot(i);

                if (itemstack != null)
                {
                    playerIn.dropItem(itemstack, false);
                }
            }
        }
    }

    /* Someone else may have changed a shared table, so never hand out an out of date result */
    public void detectAndSendChanges()
    {
        this.refresh();
        super.detectAndSendChanges();
    }

    public ItemStack slotClick(int slotId, int dragType, ClickType clickTypeIn, EntityPlayer player)
    {
        this.refresh();
        return super.slotClick(slotId, dragType, clickTypeIn, player);
    }

    private void refresh()
    {
        if (this.craftMatrix instanceof Stored)
        {
            this.onCraftMatrixChanged(this.craftMatrix);
        }
    }

    /** A crafting grid that reads and writes the items lying on the table. */
    private class Stored extends InventoryCrafting
    {
        private final net.minecraft.tileentity.TileEntityWorkbench table;

        Stored(net.minecraft.tileentity.TileEntityWorkbench tableIn)
        {
            super(ContainerWorkbench.this, 3, 3);
            this.table = tableIn;
        }

        public ItemStack getStackInSlot(int index)
        {
            return index >= 0 && index < 9 ? this.table.items[index] : null;
        }

        public ItemStack removeStackFromSlot(int index)
        {
            ItemStack stack = this.getStackInSlot(index);

            if (stack != null)
            {
                this.table.items[index] = null;
                this.markDirty();
            }

            return stack;
        }

        public ItemStack decrStackSize(int index, int count)
        {
            ItemStack stack = this.getStackInSlot(index);

            if (stack == null)
            {
                return null;
            }

            ItemStack taken = stack.splitStack(count);

            if (stack.stackSize <= 0)
            {
                this.table.items[index] = null;
            }

            this.markDirty();
            ContainerWorkbench.this.onCraftMatrixChanged(this);
            return taken;
        }

        public void setInventorySlotContents(int index, ItemStack stack)
        {
            this.table.items[index] = stack;
            this.markDirty();
            ContainerWorkbench.this.onCraftMatrixChanged(this);
        }

        public void clear()
        {
            java.util.Arrays.fill(this.table.items, null);
            this.markDirty();
        }

        public void markDirty()
        {
            this.table.markDirty();
            net.minecraft.block.state.IBlockState state = ContainerWorkbench.this.worldObj.getBlockState(ContainerWorkbench.this.pos);
            ContainerWorkbench.this.worldObj.notifyBlockUpdate(ContainerWorkbench.this.pos, state, state, 3);
        }
    }

    public boolean canInteractWith(EntityPlayer playerIn)
    {
        return this.worldObj.getBlockState(this.pos).getBlock() != Blocks.CRAFTING_TABLE ? false : playerIn.getDistanceSq((double)this.pos.getX() + 0.5D, (double)this.pos.getY() + 0.5D, (double)this.pos.getZ() + 0.5D) <= 64.0D;
    }

    @Nullable

    /**
     * Take a stack from the specified inventory slot.
     */
    public ItemStack transferStackInSlot(EntityPlayer playerIn, int index)
    {
        ItemStack itemstack = null;
        Slot slot = (Slot)this.inventorySlots.get(index);

        if (slot != null && slot.getHasStack())
        {
            ItemStack itemstack1 = slot.getStack();
            itemstack = itemstack1.copy();

            if (index == 0)
            {
                if (!this.mergeItemStack(itemstack1, 10, 46, true))
                {
                    return null;
                }

                slot.onSlotChange(itemstack1, itemstack);
            }
            else if (index >= 10 && index < 37)
            {
                if (!this.mergeItemStack(itemstack1, 37, 46, false))
                {
                    return null;
                }
            }
            else if (index >= 37 && index < 46)
            {
                if (!this.mergeItemStack(itemstack1, 10, 37, false))
                {
                    return null;
                }
            }
            else if (!this.mergeItemStack(itemstack1, 10, 46, false))
            {
                return null;
            }

            if (itemstack1.stackSize == 0)
            {
                slot.putStack((ItemStack)null);
            }
            else
            {
                slot.onSlotChanged();
            }

            if (itemstack1.stackSize == itemstack.stackSize)
            {
                return null;
            }

            slot.onPickupFromSlot(playerIn, itemstack1);
        }

        return itemstack;
    }

    /**
     * Called to determine if the current slot is valid for the stack merging (double-click) code. The stack passed in
     * is null for the initial slot that was double-clicked.
     */
    public boolean canMergeSlot(ItemStack stack, Slot slotIn)
    {
        return slotIn.inventory != this.craftResult && super.canMergeSlot(stack, slotIn);
    }
}
