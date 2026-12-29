package net.minecraft.client.vr;

import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemShield;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Guarding with a shield or sword, fishing with a flick, swimming with your arms and crawling. */
public class MotionMoves
{
    /** Set when the server says it can handle a crawling player. */
    public static boolean serverCrawls;

    /* The hand that is guarding, or -1 */
    static int guardHand = -1;
    private static int guardTicks, fishWait;
    private static final Vec3d[] was = new Vec3d[2];
    private static final Vec3d[] moved = new Vec3d[2];
    private static EntityPlayerSP crawler;
    private static boolean crawling;

    static void reset()
    {
        guardHand = -1;
        guardTicks = 0;
        was[0] = was[1] = null;
    }

    /** How far each hand moved this tick, in the world. */
    private static void track(EntityPlayerSP player)
    {
        for (int hand = 0; hand < 2; ++hand)
        {
            Vec3d[] room = VR.roomHand(hand);
            moved[hand] = room == null || was[hand] == null ? Vec3d.ZERO : VR.roomToWorld(player, room[0].subtract(was[hand]));
            was[hand] = room == null ? null : room[0];
        }
    }

    static void tick(Minecraft mc, EntityPlayerSP player)
    {
        track(player);
        swim(player);
        fish(mc, player);
        guard(mc, player);
    }

    private static EnumHand enumHand(int hand)
    {
        return hand == 1 ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND;
    }

    /** Pull water behind you, or push it down to rise. Reaching forward again does nothing. */
    private static void swim(EntityPlayerSP player)
    {
        if (!player.isInWater() || player.isRiding() || player.capabilities.isFlying)
        {
            return;
        }

        Vec3d look = player.getLookVec();

        for (int hand = 0; hand < 2; ++hand)
        {
            Vec3d move = moved[hand];

            if (move.lengthVector() > 0.025D && (move.dotProduct(look) < 0.0D || move.yCoord < -0.02D))
            {
                player.motionX = MathHelper.clamp_double(player.motionX - move.xCoord * 0.35D, -0.3D, 0.3D);
                player.motionY = MathHelper.clamp_double(player.motionY - move.yCoord * 0.35D, -0.3D, 0.3D);
                player.motionZ = MathHelper.clamp_double(player.motionZ - move.zCoord * 0.35D, -0.3D, 0.3D);

                if (player.ticksExisted % 4 == 0)
                {
                    VR.buzz(hand, 600);
                }
            }
        }
    }

    /** Flick the rod forward to cast where you're looking, and up or back to reel in. */
    private static void fish(Minecraft mc, EntityPlayerSP player)
    {
        fishWait = Math.max(0, fishWait - 1);

        for (int hand = 1; hand >= 0; --hand)
        {
            ItemStack stack = player.getHeldItem(enumHand(hand));

            if (stack == null || !(stack.getItem() instanceof ItemFishingRod))
            {
                continue;
            }

            /* A dip of the bobber is a bite */
            if (player.fishEntity != null && player.fishEntity.isInWater() && player.fishEntity.motionY < -0.15D)
            {
                VR.buzz(hand, 2500);
            }

            double yaw = Math.toRadians(player.rotationYaw);
            double ahead = -moved[hand].xCoord * Math.sin(yaw) + moved[hand].zCoord * Math.cos(yaw);
            boolean flick = player.fishEntity == null ? ahead > 0.09D : moved[hand].yCoord > 0.08D || ahead < -0.08D;

            if (flick && fishWait == 0 && !player.isHandActive())
            {
                /* Cast the way you're looking, never steeply up */
                float[] head = VR.headState(player);

                if (head != null && player.fishEntity == null)
                {
                    double turn = Math.toRadians(head[0]);
                    double tip = Math.toRadians(MathHelper.clamp_float(head[1], -10.0F, 60.0F));
                    VR.castAim = new Vec3d[] {player.getPositionEyes(1.0F), new Vec3d(-Math.sin(turn) * Math.cos(tip), -Math.sin(tip), Math.cos(turn) * Math.cos(tip))};
                }

                mc.playerController.processRightClick(player, mc.theWorld, stack, enumHand(hand));
                VR.castAim = null;
                player.swingArm(enumHand(hand));
                VR.buzz(hand, 2000);
                fishWait = 15;
            }

            return;
        }
    }

    /** A shield raised in front of you blocks, and so does a sword held across your body. */
    private static void guard(Minecraft mc, EntityPlayerSP player)
    {
        int pose = -1;

        /* The off hand first, as that's where a shield usually is */
        for (int hand = 0; hand < 2 && pose < 0; ++hand)
        {
            ItemStack stack = player.getHeldItem(enumHand(hand));
            boolean shield = stack != null && stack.getItem() instanceof ItemShield;
            boolean sword = stack != null && stack.getItem() instanceof ItemSword && net.minecraft.world.OldCombat.swordBlocking(mc.theWorld);
            Vec3d[] at = shield || sword ? VR.hand(player, 1.0F, hand) : null;

            if (at == null || guardHand < 0 && moved[hand].lengthVector() > 0.12D)
            {
                continue;
            }

            Vec3d from = at[0].subtract(player.getPositionEyes(1.0F).add(VR.headOffset(player))).scale(1.0D / VR.scale());
            double yaw = Math.toRadians(player.rotationYaw);
            double ahead = -from.xCoord * Math.sin(yaw) + from.zCoord * Math.cos(yaw);
            double side = -from.xCoord * Math.cos(yaw) - from.zCoord * Math.sin(yaw);
            double across = -at[1].xCoord * Math.cos(yaw) - at[1].zCoord * Math.sin(yaw);
            boolean raised = from.yCoord > -0.42D && ahead > 0.15D && ahead < 0.7D && Math.abs(side) < 0.35D;

            if (raised && (shield || Math.abs(across) > 0.65D))
            {
                pose = hand;
            }
        }

        if (guardHand >= 0)
        {
            /* A moment of grace, so a wobble doesn't drop your guard */
            guardTicks = pose == guardHand ? 0 : guardTicks + 1;

            if (!player.isHandActive())
            {
                guardHand = -1;
            }
            else if (guardTicks > 3)
            {
                mc.playerController.onStoppedUsingItem(player);
                guardHand = -1;
            }
        }
        else if (pose >= 0 && !player.isHandActive())
        {
            if (++guardTicks >= 3)
            {
                mc.playerController.processRightClick(player, mc.theWorld, player.getHeldItem(enumHand(pose)), enumHand(pose));

                if (player.isHandActive())
                {
                    guardHand = pose;
                    VR.buzz(pose, 1500);
                }

                guardTicks = 0;
            }
        }
        else
        {
            guardTicks = 0;
        }
    }

    /** Get your head down near the floor to crawl. Runs even with a menu open, so opening one doesn't stand you up. */
    static void crawl(Minecraft mc)
    {
        EntityPlayerSP player = mc.thePlayer;

        if (player == null || mc.theWorld == null)
        {
            serverCrawls = crawling = false;
            VRSync.clear();
            SpyglassSync.clear();
            crawler = null;
            return;
        }

        /* Respawning makes a new player, which isn't crawling */
        if (player != crawler)
        {
            crawler = player;
            crawling = false;
        }

        boolean want = VR.isActive() && VR.gestures() && serverCrawls && !player.isRiding() && !player.isInWater() && !player.capabilities.isFlying && !player.isPlayerSleeping() && player.isEntityAlive() && VR.headLow(crawling ? 0.65F : 0.55F);

        if (want != crawling)
        {
            crawling = want;
            PacketBuffer data = new PacketBuffer(Unpooled.buffer());
            data.writeBoolean(want);
            player.connection.sendPacket(new CPacketCustomPayload("MC|VRCrawl", data));
        }

        player.vrCrawling = crawling;
        VRSync.send(mc);
        SpyglassSync.send(player);
    }
}
