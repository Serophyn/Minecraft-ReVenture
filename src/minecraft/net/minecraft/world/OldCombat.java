package net.minecraft.world;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.server.MinecraftServer;

import io.netty.buffer.Unpooled;

/** Game rules "oldCombat" (1.8 combat) and "swordBlocking", plus the client-side copy of them. */
public class OldCombat
{
    public static final String CHANNEL = "MC|OldCombat";
    public static boolean clientOldCombat;
    public static boolean clientSwordBlocking;
    public static boolean clientLeafCushion = true;

    public static boolean combat(World world)
    {
        return world.isRemote ? clientOldCombat : world.getGameRules().getBoolean("oldCombat");
    }

    public static boolean leafCushion(World world)
    {
        return world.isRemote ? clientLeafCushion : world.getGameRules().getBoolean("leafCushion");
    }

    public static boolean swordBlocking(World world)
    {
        return world.isRemote ? clientSwordBlocking : world.getGameRules().getBoolean("swordBlocking");
    }

    public static void sync(EntityPlayerMP player, MinecraftServer server)
    {
        GameRules rules = server.worldServerForDimension(0).getGameRules();
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeBoolean(rules.getBoolean("oldCombat"));
        buf.writeBoolean(rules.getBoolean("swordBlocking"));
        buf.writeBoolean(rules.getBoolean("leafCushion"));
        player.connection.sendPacket(new SPacketCustomPayload(CHANNEL, buf));
    }

    public static void syncAll(MinecraftServer server)
    {
        for (EntityPlayerMP player : server.getPlayerList().getPlayerList())
        {
            sync(player, server);
        }
    }
}
