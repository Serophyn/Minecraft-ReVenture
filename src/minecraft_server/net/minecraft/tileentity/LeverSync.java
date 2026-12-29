package net.minecraft.tileentity;

import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.util.math.BlockPos;

/** Passes on where a player has a lever in their hand, so others nearby see it move the same way. */
public class LeverSync
{
    public static final String CHANNEL = "RV|Lever";

    public static void handle(EntityPlayerMP player, PacketBuffer data)
    {
        BlockPos pos = data.readBlockPos();
        float angle = data.readFloat();
        boolean released = data.readBoolean();

        if (player.isSpectator() || !(angle >= -45.0F && angle <= 45.0F) || player.getDistanceSq(pos) > 64.0D
                || !player.worldObj.isBlockLoaded(pos) || player.worldObj.getBlockState(pos).getBlock() != Blocks.LEVER)
        {
            return;
        }

        for (EntityPlayer other : player.worldObj.playerEntities)
        {
            if (other != player && other instanceof EntityPlayerMP && other.getDistanceSq(pos) < 1024.0D)
            {
                PacketBuffer out = new PacketBuffer(Unpooled.buffer());
                out.writeBlockPos(pos);
                out.writeFloat(angle);
                out.writeBoolean(released);
                ((EntityPlayerMP)other).connection.sendPacket(new SPacketCustomPayload(CHANNEL, out));
            }
        }
    }
}
