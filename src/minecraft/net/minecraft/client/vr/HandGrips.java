package net.minecraft.client.vr;

import net.minecraft.block.BlockLever;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.VertexBuffer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Things a tracked hand takes hold of: levers that follow your hand, and chest lids you flip. */
public class HandGrips
{
    /** Levers left out of the world's own drawing, as they're drawn moving here instead. */
    public static final java.util.Set<BlockPos> hidden = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<BlockPos, Boolean>());

    /* A lever in someone else's hand */
    private static class Other
    {
        float angle, shown;
        int age, after;
    }

    private static final java.util.Map<BlockPos, Other> others = new java.util.HashMap<BlockPos, Other>();
    private static Object world;

    private static BlockPos lever;
    private static IBlockState leverState;
    private static int leverHand = -1, after, wait;
    /* Degrees, as in the block model: -45 is on, 45 is off */
    private static float angle, shown, offset;

    private static final float[] lidTravel = new float[2];
    private static final Vec3d[] lidWas = new Vec3d[2];

    /** True while this hand has a lever, so its grip does nothing else. */
    static boolean holding(int hand)
    {
        return leverHand == hand;
    }

    static void tick(Minecraft mc, EntityPlayerSP player)
    {
        levers(mc, player);
        lids(mc, player);
    }

    private static boolean closed(Minecraft mc, int hand)
    {
        return mc.gameSettings.keyBindUseItem.isKeyDown() || VR.buttons[hand][1] || VR.trigger[hand] > 0.5F;
    }

    private static void levers(Minecraft mc, EntityPlayerSP player)
    {
        wait = Math.max(0, wait - 1);

        if (lever != null && mc.theWorld.getBlockState(lever).getBlock() != Blocks.LEVER)
        {
            drop(mc);
            lever = null;
        }

        if (leverHand >= 0)
        {
            Vec3d[] at = VR.hand(player, 1.0F, leverHand);

            if (at == null || !closed(mc, leverHand) || player.getDistanceSq(lever) > 25.0D)
            {
                leverHand = -1;
                /* Let go and it settles on whichever side it's nearer */
                use(mc, player, angle < 0.0F, 1);
                angle = angle < 0.0F ? -45.0F : 45.0F;
                after = 10;
                send(mc, true);
                return;
            }

            angle = MathHelper.clamp_float(handAngle(leverState, lever, at[0]) + offset, -45.0F, 45.0F);

            if (player.ticksExisted % 2 == 0)
            {
                send(mc, false);
            }

            if (Math.abs(angle) > 15.0F)
            {
                use(mc, player, angle < 0.0F, leverHand);
            }

            return;
        }

        if (after > 0)
        {
            if (--after == 4)
            {
                drop(mc);
            }
            else if (after == 0)
            {
                lever = null;
            }
        }

        if (!VR.handTouch() || player.isSneaking() || player.isSpectator())
        {
            return;
        }

        for (int hand = 0; hand < 2; ++hand)
        {
            Vec3d[] at = VR.hand(player, 1.0F, hand);

            if (at == null || !closed(mc, hand))
            {
                continue;
            }

            BlockPos pos = VRGestures.openable(mc, at[0]);
            pos = pos != null ? pos : VRGestures.openable(mc, at[0].add(at[0].subtract(player.getPositionEyes(1.0F)).normalize().scale(0.12D)));

            if (pos != null && mc.theWorld.getBlockState(pos).getBlock() == Blocks.LEVER)
            {
                drop(mc);
                lever = pos;
                leverState = mc.theWorld.getBlockState(pos);
                leverHand = hand;
                angle = shown = leverState.getValue(BlockLever.POWERED).booleanValue() ? -45.0F : 45.0F;
                /* Moves by how far your hand turns, so it doesn't jump to you */
                offset = angle - handAngle(leverState, pos, at[0]);
                after = 0;
                others.remove(pos);
                hide(mc, pos, true);
                VR.buzz(hand, 1500);
                return;
            }
        }
    }

    private static void hide(Minecraft mc, BlockPos pos, boolean hide)
    {
        if (hide ? hidden.add(pos) : hidden.remove(pos))
        {
            mc.theWorld.markBlockRangeForRenderUpdate(pos, pos);
        }
    }

    private static void drop(Minecraft mc)
    {
        if (lever != null)
        {
            hide(mc, lever, false);
        }
    }

    private static void send(Minecraft mc, boolean released)
    {
        net.minecraft.network.PacketBuffer data = new net.minecraft.network.PacketBuffer(io.netty.buffer.Unpooled.buffer());
        data.writeBlockPos(lever);
        data.writeFloat(angle);
        data.writeBoolean(released);
        mc.getConnection().sendPacket(new net.minecraft.network.play.client.CPacketCustomPayload(net.minecraft.tileentity.LeverSync.CHANNEL, data));
    }

    /** Another player's lever moved. Runs on the main thread. */
    public static void received(net.minecraft.network.PacketBuffer data)
    {
        Minecraft mc = Minecraft.getMinecraft();
        BlockPos pos = data.readBlockPos();
        float angle = data.readFloat();
        boolean released = data.readBoolean();

        if (mc.theWorld == null || mc.theWorld.getBlockState(pos).getBlock() != Blocks.LEVER || pos.equals(lever) && leverHand >= 0)
        {
            return;
        }

        Other other = others.get(pos);

        if (other == null)
        {
            other = new Other();
            other.shown = mc.theWorld.getBlockState(pos).getValue(BlockLever.POWERED).booleanValue() ? -45.0F : 45.0F;
            others.put(pos, other);
            hide(mc, pos, true);
        }

        other.angle = angle;
        other.age = 0;
        other.after = released ? 10 : 0;
    }

    /** Once a tick for everyone: puts other players' levers back once they let go. */
    static void others(Minecraft mc)
    {
        if (world != mc.theWorld)
        {
            world = mc.theWorld;
            others.clear();
            hidden.clear();
            lever = null;
            leverHand = -1;
        }

        for (java.util.Iterator<java.util.Map.Entry<BlockPos, Other>> it = others.entrySet().iterator(); it.hasNext();)
        {
            java.util.Map.Entry<BlockPos, Other> entry = it.next();
            Other other = entry.getValue();
            boolean gone = mc.theWorld.getBlockState(entry.getKey()).getBlock() != Blocks.LEVER;

            if (other.after > 0 && --other.after == 4)
            {
                hide(mc, entry.getKey(), false);
            }

            /* Drawn a little past handing back to the world, so it never blinks. Silence means they left */
            if (gone || other.after == 0 && !hidden.contains(entry.getKey()) || ++other.age > 40)
            {
                hide(mc, entry.getKey(), false);
                it.remove();
            }
        }
    }

    private static void use(Minecraft mc, EntityPlayerSP player, boolean on, int hand)
    {
        IBlockState state = mc.theWorld.getBlockState(lever);

        if (wait == 0 && state.getBlock() == Blocks.LEVER && state.getValue(BlockLever.POWERED).booleanValue() != on)
        {
            EnumHand with = hand == 1 ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND;
            mc.playerController.processRightClickBlock(player, mc.theWorld, player.getHeldItem(with), lever, EnumFacing.UP, new Vec3d(lever.getX() + 0.5D, lever.getY() + 0.5D, lever.getZ() + 0.5D), with);
            VR.buzz(hand, 2500);
            wait = 4;
        }
    }

    /* How the block model is turned for each way a lever can face: degrees about x, then y */
    private static float[] turn(IBlockState state)
    {
        String name = state.getValue(BlockLever.FACING).getName();

        if (name.equals("down_z")) return new float[] {180.0F, 180.0F};
        if (name.equals("down_x")) return new float[] {180.0F, 90.0F};
        if (name.equals("up_z")) return new float[] {0.0F, 0.0F};
        if (name.equals("up_x")) return new float[] {0.0F, 270.0F};
        if (name.equals("east")) return new float[] {90.0F, 90.0F};
        if (name.equals("west")) return new float[] {90.0F, 270.0F};
        if (name.equals("south")) return new float[] {90.0F, 180.0F};
        return new float[] {90.0F, 0.0F};
    }

    /** Where the hand is around the lever's pivot, in the model's own terms. */
    private static float handAngle(IBlockState state, BlockPos lever, Vec3d hand)
    {
        float[] turn = turn(state);
        double x = hand.xCoord - lever.getX() - 0.5D, y = hand.yCoord - lever.getY() - 0.5D, z = hand.zCoord - lever.getZ() - 0.5D;
        double b = Math.toRadians(turn[1]), a = Math.toRadians(turn[0]);
        /* Undo the y turn, then the x turn */
        double z1 = x * Math.sin(b) + z * Math.cos(b);
        double y2 = y * Math.cos(a) - z1 * Math.sin(a);
        double z2 = y * Math.sin(a) + z1 * Math.cos(a);
        return (float)Math.toDegrees(Math.atan2(z2, y2 + 0.5D - 0.0625D));
    }

    /** Flick your hand up through a lid to open it, and down through it to shut it. */
    private static void lids(Minecraft mc, EntityPlayerSP player)
    {
        for (int hand = 0; hand < 2; ++hand)
        {
            Vec3d[] at = VR.hand(player, 1.0F, hand);
            Vec3d[] room = VR.roomHand(hand);

            if (at == null || room == null || player.isSneaking())
            {
                lidTravel[hand] = 0.0F;
                lidWas[hand] = null;
                continue;
            }

            double rise = lidWas[hand] == null ? 0.0D : (room[0].yCoord - lidWas[hand].yCoord) / VR.scale();
            lidWas[hand] = room[0];
            BlockPos pos = new BlockPos(at[0].xCoord, at[0].yCoord - 0.7D, at[0].zCoord);
            double height = at[0].yCoord - pos.getY();
            boolean near = QuickHands.isChestAt(mc, pos) && VR.immersive(mc.theWorld.getBlockState(pos).getBlock()) && height < 1.4D && (!VR.handsOnly() || mc.gameSettings.keyBindUseItem.isKeyDown());

            /* Only a quick stroke counts, so reaching for a floating item doesn't shut it */
            lidTravel[hand] = near && Math.abs(rise) > 0.025D && rise * lidTravel[hand] >= 0.0D ? lidTravel[hand] + (float)rise : 0.0F;

            if (lidTravel[hand] > 0.18F && !QuickHands.chestOpen(mc, pos))
            {
                QuickHands.openChest(mc, pos, true);
                VR.buzz(hand, 2000);
                lidTravel[hand] = 0.0F;
            }
            else if (lidTravel[hand] < -0.22F && height < 1.05D && QuickHands.chestOpen(mc, pos))
            {
                QuickHands.openChest(mc, pos, false);
                VR.buzz(hand, 2000);
                lidTravel[hand] = 0.0F;
            }
        }
    }

    /** Draws the held lever, following your hand smoothly from frame to frame. */
    static void render(Minecraft mc, Entity view, float partialTicks)
    {
        if (mc.thePlayer == null)
        {
            return;
        }

        /* Eased by time passed, so it's as smooth at any frame rate and in both eyes */
        long now = Minecraft.getSystemTime();
        float ease = 1.0F - (float)Math.exp(-Math.min(100L, now - lastFrame) / 40.0D);
        lastFrame = now;

        for (java.util.Map.Entry<BlockPos, Other> entry : others.entrySet())
        {
            Other other = entry.getValue();
            IBlockState state = mc.theWorld.getBlockState(entry.getKey());

            if (state.getBlock() == Blocks.LEVER)
            {
                other.shown += (other.angle - other.shown) * ease;
                draw(mc, view, partialTicks, entry.getKey(), state, other.shown);
            }
        }

        if (lever == null)
        {
            return;
        }

        if (leverHand >= 0)
        {
            Vec3d[] at = VR.hand(mc.thePlayer, partialTicks, leverHand);

            if (at != null)
            {
                angle = MathHelper.clamp_float(handAngle(leverState, lever, at[0]) + offset, -45.0F, 45.0F);
            }
        }

        shown += (angle - shown) * ease;
        draw(mc, view, partialTicks, lever, leverState, shown);
    }

    private static long lastFrame;

    private static void draw(Minecraft mc, Entity view, float partialTicks, BlockPos lever, IBlockState state, float shown)
    {
        float[] turn = turn(state);
        int light = mc.theWorld.getCombinedLight(lever, 0);
        mc.entityRenderer.enableLightmap();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)(light % 65536), (float)(light / 65536));
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        /* Solid, whatever was drawn before. Each is switched both ways so it takes even if something changed it directly */
        GlStateManager.enableBlend();
        GlStateManager.disableBlend();
        GlStateManager.disableDepth();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.depthMask(true);
        GlStateManager.disableAlpha();
        GlStateManager.enableAlpha();
        GlStateManager.disableTexture2D();
        GlStateManager.enableTexture2D();
        GlStateManager.resetColor();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.pushMatrix();
        GlStateManager.translate(lever.getX() + 0.5D - (view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks),
                lever.getY() + 0.5D - (view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks),
                lever.getZ() + 0.5D - (view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks));
        GlStateManager.rotate(-turn[1], 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-turn[0], 1.0F, 0.0F, 0.0F);
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);
        box(mc.getTextureMapBlocks().getAtlasSprite("minecraft:blocks/cobblestone"), 5, 0, 4, 11, 3, 12, 5, 4, 11, 12, 4, 0, 12, 3);
        GlStateManager.translate(0.5F, 0.0625F, 0.5F);
        GlStateManager.rotate(shown, 1.0F, 0.0F, 0.0F);
        GlStateManager.translate(-0.5F, -0.0625F, -0.5F);
        box(mc.getTextureMapBlocks().getAtlasSprite("minecraft:blocks/lever"), 7, 1, 7, 9, 11, 9, 7, 6, 9, 8, 7, 6, 9, 16);
        GlStateManager.popMatrix();
        GlStateManager.enableCull();
        mc.entityRenderer.disableLightmap();
    }

    /** A box in sixteenths of a block, with one patch of texture for its ends and one for its sides. */
    private static void box(TextureAtlasSprite sprite, int x1, int y1, int z1, int x2, int y2, int z2, int eu1, int ev1, int eu2, int ev2, int su1, int sv1, int su2, int sv2)
    {
        double a = x1 / 16.0D, b = y1 / 16.0D, c = z1 / 16.0D, d = x2 / 16.0D, e = y2 / 16.0D, f = z2 / 16.0D;
        face(sprite, 1.0F, eu1, ev1, eu2, ev2, a, e, c, d, e, c, d, e, f, a, e, f);
        face(sprite, 0.5F, eu1, ev1, eu2, ev2, a, b, f, d, b, f, d, b, c, a, b, c);
        face(sprite, 0.8F, su1, sv1, su2, sv2, d, e, c, a, e, c, a, b, c, d, b, c);
        face(sprite, 0.8F, su1, sv1, su2, sv2, a, e, f, d, e, f, d, b, f, a, b, f);
        face(sprite, 0.6F, su1, sv1, su2, sv2, a, e, c, a, e, f, a, b, f, a, b, c);
        face(sprite, 0.6F, su1, sv1, su2, sv2, d, e, f, d, e, c, d, b, c, d, b, f);
    }

    private static void face(TextureAtlasSprite sprite, float shade, int u1, int v1, int u2, int v2, double... p)
    {
        int[] u = {u1, u2, u2, u1};
        int[] v = {v1, v1, v2, v2};
        Tessellator tessellator = Tessellator.getInstance();
        VertexBuffer buffer = tessellator.getBuffer();
        GlStateManager.color(shade, shade, shade, 1.0F);
        buffer.begin(7, DefaultVertexFormats.POSITION_TEX);

        for (int i = 0; i < 4; ++i)
        {
            buffer.pos(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).tex((double)sprite.getInterpolatedU(u[i]), (double)sprite.getInterpolatedV(v[i])).endVertex();
        }

        tessellator.draw();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
