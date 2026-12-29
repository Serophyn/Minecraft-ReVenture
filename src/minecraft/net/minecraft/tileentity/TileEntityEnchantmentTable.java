package net.minecraft.tileentity;

import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.network.PacketBuffer;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.item.ItemStack;
import net.minecraft.init.Items;
import net.minecraft.init.Blocks;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.block.state.IBlockState;
import io.netty.buffer.Unpooled;
import java.util.Random;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerEnchantment;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IInteractionObject;

public class TileEntityEnchantmentTable extends TileEntity implements ITickable, IInteractionObject
{
    public int tickCount;
    public float pageFlip;
    public float pageFlipPrev;
    public float flipT;
    public float flipA;
    public float bookSpread;
    public float bookSpreadPrev;
    public float bookRotation;
    public float bookRotationPrev;
    public float tRot;
    private static final Random rand = new Random();
    private String customName;

    public NBTTagCompound func_189515_b(NBTTagCompound p_189515_1_)
    {
        super.func_189515_b(p_189515_1_);

        if (this.hasCustomName())
        {
            p_189515_1_.setString("CustomName", this.customName);
        }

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

        p_189515_1_.setTag("Items", list);

        return p_189515_1_;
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

            if (slot >= 0 && slot < this.items.length)
            {
                this.items[slot] = ItemStack.loadItemStackFromNBT(tag);
            }
        }

        if (compound.hasKey("CustomName", 8))
        {
            this.customName = compound.getString("CustomName");
        }
    }

    /**
     * Like the old updateEntity(), except more generic.
     */
    public void update()
    {
        this.bookSpreadPrev = this.bookSpread;
        this.bookRotationPrev = this.bookRotation;
        EntityPlayer entityplayer = this.worldObj.getClosestPlayer((double)((float)this.pos.getX() + 0.5F), (double)((float)this.pos.getY() + 0.5F), (double)((float)this.pos.getZ() + 0.5F), 3.0D, false);

        if (entityplayer != null)
        {
            double d0 = entityplayer.posX - (double)((float)this.pos.getX() + 0.5F);
            double d1 = entityplayer.posZ - (double)((float)this.pos.getZ() + 0.5F);
            this.tRot = (float)MathHelper.atan2(d1, d0);
            this.bookSpread += 0.1F;

            if (this.bookSpread < 0.5F || rand.nextInt(40) == 0)
            {
                float f1 = this.flipT;

                while (true)
                {
                    this.flipT += (float)(rand.nextInt(4) - rand.nextInt(4));

                    if (f1 != this.flipT)
                    {
                        break;
                    }
                }
            }
        }
        else
        {
            this.tRot += 0.02F;
            this.bookSpread -= 0.1F;
        }

        while (this.bookRotation >= (float)Math.PI)
        {
            this.bookRotation -= ((float)Math.PI * 2F);
        }

        while (this.bookRotation < -(float)Math.PI)
        {
            this.bookRotation += ((float)Math.PI * 2F);
        }

        while (this.tRot >= (float)Math.PI)
        {
            this.tRot -= ((float)Math.PI * 2F);
        }

        while (this.tRot < -(float)Math.PI)
        {
            this.tRot += ((float)Math.PI * 2F);
        }

        float f2;

        for (f2 = this.tRot - this.bookRotation; f2 >= (float)Math.PI; f2 -= ((float)Math.PI * 2F))
        {
            ;
        }

        while (f2 < -(float)Math.PI)
        {
            f2 += ((float)Math.PI * 2F);
        }

        this.bookRotation += f2 * 0.4F;
        this.bookSpread = MathHelper.clamp_float(this.bookSpread, 0.0F, 1.0F);
        ++this.tickCount;
        this.pageFlipPrev = this.pageFlip;
        float f = (this.flipT - this.pageFlip) * 0.4F;
        float f3 = 0.2F;
        f = MathHelper.clamp_float(f, -0.2F, 0.2F);
        this.flipA += (f - this.flipA) * 0.9F;
        this.pageFlip += this.flipA;
    }

    /**
     * Get the name of this object. For players this returns their username
     */
    public String getName()
    {
        return this.hasCustomName() ? this.customName : "container.enchant";
    }

    /**
     * Returns true if this thing is named
     */
    public boolean hasCustomName()
    {
        return this.customName != null && !this.customName.isEmpty();
    }

    public void setCustomName(String customNameIn)
    {
        this.customName = customNameIn;
    }

    /**
     * Get the formatted ChatComponent that will be used for the sender's username in chat
     */
    public ITextComponent getDisplayName()
    {
        return (ITextComponent)(this.hasCustomName() ? new TextComponentString(this.getName()) : new TextComponentTranslation(this.getName(), new Object[0]));
    }

    public Container createContainer(InventoryPlayer playerInventory, EntityPlayer playerIn)
    {
        return new ContainerEnchantment(playerInventory, this.worldObj, this.pos);
    }

    public String getGuiID()
    {
        return "minecraft:enchanting_table";
    }

    /* The item and the lapis lying on the table. The idea comes from ImmersiveMC */
    public static final String CHANNEL = "RV|Enchant";
    public static final int ITEM = 0, LAPIS = 1;
    public final ItemStack[] items = new ItemStack[2];

    public NBTTagCompound func_189517_E_()
    {
        return this.func_189515_b(new NBTTagCompound());
    }

    public SPacketUpdateTileEntity func_189518_D_()
    {
        return new SPacketUpdateTileEntity(this.pos, 101, this.func_189517_E_());
    }

    /** Saves, and shows everyone nearby what's on the table now. */
    public void changed()
    {
        this.markDirty();
        IBlockState state = this.worldObj.getBlockState(this.pos);
        this.worldObj.notifyBlockUpdate(this.pos, state, state, 3);
    }

    public static boolean isLapis(ItemStack stack)
    {
        return stack != null && stack.getItem() == Items.DYE && stack.getMetadata() == 4;
    }

    public static boolean canPutOn(ItemStack stack)
    {
        return stack != null && stack.getItem().getItemEnchantability() > 0 && !stack.isItemEnchanted();
    }

    /**
     * Runs on the server, which checks everything. Action 0 uses what's in your hand on the table,
     * 1 to 3 pick an enchantment, and 4 asks what's on offer.
     */
    public static void handle(EntityPlayerMP player, PacketBuffer data)
    {
        BlockPos pos = data.readBlockPos();
        int action = data.readByte();
        World world = player.worldObj;

        if (action < 0 || action > 6 || player.isSpectator() || !player.isEntityAlive() || player.getDistanceSqToCenter(pos) > 64.0D || !world.isBlockLoaded(pos)
                || world.getBlockState(pos).getBlock() != Blocks.ENCHANTING_TABLE || !world.isBlockModifiable(player, pos) || !(world.getTileEntity(pos) instanceof TileEntityEnchantmentTable))
        {
            return;
        }

        TileEntityEnchantmentTable table = (TileEntityEnchantmentTable)world.getTileEntity(pos);

        if (action == 0)
        {
            table.use(player);
            return;
        }

        /* 5 and 6: the item or the lapis grabbed out of the air */
        if (action >= 5)
        {
            int slot = action == 5 ? ITEM : LAPIS;
            int current = player.inventory.currentItem;

            if (player.inventory.mainInventory[current] == null && table.items[slot] != null)
            {
                player.inventory.mainInventory[current] = table.items[slot];
                table.items[slot] = null;
                player.inventoryContainer.detectAndSendChanges();
                table.changed();
            }

            return;
        }

        if (table.items[ITEM] == null)
        {
            return;
        }

        ContainerEnchantment menu = new ContainerEnchantment(player.inventory, world, pos);

        if (action == 4)
        {
            PacketBuffer reply = new PacketBuffer(Unpooled.buffer());
            reply.writeBlockPos(pos);

            for (int i = 0; i < 3; ++i)
            {
                reply.writeInt(menu.enchantLevels[i]);
                reply.writeInt(menu.enchantClue[i]);
                reply.writeInt(menu.worldClue[i]);
            }

            player.connection.sendPacket(new SPacketCustomPayload(CHANNEL, reply));
            return;
        }

        int choice = action - 1;
        boolean creative = player.capabilities.isCreativeMode;
        ItemStack lapis = table.items[LAPIS];

        if (menu.enchantLevels[choice] <= 0)
        {
            Popup.send(player, "Nothing is offered there");
        }
        else if (!creative && (lapis == null || lapis.stackSize < action))
        {
            Popup.send(player, "Put " + action + " lapis on the table for that one");
        }
        else if (!creative && player.experienceLevel < menu.enchantLevels[choice])
        {
            Popup.send(player, "You need level " + menu.enchantLevels[choice] + " for that one");
        }
        else if (menu.enchantItem(player, choice))
        {
            table.changed();
        }
    }

    private void use(EntityPlayerMP player)
    {
        int current = player.inventory.currentItem;
        ItemStack held = player.inventory.mainInventory[current];

        if (isLapis(held))
        {
            if (this.items[LAPIS] == null)
            {
                this.items[LAPIS] = held.splitStack(1);
            }
            else if (this.items[LAPIS].stackSize < this.items[LAPIS].getMaxStackSize() && ItemStack.areItemStackTagsEqual(held, this.items[LAPIS]))
            {
                held.splitStack(1);
                ++this.items[LAPIS].stackSize;
            }
            else
            {
                return;
            }
        }
        else if (held != null)
        {
            if (this.items[ITEM] != null || !canPutOn(held))
            {
                return;
            }

            this.items[ITEM] = held.splitStack(1);
        }
        else
        {
            /* The item comes off first, then the lapis */
            int slot = this.items[ITEM] != null ? ITEM : LAPIS;
            player.inventory.mainInventory[current] = this.items[slot];
            this.items[slot] = null;
        }

        if (held != null && held.stackSize <= 0)
        {
            player.inventory.mainInventory[current] = null;
        }

        player.inventoryContainer.detectAndSendChanges();
        this.changed();
    }
}
