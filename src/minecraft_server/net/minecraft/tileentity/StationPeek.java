package net.minecraft.tileentity;

import io.netty.buffer.Unpooled;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** Tells a player what is in a nearby furnace, brewing stand or chest, so it can be shown floating over the block. */
public class StationPeek
{
    public static final String CHANNEL = "RV|Peek";

    public static final int CART = -1000;

    private static void cart(EntityPlayerMP player, BlockPos key)
    {
        net.minecraft.entity.Entity entity = player.worldObj.getEntityByID(key.getX());

        if (player.isSpectator() || !(entity instanceof net.minecraft.entity.item.EntityMinecartContainer) || player.getDistanceSqToEntity(entity) > 64.0D)
        {
            return;
        }

        net.minecraft.entity.item.EntityMinecartContainer cart = (net.minecraft.entity.item.EntityMinecartContainer)entity;

        /* Locked or unmade loot stays unseen */
        if (cart.isLocked() || cart.getLootTable() != null)
        {
            return;
        }

        NBTTagList items = new NBTTagList();

        for (int i = 0; i < cart.getSizeInventory(); ++i)
        {
            if (cart.getStackInSlot(i) != null)
            {
                NBTTagCompound item = new NBTTagCompound();
                item.setByte("Slot", (byte)i);
                cart.getStackInSlot(i).writeToNBT(item);
                items.appendTag(item);
            }
        }

        NBTTagCompound answer = new NBTTagCompound();
        answer.setInteger("Size", cart.getSizeInventory());
        answer.setTag("Items", items);
        PacketBuffer reply = new PacketBuffer(Unpooled.buffer());
        reply.writeBlockPos(key);
        reply.writeNBTTagCompoundToBuffer(answer);
        player.connection.sendPacket(new SPacketCustomPayload(CHANNEL, reply));
    }

    public static void handle(EntityPlayerMP player, PacketBuffer data)
    {
        BlockPos pos = data.readBlockPos();

        /* A position this far down stands for a minecart: x is its entity number */
        if (pos.getY() == CART)
        {
            cart(player, pos);
            return;
        }

        if (player.isSpectator() || player.getDistanceSq(pos) > 64.0D || !player.worldObj.isBlockLoaded(pos))
        {
            return;
        }

        Block block = player.worldObj.getBlockState(pos).getBlock();
        TileEntity tile = player.worldObj.getTileEntity(pos);
        NBTTagCompound answer = null;

        if (tile instanceof TileEntityFurnace || tile instanceof TileEntityBrewingStand)
        {
            answer = contents(tile);
        }
        else if (block == Blocks.ENDER_CHEST)
        {
            /* Your own ender items, not anything in the block */
            answer = new NBTTagCompound();
            answer.setInteger("Size", 27);
            answer.setTag("Items", player.getInventoryEnderChest().saveInventoryToNBT());
        }
        else if (tile instanceof TileEntityHopper || tile instanceof TileEntityDispenser)
        {
            answer = contents(tile);

            if (answer != null)
            {
                answer.setInteger("Size", ((net.minecraft.inventory.IInventory)tile).getSizeInventory());
            }
        }
        else if ((block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST) && tile instanceof TileEntityChest)
        {
                        answer = chest(player, pos, tile);
        }

        if (answer != null)
        {
            PacketBuffer reply = new PacketBuffer(Unpooled.buffer());
            reply.writeBlockPos(pos);
            reply.writeNBTTagCompoundToBuffer(answer);
            player.connection.sendPacket(new SPacketCustomPayload(CHANNEL, reply));
        }
    }

    /** Everything the block saves, or null if it is locked or still waiting for its loot to be made. */
    private static NBTTagCompound contents(TileEntity tile)
    {
        if (((TileEntityLockable)tile).isLocked())
        {
            return null;
        }

        NBTTagCompound tag = tile.func_189515_b(new NBTTagCompound());
        return tag.hasKey("LootTable") ? null : tag;
    }

    /** Both halves of a double chest, numbered the way its menu numbers them. */
    private static NBTTagCompound chest(EntityPlayerMP player, BlockPos pos, TileEntity tile)
    {
        TileEntity first = tile, second = null;

        if (player.worldObj.getBlockState(pos.up()).isNormalCube())
        {
            return null;
        }

        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL)
        {
            BlockPos next = pos.offset(side);

            if (player.worldObj.getBlockState(next).getBlock() == player.worldObj.getBlockState(pos).getBlock() && player.worldObj.getTileEntity(next) instanceof TileEntityChest)
            {
                if (player.worldObj.getBlockState(next.up()).isNormalCube())
                {
                    return null;
                }

                if (side == EnumFacing.WEST || side == EnumFacing.NORTH)
                {
                    first = player.worldObj.getTileEntity(next);
                    second = tile;
                }
                else
                {
                    second = player.worldObj.getTileEntity(next);
                }
            }
        }

        NBTTagCompound one = contents(first);
        NBTTagCompound two = second == null ? null : contents(second);

        if (one == null || second != null && two == null)
        {
            return null;
        }

        NBTTagList items = one.getTagList("Items", 10);

        if (two != null)
        {
            NBTTagList more = two.getTagList("Items", 10);

            for (int i = 0; i < more.tagCount(); ++i)
            {
                NBTTagCompound item = more.getCompoundTagAt(i);
                item.setByte("Slot", (byte)(item.getByte("Slot") + 27));
                items.appendTag(item);
            }
        }

        NBTTagCompound answer = new NBTTagCompound();
        answer.setInteger("Size", second == null ? 27 : 54);
        answer.setTag("Items", items);
        return answer;
    }
}
