package net.minecraft.voice;

import io.netty.buffer.Unpooled;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class VoiceServer
{
    public static final String CHANNEL = "RV|Voice";

    // ---- Tuning ----
    public static final double MAX_DISTANCE = 48.0D;   // blocks. Silent beyond this.
    public static final float WALL_VOLUME = 0.55F;     // each wall in the way multiplies the volume by this
    public static final int MAX_WALLS = 4;             // walls counted at most
    private static final int MAX_FRAME_BYTES = 1024;

    /** A player's voice frame arrived: send it to everyone close enough, with the right volume. */
    public static void relay(EntityPlayerMP sender, PacketBuffer data)
    {
        int length = data.readableBytes();

        if (length <= 0 || length > MAX_FRAME_BYTES)
        {
            return;
        }

        byte[] frame = new byte[length];
        data.readBytes(frame);
        Vec3d from = eye(sender);

        for (EntityPlayerMP listener : sender.mcServer.getPlayerList().getPlayerList())
        {
            if (listener == sender || listener.dimension != sender.dimension)
            {
                continue;
            }

            double distance = (double)sender.getDistanceToEntity(listener);

            if (distance > MAX_DISTANCE)
            {
                continue;
            }

            int walls = countWalls(sender.worldObj, from, eye(listener));
            float falloff = 1.0F - (float)(distance / MAX_DISTANCE);
            float volume = falloff * falloff * (float)Math.pow((double)WALL_VOLUME, (double)walls);

            if (volume < 0.02F)
            {
                continue;
            }

            PacketBuffer out = new PacketBuffer(Unpooled.buffer(length + 8));
            out.writeVarIntToBuffer(sender.getEntityId());
            out.writeByte(Math.min(255, Math.round(volume * 255.0F)));
            out.writeByte(walls);
            out.writeBytes(frame);
            listener.connection.sendPacket(new SPacketCustomPayload(CHANNEL, out));
        }
    }

    private static Vec3d eye(EntityPlayerMP player)
    {
        return new Vec3d(player.posX, player.posY + (double)player.getEyeHeight(), player.posZ);
    }

    /** Walks from the speaker to the listener in half-block steps, counting solid blocks in the way. */
    private static int countWalls(World world, Vec3d from, Vec3d to)
    {
        double dx = to.xCoord - from.xCoord;
        double dy = to.yCoord - from.yCoord;
        double dz = to.zCoord - from.zCoord;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int steps = Math.max(1, (int)(length * 2.0D));
        BlockPos last = null;
        int walls = 0;

        for (int i = 1; i < steps; ++i)
        {
            double t = (double)i / (double)steps;
            BlockPos pos = new BlockPos(from.xCoord + dx * t, from.yCoord + dy * t, from.zCoord + dz * t);

            if (pos.equals(last))
            {
                continue;
            }

            last = pos;

            if (blocksSound(world, pos))
            {
                ++walls;

                if (walls >= MAX_WALLS)
                {
                    break;
                }
            }
        }

        return walls;
    }

    private static boolean blocksSound(World world, BlockPos pos)
    {
        IBlockState state = world.getBlockState(pos);

        if (state.getBlock() instanceof BlockDoor)
        {
            return !BlockDoor.isOpen(world, pos); // closed doors muffle, open ones don't
        }

        if (state.getMaterial() == Material.LEAVES)
        {
            return false;
        }

        return state.getBlock().isFullCube(state); // stone, wood, glass... but not air, fences, leaves
    }
}