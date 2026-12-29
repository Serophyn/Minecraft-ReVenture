package net.minecraft.client.vr;

import io.netty.buffer.Unpooled;
import java.nio.FloatBuffer;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumHand;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSlingshot;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Lets players see each other's heads and hands move. */
public class VRSync
{
    /* Which way the head faces and how low it is, then for each hand where it is from the feet, where it points and which way is up */
    private static class Pose
    {
        float yaw, pitch, roll;
        /* How far the head is below standing height, in blocks */
        float drop;
        boolean lying;
        /* The way the body faced, only known for your own */
        float body;
        final float[][] hands = new float[2][];
        Pose before;
        long at;
    }

    private static final Map<Integer, Pose> others = new ConcurrentHashMap<Integer, Pose>();
    private static Pose self;
    private static boolean sharing;
    /* The player whose whole body is being drawn, so first person arms are left alone */
    private static Entity drawing;
    private static final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);

    /** Whether this player is in a headset, as far as this client knows. */
    public static boolean inHeadset(Entity entity)
    {
        return entity == Minecraft.getMinecraft().thePlayer ? VR.isActive() : others.containsKey(Integer.valueOf(entity.getEntityId()));
    }

    /** Set only while your own body is being drawn from your own eyes. */
    public static boolean firstPerson;

    public static boolean ownBody(Entity entity)
    {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.thePlayer;
        return entity == player && VR.isActive() && VR.firstPersonBody() && !player.isSpectator() && !player.isPlayerSleeping() && !player.isElytraFlying();
    }

    /** Where to draw your own body: under your real head, and a little back so you don't see inside it. */
    public static Vec3d bodyShift(EntityLivingBase player, float partial)
    {
        Vec3d head = VR.headOffset(player);
        double yaw = Math.toRadians(bodyYaw(player, partial));
        return new Vec3d(head.xCoord + Math.sin(yaw) * 0.25D, 0.0D, head.zCoord - Math.cos(yaw) * 0.25D);
    }

    static void clear()
    {
        others.clear();
        eases.clear();
        self = null;
        sharing = false;
    }

    /** Once a tick: notes where your head and hands are, and tells the server. */
    static void send(Minecraft mc)
    {
        EntityPlayerSP player = mc.thePlayer;
        boolean active = VR.isActive();
        Pose pose = null;

        if (active)
        {
            pose = new Pose();
            float[] state = VR.headState(player);
            pose.yaw = state == null ? player.rotationYaw : state[0];
            pose.pitch = state == null ? player.rotationPitch : state[1];
            pose.roll = state == null ? 0.0F : state[2];
            pose.drop = state == null ? 0.0F : state[3];
            pose.lying = state != null && state[4] > 0.5F;
            pose.body = player.renderYawOffset;
            pose.at = Minecraft.getSystemTime();

            for (int hand = 0; hand < 2; ++hand)
            {
                Vec3d[] at = VR.hand(player, 1.0F, hand);
                Vec3d up = VR.handUp(player, hand);

                if (at != null && up != null)
                {
                    pose.hands[hand] = new float[] {(float)(at[0].xCoord - player.posX), (float)(at[0].yCoord - player.posY), (float)(at[0].zCoord - player.posZ),
                        (float)at[1].xCoord, (float)at[1].yCoord, (float)at[1].zCoord, (float)up.xCoord, (float)up.yCoord, (float)up.zCoord};
                }
            }

            pose.before = self;

            if (self != null)
            {
                self.before = null;
            }
        }

        self = pose;

        if (!MotionMoves.serverCrawls || !active && !sharing)
        {
            return;
        }

        sharing = active;
        PacketBuffer data = new PacketBuffer(Unpooled.buffer());
        data.writeBoolean(active);
        data.writeFloat(pose == null ? 0.0F : pose.yaw);
        data.writeFloat(pose == null ? 0.0F : pose.pitch);
        data.writeFloat(pose == null ? 0.0F : pose.roll);
        data.writeFloat(pose == null ? 0.0F : pose.drop);
        data.writeBoolean(pose != null && pose.lying);

        for (int hand = 0; hand < 2; ++hand)
        {
            float[] p = pose == null ? null : pose.hands[hand];
            data.writeBoolean(p != null);

            /* Always the same length, which the server checks */
            for (int i = 0; i < 9; ++i)
            {
                data.writeFloat(p == null ? 0.0F : p[i]);
            }
        }

        player.connection.sendPacket(new CPacketCustomPayload("MC|VRPose", data));
    }

    public static void receive(PacketBuffer data)
    {
        int id = data.readInt();

        if (!data.readBoolean())
        {
            others.remove(Integer.valueOf(id));
            return;
        }

        Pose pose = new Pose();
        pose.yaw = data.readFloat();
        pose.pitch = data.readFloat();
        pose.roll = data.readFloat();
        pose.drop = data.readFloat();
        pose.lying = data.readBoolean();

        for (int hand = 0; hand < 2; ++hand)
        {
            boolean there = data.readBoolean();
            float[] p = new float[9];

            for (int i = 0; i < 9; ++i)
            {
                p[i] = data.readFloat();
            }

            pose.hands[hand] = there ? p : null;
        }

        Pose last = others.get(Integer.valueOf(id));

        if (last != null)
        {
            last.before = null;
        }

        pose.before = last;
        pose.at = Minecraft.getSystemTime();
        others.put(Integer.valueOf(id), pose);
    }

    private static Pose of(Entity entity)
    {
        if (entity == Minecraft.getMinecraft().thePlayer)
        {
            return self;
        }

        Pose pose = others.get(Integer.valueOf(entity.getEntityId()));
        /* Forget someone who has gone quiet */
        return pose == null || Minecraft.getSystemTime() - pose.at > 1000L ? null : pose;
    }

    /* 0 attached arms, 1 detached arms, 2 hands */
    private static int style(Entity entity)
    {
        return VR.bodyStyle(entity == Minecraft.getMinecraft().thePlayer);
    }

    /** True if this player's arms and held items are drawn at their hands, not on their shoulders. */
    public static boolean ownsArms(Entity entity)
    {
        if (entity != drawing || style(entity) == 0)
        {
            return false;
        }

        Pose pose = of(entity);
        return pose != null && pose.hands[0] != null && pose.hands[1] != null;
    }

    /** Called before a player's body is drawn. */
    public static void begin(Entity entity)
    {
        drawing = entity;
    }

    /** One hand's numbers, glided between the last two updates. */
    private static float[] hand(Pose pose, int hand)
    {
        float[] p = pose.hands[hand];

        if (p == null || pose.before == null || pose.before.hands[hand] == null)
        {
            return p;
        }

        float blend = MathHelper.clamp_float((float)(Minecraft.getSystemTime() - pose.at) / 50.0F, 0.0F, 1.0F);
        float[] q = pose.before.hands[hand];
        float[] out = new float[9];

        for (int i = 0; i < 9; ++i)
        {
            out[i] = q[i] + (p[i] - q[i]) * blend;
        }

        return out;
    }

    private static float bodyYaw(EntityLivingBase entity, float partial)
    {
        return entity.prevRenderYawOffset + MathHelper.wrapDegrees(entity.renderYawOffset - entity.prevRenderYawOffset) * partial;
    }

    /* Where body and arms were before they were lowered, to put them back */
    private static final Map<ModelRenderer, Float> lowered = new WeakHashMap<ModelRenderer, Float>();

    private static float blend(Pose pose)
    {
        return pose.before == null ? 1.0F : MathHelper.clamp_float((float)(Minecraft.getSystemTime() - pose.at) / 50.0F, 0.0F, 1.0F);
    }

    private static float angle(float from, float to, float blend)
    {
        return from + MathHelper.wrapDegrees(to - from) * blend;
    }

    /* Where a player's body has got to, so it glides between poses instead of jumping */
    private static class Ease
    {
        long at;
        boolean back;
        /* 0 upright to 1 lying, -1 face down to 1 on the back, 0 to 1 sneaking, and blocks the head has come down */
        float lie, side, sneak, drop;

        /* How far the body is tipped: -1 flat on the front, 1 flat on the back */
        float tip()
        {
            return this.lie * this.side;
        }
    }

    private static final Map<Integer, Ease> eases = new ConcurrentHashMap<Integer, Ease>();

    private static Ease ease(Entity entity, Pose pose)
    {
        Integer id = Integer.valueOf(entity.getEntityId());
        Ease ease = eases.get(id);
        long now = Minecraft.getSystemTime();
        boolean fresh = ease == null || now - ease.at > 500L;

        if (fresh)
        {
            eases.put(id, ease = new Ease());
        }

        /* Looking well up while down there means you are on your back. Once there it takes more to roll over */
        ease.back = pose.pitch < (ease.back ? -30.0F : -55.0F);
        boolean down = pose.lying && !entity.isRiding() && ((EntityLivingBase)entity).deathTime == 0;
        float step = fresh ? 1.0F : 1.0F - (float)Math.exp((double)(ease.at - now) / 160.0D);
        float side = ease.back ? 1.0F : -1.0F;
        /* Nothing to roll over while upright */
        ease.side += (side - ease.side) * (ease.lie < 0.02F ? 1.0F : step);
        ease.lie += ((down ? 1.0F : 0.0F) - ease.lie) * step;
        ease.sneak += ((entity.isSneaking() ? 1.0F : 0.0F) - ease.sneak) * step;
        ease.drop += (pose.drop - ease.drop) * step;
        ease.at = now;
        return ease;
    }

    private static Ease drawn(Entity entity)
    {
        Pose pose = entity == drawing && entity instanceof EntityLivingBase ? of(entity) : null;
        return pose == null ? null : ease(entity, pose);
    }

    /* How high off the floor a lying player's head is */
    private static float headHeight(Ease ease)
    {
        return Math.max(0.25F, 1.62F - ease.drop);
    }

    /** How far this player's upper body comes down, in model pixels. */
    public static float lower(Entity entity)
    {
        Ease ease = drawn(entity);

        if (ease == null || entity.isRiding())
        {
            return 0.0F;
        }

        /* The sneaking pose is already a bit lower */
        float drop = ease.drop - 0.08F - 0.22F * ease.sneak;
        return MathHelper.clamp_float(drop * 16.0F / 0.9375F, 0.0F, 11.0F) * (1.0F - Math.abs(ease.tip()));
    }

    /** How far to move another player down for sneaking, eased for VR players. */
    public static float sneakShift(Entity entity)
    {
        Ease ease = drawn(entity);
        return ease != null ? 0.125F * ease.sneak : entity.isSneaking() ? 0.125F : 0.0F;
    }

    /** Lays the whole body down when its player is lying on the floor. */
    public static void tilt(Entity entity)
    {
        Ease ease = drawn(entity);

        if (ease == null)
        {
            return;
        }

        float tip = ease.tip();
        GlStateManager.translate(0.0F, headHeight(ease) * Math.abs(tip), -1.5F * tip);
        GlStateManager.rotate(90.0F * tip, 1.0F, 0.0F, 0.0F);
    }

    private static void sink(ModelRenderer part, float by)
    {
        lowered.put(part, Float.valueOf(part.rotationPointY));
        part.rotationPointY += by;
    }

    private static void raise(ModelRenderer part)
    {
        Float was = lowered.remove(part);

        if (was != null)
        {
            part.rotationPointY = was.floatValue();
        }
    }

    /** Turns a player's head, bends them down with it, and either points their arms at their hands or hides them. */
    public static void pose(ModelBiped model, Entity entity, float ageInTicks)
    {
        ModelRenderer head = model.bipedHead, rightArm = model.bipedRightArm, leftArm = model.bipedLeftArm;
        raise(model.bipedBody);
        raise(rightArm);
        raise(leftArm);

        if (entity != drawing || !(entity instanceof EntityLivingBase))
        {
            return;
        }

        /* Your eyes are where the head would be, and your hands are drawn already */
        if (firstPerson)
        {
            head.showModel = model.bipedHeadwear.showModel = rightArm.showModel = leftArm.showModel = false;

            if (model instanceof ModelPlayer)
            {
                ((ModelPlayer)model).bipedRightArmwear.showModel = ((ModelPlayer)model).bipedLeftArmwear.showModel = false;
            }
        }

        Pose pose = of(entity);

        if (pose == null)
        {
            return;
        }

        EntityLivingBase living = (EntityLivingBase)entity;
        float partial = MathHelper.clamp_float(ageInTicks - (float)entity.ticksExisted, 0.0F, 1.0F);
        /* The inventory preview turns you to face the mouse, so your own pose goes by the way you really face */
        boolean preview = entity == Minecraft.getMinecraft().thePlayer && Minecraft.getMinecraft().currentScreen != null;
        float body = preview ? pose.body : bodyYaw(living, partial);
        float blend = blend(pose);
        Pose last = pose.before == null ? pose : pose.before;
        Ease ease = ease(entity, pose);
        float tip = ease.tip();
        float tilt = 90.0F * tip;

        if (!living.isPlayerSleeping() && !living.isElytraFlying())
        {
            turnHead(head, MathHelper.clamp_float(MathHelper.wrapDegrees(angle(last.yaw, pose.yaw, blend) - body), -90.0F, 90.0F),
                angle(last.pitch, pose.pitch, blend), angle(last.roll, pose.roll, blend), tilt);
        }

        /* The game snaps into the sneaking pose, so redo it part of the way */
        float sneak = ease.sneak;
        float change = sneak - (model.isSneak ? 1.0F : 0.0F);
        model.bipedBody.rotateAngleX = 0.5F * sneak;
        rightArm.rotateAngleX += 0.4F * change;
        leftArm.rotateAngleX += 0.4F * change;
        head.rotationPointY = sneak;

        for (ModelRenderer leg : new ModelRenderer[] {model.bipedRightLeg, model.bipedLeftLeg})
        {
            leg.rotationPointZ = 0.1F + 3.9F * sneak;
            leg.rotationPointY = 12.0F - 3.0F * sneak;
            /* Legs hold still when lying down */
            leg.rotateAngleX *= 1.0F - Math.abs(tip);
        }

        float sunk = lower(entity);

        if (sunk > 0.0F)
        {
            head.rotationPointY += sunk;
            sink(model.bipedBody, sunk);
            sink(rightArm, sunk);
            sink(leftArm, sunk);
            /* Hips come down and both legs go out in front, so getting low looks like sitting */
            float bend = (float)Math.acos((12.0F - sunk) / 12.0F);
            float walking = 1.0F - Math.min(1.0F, sunk / 3.0F);
            model.bipedRightLeg.rotationPointY += sunk;
            model.bipedLeftLeg.rotationPointY += sunk;
            model.bipedRightLeg.rotateAngleX = model.bipedRightLeg.rotateAngleX * walking - bend;
            model.bipedLeftLeg.rotateAngleX = model.bipedLeftLeg.rotateAngleX * walking - bend;
            model.bipedRightLeg.rotateAngleY = 0.15F * (1.0F - walking);
            model.bipedLeftLeg.rotateAngleY = -0.15F * (1.0F - walking);
        }

        if (ownsArms(entity))
        {
            rightArm.showModel = leftArm.showModel = false;

            if (model instanceof ModelPlayer)
            {
                ((ModelPlayer)model).bipedRightArmwear.showModel = ((ModelPlayer)model).bipedLeftArmwear.showModel = false;
            }

            return;
        }

        double turn = Math.toRadians(body - 180.0F);

        for (int side = 0; side < 2; ++side)
        {
            float[] p = hand(pose, side);

            if (p == null)
            {
                continue;
            }

            ModelRenderer arm = side == 1 ? rightArm : leftArm;

            /* From the world into the model, which is turned with the body, upside down and a little small */
            double wx = p[0] * Math.cos(turn) + p[2] * Math.sin(turn);
            double wy = p[1];
            double wz = -p[0] * Math.sin(turn) + p[2] * Math.cos(turn);

            if (tip != 0.0F)
            {
                /* The hand as seen by the body lying there */
                double y = wy - headHeight(ease) * Math.abs(tip);
                double z = wz + 1.5D * tip;
                double cos = Math.cos(Math.toRadians(tilt));
                double sin = Math.sin(Math.toRadians(tilt));
                wy = y * cos + z * sin;
                wz = z * cos - y * sin;
            }

            double mx = -wx / 0.9375D - arm.rotationPointX / 16.0D;
            double my = 1.501D - wy / 0.9375D - arm.rotationPointY / 16.0D;
            double mz = wz / 0.9375D - arm.rotationPointZ / 16.0D;
            double length = Math.sqrt(mx * mx + my * my + mz * mz);

            if (length < 0.01D)
            {
                continue;
            }

            arm.rotateAngleX = (float)-Math.acos(MathHelper.clamp_double(my / length, -1.0D, 1.0D));
            arm.rotateAngleY = mx * mx + mz * mz < 0.0025D * length * length ? 0.0F : (float)Math.atan2(-mx, -mz);
            arm.rotateAngleZ = 0.0F;
        }
    }

    /**
     * Aims the head by yaw, then pitch, then roll about where it now faces. The model turns its parts in
     * another order, so the angles it needs are worked back out of the finished rotation.
     */
    private static void turnHead(ModelRenderer head, float yaw, float pitch, float roll, float tilt)
    {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch), r = Math.toRadians(-roll), t = Math.toRadians(tilt);
        double cy = Math.cos(y), sy = Math.sin(y), cp = Math.cos(p), sp = Math.sin(p), cr = Math.cos(r), sr = Math.sin(r);
        double[][] m =
        {
            {cy * cr + sy * sp * sr, -cy * sr + sy * sp * cr, sy * cp},
            {cp * sr, cp * cr, -sp},
            {-sy * cr + cy * sp * sr, sy * sr + cy * sp * cr, cy * cp}
        };

        /* Keep looking the same way when the body is lying down */
        for (int i = 0; i < 3; ++i)
        {
            double a = m[1][i], b = m[2][i];
            m[1][i] = Math.cos(t) * a - Math.sin(t) * b;
            m[2][i] = Math.sin(t) * a + Math.cos(t) * b;
        }

        head.rotateAngleY = (float)-Math.asin(MathHelper.clamp_double(m[2][0], -1.0D, 1.0D));
        head.rotateAngleX = (float)Math.atan2(m[2][1], m[2][2]);
        head.rotateAngleZ = (float)Math.atan2(m[1][0], m[0][0]);
    }

    /** Called after a player's body is drawn, to add the arms that float at their hands. */
    public static void end(RenderPlayer render, AbstractClientPlayer player, double x, double y, double z, float partial)
    {
        boolean draw = !firstPerson && ownsArms(player) && !player.isInvisible() && !player.isSpectator();
        drawing = null;

        if (!draw)
        {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        Pose pose = of(player);
        boolean preview = player == mc.thePlayer && mc.currentScreen != null;
        /* How far the preview has turned you from the way you face */
        double turn = preview ? Math.toRadians(bodyYaw(player, partial) - pose.body) : 0.0D;
        boolean detached = style(player) == 1;
        float[][] hands = {hand(pose, 0), hand(pose, 1)};
        Vec3d[][] frame = new Vec3d[2][];

        for (int side = 0; side < 2; ++side)
        {
            float[] p = hands[side];
            Vec3d at = turn(p[0], p[1], p[2], turn);
            Vec3d back = turn(p[3], p[4], p[5], turn).normalize().scale(-1.0D);
            Vec3d right = turn(p[6], p[7], p[8], turn).crossProduct(back).normalize();
            frame[side] = new Vec3d[] {right, back.crossProduct(right), back, at};
        }

        GlStateManager.enableRescaleNormal();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.enableStandardItemLighting();

        for (int side = 0; side < 2; ++side)
        {
            Vec3d[] f = frame[side];
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + f[3].xCoord, y + f[3].yCoord, z + f[3].zCoord);
            matrix.clear();

            for (int axis = 0; axis < 3; ++axis)
            {
                matrix.put((float)f[axis].xCoord).put((float)f[axis].yCoord).put((float)f[axis].zCoord).put(0.0F);
            }

            matrix.put(0.0F).put(0.0F).put(0.0F).put(1.0F);
            matrix.flip();
            GL11.glMultMatrix(matrix);

            if (side == 1)
            {
                GlStateManager.rotate(-30.0F * MathHelper.sin(player.getSwingProgress(partial) * (float)Math.PI), 1.0F, 0.0F, 0.0F);
            }

            drawArm(mc, render, player, side, detached ? 0.9375F : 0.4F);
            ItemStack stack = player.getHeldItem(side == 1 ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND);

            if (stack != null)
            {
                boolean stretched = stack.getItem() instanceof ItemSlingshot && player.isHandActive() && player.getActiveItemStack() == stack;

                if (stretched)
                {
                    /* The other hand, seen from this one */
                    Vec3d to = frame[1 - side][3].subtract(f[3]);
                    HeldItemPose.bands(to.dotProduct(f[0]), to.dotProduct(f[1]), to.dotProduct(f[2]));
                    GlStateManager.enableLighting();
                }

                GlStateManager.pushMatrix();

                if (detached)
                {
                    /* Full size arms want bigger items, grown from the end of the hand */
                    GlStateManager.translate(0.0F, 0.0F, 0.04F);
                    GlStateManager.scale(1.6F, 1.6F, 1.6F);
                    GlStateManager.translate(0.0F, 0.0F, -0.04F);
                }

                if (Spyglass.is(stack))
                {
                    Spyglass.drawModel(mc, stack, SpyglassSync.stage(player));
                }
                else
                {
                    HeldItemPose.stretched = stretched;
                    HeldItemPose.render(mc, player, stack, side, true);
                    HeldItemPose.stretched = false;
                }

                GlStateManager.popMatrix();
            }

            GlStateManager.popMatrix();
        }

        GlStateManager.disableRescaleNormal();
    }

    private static Vec3d turn(float x, float y, float z, double by)
    {
        double cos = Math.cos(by);
        double sin = Math.sin(by);
        return new Vec3d(x * cos - z * sin, y, x * sin + z * cos);
    }

    /** One arm ending at the hand and reaching back along the way the hand points. */
    private static void drawArm(Minecraft mc, RenderPlayer render, AbstractClientPlayer player, int side, float size)
    {
        ModelPlayer model = render.getMainModel();
        boolean slim = "slim".equals(player.getSkinType());
        ModelRenderer[] parts = side == 1 ? new ModelRenderer[] {model.bipedRightArm, model.bipedRightArmwear} : new ModelRenderer[] {model.bipedLeftArm, model.bipedLeftArmwear};
        float middle = (side == 1 ? -1.0F : 1.0F) * (slim ? 5.5F : 6.0F) / 16.0F;
        float end = (slim ? 12.5F : 12.0F) / 16.0F;
        mc.getTextureManager().bindTexture(player.getLocationSkin());
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 0.04F);
        GlStateManager.scale(size, size, size);
        GlStateManager.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.translate(-middle, -end, 0.0F);

        for (ModelRenderer part : parts)
        {
            part.rotateAngleX = part.rotateAngleY = part.rotateAngleZ = 0.0F;
            part.rotationPointX = side == 1 ? -5.0F : 5.0F;
            part.rotationPointY = slim ? 2.5F : 2.0F;
            part.rotationPointZ = 0.0F;
            part.showModel = true;
            part.render(0.0625F);
        }

        GlStateManager.popMatrix();
    }
}
