package net.minecraft.world;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.server.MinecraftServer;

import io.netty.buffer.Unpooled;

/** Game rules the client also needs to know about (old combat, sword blocking, hunger, sprinting...), plus its copy of them. */
public class OldCombat
{
    public static final String CHANNEL = "MC|OldCombat";
    public static boolean clientOldCombat;
    public static boolean clientSwordBlocking;
    public static boolean clientLeafCushion = true;
    public static boolean clientHunger = true;
    public static boolean clientSprinting = true;
    public static boolean clientLimitedBlocks;
    public static boolean clientHideNametags;
    public static boolean clientEnchantedAppleRecipe = true;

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

    public static boolean hunger(World world)
    {
        return world.isRemote ? clientHunger : world.getGameRules().getBoolean("doHunger");
    }

    public static boolean sprinting(World world)
    {
        return world.isRemote ? clientSprinting : world.getGameRules().getBoolean("doSprinting");
    }

    public static boolean limitedBlocks(World world)
    {
        return world.isRemote ? clientLimitedBlocks : world.getGameRules().getBoolean("limitedBlocks");
    }

    public static boolean hideNametags(World world)
    {
        return world.isRemote ? clientHideNametags : world.getGameRules().getBoolean("hideNametags");
    }

    public static boolean enchantedAppleRecipe(World world)
    {
        return world.isRemote ? clientEnchantedAppleRecipe : world.getGameRules().getBoolean("enchantedAppleRecipe");
    }

    public static void sync(EntityPlayerMP player, MinecraftServer server)
    {
        GameRules rules = server.worldServerForDimension(0).getGameRules();
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeBoolean(rules.getBoolean("oldCombat"));
        buf.writeBoolean(rules.getBoolean("swordBlocking"));
        buf.writeBoolean(rules.getBoolean("leafCushion"));
        buf.writeBoolean(rules.getBoolean("doHunger"));
        buf.writeBoolean(rules.getBoolean("doSprinting"));
        buf.writeBoolean(rules.getBoolean("limitedBlocks"));
        buf.writeBoolean(rules.getBoolean("hideNametags"));
        buf.writeBoolean(rules.getBoolean("enchantedAppleRecipe"));
        player.connection.sendPacket(new SPacketCustomPayload(CHANNEL, buf));
        /* Tells a headset this server lets you crawl */
        player.connection.sendPacket(new SPacketCustomPayload("MC|VRCrawl", new PacketBuffer(Unpooled.buffer())));
    }

    public static void syncAll(MinecraftServer server)
    {
        for (EntityPlayerMP player : server.getPlayerList().getPlayerList())
        {
            sync(player, server);
        }
    }
}
