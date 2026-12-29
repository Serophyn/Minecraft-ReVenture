package net.minecraft.client.vr;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.Set;
import net.minecraft.client.Minecraft;
import io.netty.buffer.Unpooled;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.network.PacketBuffer;
import net.minecraft.item.ItemSlingshot;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

/**
 * Swinging to hit and mine, drawing a bow by hand and bringing food to your mouth, run once a tick.
 * Follows the swing, bow and eating trackers of Vivecraft (LGPL, see jopenvr/VIVECRAFT-LICENSE.md), cut down for 1.10.2.
 */
public class VRGestures
{
    /* Metres a second the end of the weapon has to move to count as a swing */
    private static final double SWING_SPEED = 1.4D;
    private static final long SPEED_WINDOW = 330L;
    /* A swing keeps mining this many ticks, so steady swinging digs steadily */
    private static final int MINE_TICKS = 30;
    /* The digging a first hit does, and the most a later one can make up for, in ticks */
    private static final int FIRST_HIT = 4, LONGEST_GAP = 14;
    /* Digging owed but not yet a whole tick */
    private static float work;
    private static long lastStrike;

    private static final LinkedList<Vec3d> path = new LinkedList<Vec3d>();
    private static final LinkedList<Long> times = new LinkedList<Long>();
    private static final Set<Integer> struck = new HashSet<Integer>();
    private static Vec3d lastPoint;
    private static boolean touching;
    private static int mineTicks;
    private static BlockPos minePos;
    private static net.minecraft.util.EnumFacing mineSide;

    private static final boolean[] claimed = new boolean[2];
    /* The hand drawing a bow or eating, or -1 */
    private static int drawHand = -1, eatHand = -1;
    private static boolean triggerWasDown, mouthLatched;
    private static boolean reported;

    private static final boolean[] atLadder = new boolean[2];
    private static final boolean[] gripWasDown = new boolean[2];
    private static final Vec3d[] handWas = new Vec3d[2];
    /* The hand holding on while climbing, or -1 */
    private static int climbHand = -1;

    /** True when this hand's grip is for holding a ladder or vine rather than its usual action. */
    public static boolean claimsGrip(int hand)
    {
        Minecraft mc = Minecraft.getMinecraft();
        /* Grips are oars in a boat */
        return HandGrips.holding(hand) || atLadder[hand] || climbHand == hand || VR.gestures() && mc.thePlayer != null && mc.thePlayer.getRidingEntity() instanceof EntityBoat;
    }

    public static boolean onLadder(int hand)
    {
        return atLadder[hand] || climbHand == hand;
    }

    /** Where a drawn bow is aimed from and toward, or null. */
    static Vec3d[] bowAim;

    /** True while a gesture is using an item, so letting go of the use button must not cancel it. */
    public static boolean holding()
    {
        return drawHand >= 0 || eatHand >= 0 || MotionMoves.guardHand >= 0;
    }

    /** True while a swing is digging, so the attack button being up must not cancel it. */
    public static boolean mining()
    {
        return mineTicks > 0;
    }

    /** True when this hand's trigger belongs to the bow. */
    public static boolean claims(int hand)
    {
        return claimed[hand];
    }

    private static void reset(Minecraft mc)
    {
        if (holding() && mc.thePlayer != null && mc.thePlayer.isHandActive())
        {
            mc.playerController.onStoppedUsingItem(mc.thePlayer);
        }

        stopMining(mc);
        drawHand = eatHand = -1;
        MotionMoves.reset();
        bowAim = null;
        claimed[0] = claimed[1] = false;
        atLadder[0] = atLadder[1] = false;
        stroke[0] = stroke[1] = 0;
        climbHand = -1;
        path.clear();
        times.clear();
        struck.clear();
        lastPoint = null;
    }

    private static void stopMining(Minecraft mc)
    {
        if (mineTicks > 0 && mc.playerController != null)
        {
            mc.playerController.resetBlockRemoving();
        }

        mineTicks = 0;
    }

    public static void tick(Minecraft mc)
    {
        EntityPlayerSP player = mc.thePlayer;
        MotionMoves.crawl(mc);

        if (!VR.isActive() || !VR.gestures() || player == null || mc.theWorld == null || mc.currentScreen != null || player.isSpectator() || !player.isEntityAlive() || player.isPlayerSleeping())
        {
            reset(mc);
            return;
        }

        if (!reported)
        {
            reported = true;
            System.out.println("[VR] Motion actions are running");
        }

        climb(mc, player);
        row(mc, player);
        bow(mc, player);
        eat(mc, player);
        MotionMoves.tick(mc, player);
        swing(mc, player);
        touch(mc, player);
        HandGrips.tick(mc, player);
    }

    private static final Vec3d[] touchWas = new Vec3d[2];
    private static final long[] touchedAt = new long[2];

    /** Push wooden doors, gates and trapdoors with your hand, and pet animals with an empty one. The idea comes from ImmersiveMC. */
    private static void touch(Minecraft mc, EntityPlayerSP player)
    {
        boolean handsOnly = VR.handsOnly();
        boolean key = mc.gameSettings.keyBindUseItem.isKeyDown();

        for (int hand = 0; hand < 2; ++hand)
        {
            Vec3d[] at = VR.hand(player, 1.0F, hand);
            Vec3d[] room = VR.roomHand(hand);

            if (at == null || room == null)
            {
                onPos[hand] = null;
                continue;
            }

            Vec3d moved = touchWas[hand] == null ? new Vec3d(0.0D, 0.0D, 0.0D) : room[0].subtract(touchWas[hand]);
            boolean moving = moved.lengthVector() > 0.025D;
            touchWas[hand] = room[0];
            long now = mc.theWorld.getTotalWorldTime();

            /* The hand is kept just outside solid blocks, so also try a little further on */
            Vec3d reach = at[0].add(at[0].subtract(player.getPositionEyes(1.0F)).normalize().scale(0.12D));
            BlockPos pos = openable(mc, at[0]);
            pos = pos != null ? pos : openable(mc, reach);
            onPos[hand] = pos;

            if (pos == null)
            {
                clicked[hand] = null;
            }

            /* Levers are taken hold of instead, in HandGrips */
            if (!VR.handTouch() || climbHand >= 0 || player.isSneaking() || player.isHandActive()
                    || pos != null && mc.theWorld.getBlockState(pos).getBlock() instanceof BlockLever)
            {
                continue;
            }

            /* A flick often carries the hand off the block, so the last one touched counts for a moment */
            if (pos != null)
            {
                lastOn[hand] = pos;
                lastOnAt[hand] = now;
            }

            double speed = moved.lengthVector();

            /* One use for each flick: the hand has to slow down before the next */
            if (speed < 0.03D)
            {
                flicked[hand] = false;
            }

            boolean onBlock = lastOn[hand] != null && Math.abs(now - lastOnAt[hand]) <= 2L;

            if (onBlock && speed > FLICK && !flicked[hand] && (!handsOnly || key) && Math.abs(now - touchedAt[hand]) >= 6L
                    && opensByHand(mc, lastOn[hand]) && !(mc.theWorld.getBlockState(lastOn[hand]).getBlock() instanceof BlockLever))
            {
                mc.playerController.processRightClickBlock(player, mc.theWorld, player.getHeldItem(enumHand(hand)), lastOn[hand], EnumFacing.UP, at[0], enumHand(hand));
                player.swingArm(enumHand(hand));
                flicked[hand] = true;
                touchedAt[hand] = now;
                VR.buzz(hand, 1500);
            }

            if (pos != null)
            {
                continue;
            }
            if (moving && Math.abs(now - touchedAt[hand]) >= 12L && player.getHeldItem(enumHand(hand)) == null)
            {
                for (Entity entity : mc.theWorld.getEntitiesWithinAABBExcludingEntity(player, new AxisAlignedBB(at[0].xCoord, at[0].yCoord, at[0].zCoord, at[0].xCoord, at[0].yCoord, at[0].zCoord).expandXyz(0.2D)))
                {
                    if (entity instanceof EntityAnimal && VR.enabled("im_pet"))
                    {
                        mc.theWorld.spawnParticle(EnumParticleTypes.HEART, at[0].xCoord, at[0].yCoord + 0.2D, at[0].zCoord, 0.0D, 0.0D, 0.0D, new int[0]);
                        touchedAt[hand] = now;
                        VR.buzz(hand, 700);
                        break;
                    }
                }
            }
        }
    }

    /* The hand-worked block each hand is on, and the one it last used */
    private static final BlockPos[] onPos = new BlockPos[2];
    private static final BlockPos[] clicked = new BlockPos[2];
    /* Metres a hand moves in one tick to count as a flick: a bit over one metre a second */
    private static final double FLICK = 0.06D;
    private static final BlockPos[] lastOn = new BlockPos[2];
    private static final long[] lastOnAt = new long[2];
    private static final boolean[] flicked = new boolean[2];

    /**
     * The door, gate, lever or button at this spot. Goes by the outline, as open gates, levers and buttons
     * have nothing solid for a ray to hit.
     */
    static BlockPos openable(Minecraft mc, Vec3d at)
    {
        for (double x = -0.1D; x <= 0.1D; x += 0.1D)
        {
            for (double y = -0.1D; y <= 0.1D; y += 0.1D)
            {
                for (double z = -0.1D; z <= 0.1D; z += 0.1D)
                {
                    BlockPos pos = new BlockPos(at.xCoord + x, at.yCoord + y, at.zCoord + z);

                    if (opensByHand(mc, pos) && mc.theWorld.getBlockState(pos).getBoundingBox(mc.theWorld, pos).offset(pos).expandXyz(0.1D).isVecInside(at))
                    {
                        return pos;
                    }
                }
            }
        }

        return null;
    }

    /** True when the use button should do nothing, because what it would work is left to your hands. */
    public static boolean leaveToHands(Minecraft mc)
    {
        /* The trigger that's holding a lever mustn't click it too */
        if (HandGrips.holding(0) || HandGrips.holding(1))
        {
            return true;
        }

        if (!VR.handsOnly() || !VR.handTouch() || mc.thePlayer.isSneaking())
        {
            return false;
        }

        RayTraceResult hit = mc.objectMouseOver;
        return onPos[0] != null || onPos[1] != null || hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK && opensByHand(mc, hit.getBlockPos());
    }

    /** Only wooden doors: anything that ignores the click would get your held block placed against it. */
    static boolean opens(Minecraft mc, BlockPos pos)
    {
        return opensByHand(mc, pos);
    }

    private static boolean opensByHand(Minecraft mc, BlockPos pos)
    {
        IBlockState state = mc.theWorld.getBlockState(pos);
        Block block = state.getBlock();
        return VR.immersive(block) && (block instanceof BlockLever || block instanceof net.minecraft.block.BlockButton || block instanceof BlockFenceGate || (block instanceof BlockDoor || block instanceof BlockTrapDoor) && state.getMaterial() == Material.WOOD);
    }

    /** True right up against the ladder or vine itself, not just anywhere in its block. */
    private static boolean climbable(Minecraft mc, Vec3d at)
    {
        return rung(mc, at) != null;
    }

    /** The ladder or vine block at this spot, or null. */
    private static BlockPos rung(Minecraft mc, Vec3d at)
    {
        /* The block here and the ones around, as the margin can spill over an edge */
        for (double x = -0.1D; x <= 0.1D; x += 0.1D)
        {
            for (double z = -0.1D; z <= 0.1D; z += 0.1D)
            {
                BlockPos pos = new BlockPos(at.xCoord + x, at.yCoord, at.zCoord + z);
                net.minecraft.block.state.IBlockState state = mc.theWorld.getBlockState(pos);

                if ((state.getBlock() == Blocks.LADDER || state.getBlock() == Blocks.VINE) && state.getBoundingBox(mc.theWorld, pos).offset(pos).expandXyz(0.1D).isVecInside(at))
                {
                    return pos;
                }
            }
        }

        return null;
    }

    /* The ladder or vine last held */
    private static BlockPos held;

    private static boolean isClimbBlock(Minecraft mc, BlockPos pos)
    {
        Block block = mc.theWorld.getBlockState(pos).getBlock();
        return block == Blocks.LADDER || block == Blocks.VINE;
    }

    /** At the top of what you're climbing, puts you standing on the block beside it. True if it did. */
    private static boolean mount(Minecraft mc, EntityPlayerSP player, double below)
    {
        if (held == null || !isClimbBlock(mc, held))
        {
            return false;
        }

        BlockPos top = held;

        while (isClimbBlock(mc, top.up()))
        {
            top = top.up();
        }

        if (player.posY < (double)top.getY() - below || player.onGround || Math.abs(player.posX - (double)top.getX() - 0.5D) > 1.2D || Math.abs(player.posZ - (double)top.getZ() - 0.5D) > 1.2D)
        {
            return false;
        }

        IBlockState state = mc.theWorld.getBlockState(top);
        /* A ladder's wall is behind it. A vine's is taken to be the way you face */
        net.minecraft.util.EnumFacing wall = state.getBlock() == Blocks.LADDER ? ((net.minecraft.util.EnumFacing)state.getValue(net.minecraft.block.BlockLadder.FACING)).getOpposite() : player.getHorizontalFacing();
        double dx = (double)(top.getX() + wall.getFrontOffsetX()) + 0.5D - player.posX;
        double dz = (double)(top.getZ() + wall.getFrontOffsetZ()) + 0.5D - player.posZ;
        double dy = (double)top.getY() + 1.01D - player.posY;
        AxisAlignedBB there = player.getEntityBoundingBox().offset(dx, dy, dz);

        /* Only with room to stand there and something underfoot */
        if (!mc.theWorld.getCollisionBoxes(player, there).isEmpty() || mc.theWorld.getCollisionBoxes(player, there.offset(0.0D, -0.3D, 0.0D)).isEmpty())
        {
            return false;
        }

        player.setPosition(player.posX + dx, player.posY + dy, player.posZ + dz);
        player.motionX = player.motionY = player.motionZ = 0.0D;
        player.fallDistance = 0.0F;
        climbHand = -1;
        held = null;
        return true;
    }

    private static boolean nearClimbable(Minecraft mc, Vec3d[] at)
    {
        return climbable(mc, at[0]) || climbable(mc, at[0].add(at[1].scale(0.1D)));
    }

    /** Grip a ladder or vine and pull: you move opposite to your hand. */
    private static void climb(Minecraft mc, EntityPlayerSP player)
    {
        boolean canClimb = VR.handClimbing() && !player.isRiding() && !player.capabilities.isFlying;

        for (int hand = 0; hand < 2; ++hand)
        {
            Vec3d[] at = VR.hand(player, 1.0F, hand);
            Vec3d[] room = VR.roomHand(hand);
            /* Grip or trigger both hold on */
            boolean grip = VR.buttons[hand][1] || VR.buttons[hand][4] || VR.trigger[hand] > 0.5F;
            boolean wasAt = atLadder[hand];
            atLadder[hand] = canClimb && at != null && nearClimbable(mc, at);

            /* The newest grip takes over, so you can go hand over hand */
            /* A buzz shows the hand has found something to hold */
            if (atLadder[hand] && !wasAt)
            {
                VR.buzz(hand, 500);
            }

            /* Squeezing just before you reach the rung counts too */
            if (grip && atLadder[hand] && (!gripWasDown[hand] || !wasAt))
            {
                climbHand = hand;
                handWas[hand] = room[0];
                held = rung(mc, at[0]) != null ? rung(mc, at[0]) : rung(mc, at[0].add(at[1].scale(0.1D)));
                VR.buzz(hand, 1500);
                System.out.println("[VR] Holding the ladder");
            }
            else if (climbHand == hand && (!grip || room == null || !canClimb))
            {
                climbHand = -1;

                /* Letting go above the last rung carries you over the ledge */
                if (!grip && !mount(mc, player, 0.6D) && !player.isOnLadder() && !player.onGround && climbable(mc, new Vec3d(player.posX, player.posY - 0.6D, player.posZ)))
                {
                    double yaw = Math.toRadians(player.rotationYaw);
                    player.motionX = -Math.sin(yaw) * 0.2D;
                    player.motionY = 0.35D;
                    player.motionZ = Math.cos(yaw) * 0.2D;
                }
            }

            gripWasDown[hand] = grip;
        }

        if (climbHand >= 0)
        {
            Vec3d[] room = VR.roomHand(climbHand);
            Vec3d pull = VR.roomToWorld(player, handWas[climbHand].subtract(room[0]));
            handWas[climbHand] = room[0];
            /* This replaces gravity for as long as you hold on */
            player.motionX = MathHelper.clamp_double(pull.xCoord, -0.3D, 0.3D);
            player.motionY = MathHelper.clamp_double(pull.yCoord, -0.3D, 0.3D);
            player.motionZ = MathHelper.clamp_double(pull.zCoord, -0.3D, 0.3D);
            player.fallDistance = 0.0F;

            /* Still pulling yourself up as you reach the top */
            if (pull.yCoord > 0.01D && mount(mc, player, 0.1D))
            {
                VR.buzz(0, 1500);
                VR.buzz(1, 1500);
            }
        }
    }

    private static final Vec3d[] oarWas = new Vec3d[2];
    /* Ticks each hand's stroke still counts for, so the boat doesn't stutter */
    private static final int[] stroke = new int[2];

    public static boolean rowing(int hand)
    {
        return stroke[hand] > 0;
    }

    /** In a boat, hold grip and pull back like an oar. Both hands go forward, one hand turns away from its side. */
    private static void row(Minecraft mc, EntityPlayerSP player)
    {
        Entity boat = player.getRidingEntity();

        for (int hand = 0; hand < 2; ++hand)
        {
            Vec3d[] room = VR.roomHand(hand);
            stroke[hand] = Math.max(0, stroke[hand] - 1);

            if (!(boat instanceof EntityBoat) || room == null || !VR.buttons[hand][1])
            {
                oarWas[hand] = null;
                continue;
            }

            if (oarWas[hand] != null)
            {
                Vec3d move = VR.roomToWorld(player, room[0].subtract(oarWas[hand]));
                double yaw = Math.toRadians(boat.rotationYaw);
                double ahead = -move.xCoord * Math.sin(yaw) + move.zCoord * Math.cos(yaw);

                if (ahead < -0.015D)
                {
                    stroke[hand] = 5;

                    if (player.ticksExisted % 3 == 0)
                    {
                        VR.buzz(hand, 800);
                    }
                }
            }

            oarWas[hand] = room[0];
        }
    }

    private static boolean holds(EntityPlayerSP player, int hand, EnumAction... actions)
    {
        ItemStack stack = player.getHeldItem(enumHand(hand));

        if (stack != null)
        {
            for (EnumAction action : actions)
            {
                if (stack.getItemUseAction() == action)
                {
                    return true;
                }
            }
        }

        return false;
    }

    private static EnumHand enumHand(int hand)
    {
        return hand == 1 ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND;
    }

    private static void use(Minecraft mc, EntityPlayerSP player, int hand)
    {
        mc.playerController.processRightClick(player, mc.theWorld, player.getHeldItem(enumHand(hand)), enumHand(hand));
    }

    /** Items you work with your hands, so the use button leaves them alone. */
    public static boolean handWorked(ItemStack stack)
    {
        if (!VR.handsOnly() || stack == null)
        {
            return false;
        }

        EnumAction action = stack.getItemUseAction();
        return action == EnumAction.BOW || action == EnumAction.EAT || action == EnumAction.DRINK || action == EnumAction.BLOCK || Spyglass.is(stack)
                || stack.getItem() instanceof net.minecraft.item.ItemFishingRod;
    }

    static boolean slingshot(ItemStack stack)
    {
        return stack != null && stack.getItem() instanceof ItemSlingshot;
    }

    /** True while the right hand's slingshot is being pulled back. */
    static boolean stretching()
    {
        return drawHand == 0;
    }

    /** How hard a slingshot shoots for this distance between your hands: full at about 45 cm. */
    private static float draw(double apart)
    {
        return MathHelper.clamp_float((float)((apart / VR.scale() - 0.1D) / 0.4D), 0.0F, 1.0F);
    }

    /** How far this player's own string is pulled by hand right now, 0 to 1, or -1 if it isn't. */
    public static float pullOf(net.minecraft.entity.EntityLivingBase entity)
    {
        Vec3d[] one = VR.roomHand(0);
        Vec3d[] other = VR.roomHand(1);
        return drawHand < 0 || !VR.isActive() || entity != Minecraft.getMinecraft().thePlayer || one == null || other == null ? -1.0F : draw(one[0].distanceTo(other[0]) * VR.scale());
    }

    /** Hold the trigger of your free hand next to the bow, pull back, let go. */
    private static void bow(Minecraft mc, EntityPlayerSP player)
    {
        int bow = holds(player, 1, EnumAction.BOW) ? 1 : (holds(player, 0, EnumAction.BOW) ? 0 : -1);
        claimed[0] = claimed[1] = false;

        if (bow < 0)
        {
            if (drawHand >= 0)
            {
                drawHand = -1;
                bowAim = null;
            }

            return;
        }

        int pull = 1 - bow;
        Vec3d[] bowAt = VR.hand(player, 1.0F, bow);
        Vec3d[] pullAt = VR.hand(player, 1.0F, pull);

        if (bowAt == null || pullAt == null)
        {
            return;
        }

        boolean down = VR.trigger[pull] > 0.5F || VR.buttons[pull][4];
        double apart = bowAt[0].distanceTo(pullAt[0]);

        if (drawHand < 0)
        {
            /* Only taken near the bow, so it can still work doors and levers */
            claimed[pull] = apart < 0.25D * VR.scale();

            if (apart < 0.25D * VR.scale() && down && !triggerWasDown && !player.isHandActive())
            {
                use(mc, player, bow);

                if (player.isHandActive())
                {
                    drawHand = pull;
                    VR.buzz(pull, 1500);
                }
            }
        }
        else
        {
            claimed[drawHand] = true;
            /* The arrow flies where the bow hand points. The other hand only sets how far it's drawn */
            /* The slingshot is aimed with the cursor of the hand holding it instead */
            bowAim = slingshot(player.getHeldItem(enumHand(bow))) ? null : new Vec3d[] {bowAt[0], bowAt[1]};

            if (!player.isHandActive())
            {
                drawHand = -1;
                bowAim = null;
            }
            else if (!down)
            {
                if (MotionMoves.serverCrawls)
                {
                    PacketBuffer data = new PacketBuffer(Unpooled.buffer());
                    data.writeFloat(draw(apart));
                    player.connection.sendPacket(new CPacketCustomPayload("MC|VRDraw", data));
                }

                mc.playerController.onStoppedUsingItem(player);
                VR.buzz(bow, 2500);
                drawHand = -1;
                bowAim = null;
            }
            else if (slingshot(player.getHeldItem(enumHand(bow))))
            {
                /* The buzz grows as the band stretches */
                if (player.ticksExisted % 3 == 0)
                {
                    VR.buzz(pull, 200 + (int)(draw(apart) * 1200.0F));
                }
            }
            else if (player.ticksExisted % 3 == 0)
            {
                VR.buzz(pull, 200 + (int)(draw(apart) * 1200.0F));
            }
        }

        triggerWasDown = down;
    }

    /** Food and drink held at your mouth is eaten. */
    private static void eat(Minecraft mc, EntityPlayerSP player)
    {
        if (drawHand >= 0)
        {
            return;
        }

        int near = -1;
        Vec3d mouth = player.getPositionEyes(1.0F).add(VR.headOffset(player)).add(player.getLookVec().scale(0.08D * VR.scale())).addVector(0.0D, -0.1D * VR.scale(), 0.0D);

        for (int hand = 0; hand < 2; ++hand)
        {
            Vec3d[] at = VR.hand(player, 1.0F, hand);

            if (at != null && holds(player, hand, EnumAction.EAT, EnumAction.DRINK) && at[0].add(at[1].scale(0.08D * VR.scale())).distanceTo(mouth) < 0.36D * VR.scale())
            {
                near = hand;
                break;
            }
        }

        if (near < 0)
        {
            if (eatHand >= 0 && player.isHandActive())
            {
                mc.playerController.onStoppedUsingItem(player);
            }

            eatHand = -1;
            mouthLatched = false;
        }
        else if (eatHand >= 0)
        {
            if (!player.isHandActive())
            {
                /* Done. Move it away before taking another */
                eatHand = -1;
            }
            else if (player.ticksExisted % 4 == 0)
            {
                VR.buzz(eatHand, 700);
            }
        }
        else if (!mouthLatched && !player.isHandActive())
        {
            mouthLatched = true;
            use(mc, player, near);
            System.out.println("[VR] Food at mouth, eating: " + player.isHandActive());

            if (player.isHandActive())
            {
                eatHand = near;
            }
        }
    }

    /** Hitting and mining with the right hand by swinging it. */
    private static void swing(Minecraft mc, EntityPlayerSP player)
    {
        Vec3d[] hand = VR.hand(player, 1.0F, 1);
        Vec3d[] room = VR.roomHand(1);

        if (hand == null || room == null || climbHand >= 0 || player.isHandActive() || player.getHeldItemMainhand() != null && player.getHeldItemMainhand().getItem() instanceof net.minecraft.item.ItemFishingRod || VR.teleporting() && VR.teleportAiming())
        {
            path.clear();
            times.clear();
            lastPoint = null;
            stopMining(mc);
            return;
        }

        long now = Minecraft.getSystemTime();

        if (times.isEmpty() || now - times.getLast().longValue() >= 20L)
        {
            path.add(room[0].add(room[1].scale(0.3D)));
            times.add(Long.valueOf(now));

            while (now - times.getFirst().longValue() > SPEED_WINDOW)
            {
                path.removeFirst();
                times.removeFirst();
            }
        }

        double travelled = 0.0D;
        Vec3d previous = null;

        for (Vec3d point : path)
        {
            travelled += previous == null ? 0.0D : previous.distanceTo(point);
            previous = point;
        }

        long span = now - times.getFirst().longValue();
        double speed = span < 100L ? 0.0D : travelled * 1000.0D / (double)span;
        boolean swinging = speed > SWING_SPEED * (player.isCreative() ? 1.5D : 1.0D);

        ItemStack stack = player.getHeldItemMainhand();
        boolean sword = stack != null && stack.getItem() instanceof ItemSword;
        boolean tool = stack != null && (stack.getItem() instanceof ItemTool || stack.getItem() instanceof ItemHoe);
        double length = sword ? 0.6D : (tool ? 0.35D : (stack != null ? 0.2D : 0.12D));
        double reach = sword ? 3.5D : (tool ? 3.0D : 2.5D);
        Vec3d point = hand[0].add(hand[1].scale(length + 0.4D));

        /* In creative only a sword swings; everything else uses the attack button */
        swinging &= !player.isCreative() || sword;

        if (!swinging)
        {
            struck.clear();
            touching = false;
        }
        else
        {
            hitEntities(mc, player, hand, hand[0].add(hand[1].scale(reach)));
            hitBlock(mc, player, hand[0], point, sword);
        }

        lastPoint = point;

        /* Damage only comes from strikes. This just forgets a block you've stopped hitting */
        if (mineTicks > 0 && (--mineTicks == 0 || mc.theWorld.isAirBlock(minePos) || hand[0].distanceTo(new Vec3d(minePos).addVector(0.5D, 0.5D, 0.5D)) > 5.0D))
        {
            mineTicks = 1;
            stopMining(mc);
        }
    }

    private static void hitEntities(Minecraft mc, EntityPlayerSP player, Vec3d[] hand, Vec3d tip)
    {
        AxisAlignedBB swept = new AxisAlignedBB(Math.min(hand[0].xCoord, tip.xCoord), Math.min(hand[0].yCoord, tip.yCoord), Math.min(hand[0].zCoord, tip.zCoord), Math.max(hand[0].xCoord, tip.xCoord), Math.max(hand[0].yCoord, tip.yCoord), Math.max(hand[0].zCoord, tip.zCoord));

        for (Entity entity : mc.theWorld.getEntitiesWithinAABBExcludingEntity(player, swept))
        {
            if (!entity.canBeCollidedWith() || entity == player.getRidingEntity() || struck.contains(Integer.valueOf(entity.getEntityId())))
            {
                continue;
            }

            AxisAlignedBB box = entity.getEntityBoundingBox().expandXyz(0.45D);

            /* The blade has to cross it, and no wall may be between your head and your hand */
            if ((box.isVecInside(hand[0]) || box.calculateIntercept(hand[0], tip) != null) && mc.theWorld.rayTraceBlocks(player.getPositionEyes(1.0F), hand[0], false, true, false) == null)
            {
                struck.add(Integer.valueOf(entity.getEntityId()));
                mc.playerController.attackEntity(player, entity);
                player.swingArm(EnumHand.MAIN_HAND);
                VR.buzz(1, 2000);
            }
        }
    }

    private static void hitBlock(Minecraft mc, EntityPlayerSP player, Vec3d from, Vec3d point, boolean sword)
    {
        if (!struck.isEmpty())
        {
            return;
        }

        RayTraceResult hit = lastPoint == null ? null : mc.theWorld.rayTraceBlocks(lastPoint, point, false, false, false);

        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK)
        {
            hit = mc.theWorld.rayTraceBlocks(from, point, false, false, false);
        }

        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK)
        {
            touching = false;
            return;
        }

        BlockPos pos = hit.getBlockPos();

        if (QuickHands.inUse(pos))
        {
            return;
        }

        /* Swords only break what gives way at once, like grass */
        if (sword && mc.theWorld.getBlockState(pos).getBlock() != net.minecraft.init.Blocks.WEB && mc.theWorld.getBlockState(pos).getPlayerRelativeBlockHardness(player, mc.theWorld, pos) < 1.0F)
        {
            return;
        }

        long now = Minecraft.getSystemTime();

        /* One strike each time it goes in, or a quarter second apart if it stays in */
        if (touching && now - lastStrike < 250L)
        {
            return;
        }

        /* Holding the trigger already mines at the normal speed, so don't add to it */
        if (mc.gameSettings.keyBindAttack.isKeyDown())
        {
            return;
        }

        long gap = (now - lastStrike) / 50L;
        boolean fresh = mineTicks == 0 || !pos.equals(minePos);
        touching = true;
        lastStrike = now;

        if (fresh)
        {
            work = 0.0F;
            minePos = pos;
            mineSide = hit.sideHit;
            mc.playerController.clickBlock(pos, mineSide);
        }

        if (!player.isCreative())
        {
            /* A hit digs for the time since the last one, so swinging faster or harder is no faster than holding the button */
            work += (float)(fresh ? FIRST_HIT : Math.min(gap, (long)LONGEST_GAP)) * VR.miningPower();
            int ticks = (int)work;
            work -= (float)ticks;

            for (int i = 0; i < ticks && !mc.theWorld.isAirBlock(pos); ++i)
            {
                mc.playerController.clearHitDelay();
                mc.playerController.onPlayerDamageBlock(pos, mineSide);
            }
        }

        /* Creative breaks one block a strike */
        mineTicks = player.isCreative() || mc.theWorld.isAirBlock(pos) ? 0 : MINE_TICKS;
        mc.effectRenderer.addBlockHitEffects(pos, hit.sideHit);
        player.swingArm(EnumHand.MAIN_HAND);
        VR.buzz(1, 1500);
    }
}
