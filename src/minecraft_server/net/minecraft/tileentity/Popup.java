package net.minecraft.tileentity;

import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;

/** A short message for the floating text, in place of chat. */
public class Popup
{
    public static final String CHANNEL = "RV|Popup";

    public static void send(EntityPlayerMP player, String message)
    {
        PacketBuffer data = new PacketBuffer(Unpooled.buffer());
        data.writeString(message);
        player.connection.sendPacket(new SPacketCustomPayload(CHANNEL, data));
    }
}
