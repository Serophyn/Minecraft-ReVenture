package net.minecraft.client.vr;

import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemSpyglass;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.util.math.MathHelper;

/**
 * How far out each player's spyglass is. Stages run from 1, closed, to 7, and are the damage values of the models.
 */
public class SpyglassSync
{
    private static final Map<Integer, Integer> others = new ConcurrentHashMap<Integer, Integer>();
    private static int sent = 1;

    static void clear()
    {
        others.clear();
        sent = 1;
    }

    private static int own()
    {
        Minecraft mc = Minecraft.getMinecraft();

        if (VR.isActive())
        {
            return 1 + Spyglass.stage();
        }

        if (!ItemSpyglass.isUsingSpyglass(mc.thePlayer))
        {
            return 1;
        }

        float progress = (0.5F - ItemSpyglass.zoomMultiplier) / 0.45F;
        return 1 + Math.round(MathHelper.clamp_float(progress, 0.0F, 1.0F) * 6.0F);
    }

    /** The stage to draw for whoever is holding a spyglass. */
    public static int stage(Entity holder)
    {
        if (holder == null || holder == Minecraft.getMinecraft().thePlayer)
        {
            return own();
        }

        Integer stage = others.get(Integer.valueOf(holder.getEntityId()));
        return stage == null ? 1 : stage.intValue();
    }

    /** Once a tick: tells the server when yours moves, and now and then while it's out, for anyone who's just arrived. */
    static void send(EntityPlayerSP player)
    {
        if (!MotionMoves.serverCrawls)
        {
            return;
        }

        int now = own();

        if (now != sent || now != 1 && player.ticksExisted % 20 == 0)
        {
            sent = now;
            PacketBuffer data = new PacketBuffer(Unpooled.buffer());
            data.writeByte(now);
            player.connection.sendPacket(new CPacketCustomPayload("MC|SpyZoom", data));
        }
    }

    public static void receive(PacketBuffer data)
    {
        others.put(Integer.valueOf(data.readInt()), Integer.valueOf(data.readByte()));
    }
}
