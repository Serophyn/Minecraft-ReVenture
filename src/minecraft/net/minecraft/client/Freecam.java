package net.minecraft.client;

import java.util.List;

import net.minecraft.client.controller.ControllerSupport;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class Freecam
{
    private static final double SPEED = 0.45D;
    private static final double SPRINT_MULTIPLIER = 3.0D;
    private static final double SMOOTHING = 0.35D;

    public static class Camera extends Entity
    {
        public double velX;
        public double velY;
        public double velZ;

        public Camera(World worldIn)
        {
            super(worldIn);
            this.noClip = false;
            this.setSize(0.3F, 0.3F);
        }

        protected void entityInit()
        {
        }

        public void readEntityFromNBT(NBTTagCompound compound)
        {
        }

        public void writeEntityToNBT(NBTTagCompound compound)
        {
        }

        public float getEyeHeight()
        {
            return 0.0F;
        }
    }

    private static Camera camera;
    private static Entity trackedPlayer;

    public static boolean isActive()
    {
        return camera != null;
    }

    public static Entity getLookTarget(Minecraft mc)
    {
        return camera != null ? camera : mc.thePlayer;
    }

    public static void toggle(Minecraft mc)
    {
        if (camera != null)
        {
            disable(mc);
        }
        else if (mc != null && mc.theWorld != null && mc.thePlayer != null && mc.gameSettings != null)
        {
            enable(mc);
        }
    }

    private static void enable(Minecraft mc)
    {
        Entity player = mc.thePlayer;
        trackedPlayer = player;
        player.ignoreFrustumCheck = true;

        if (player instanceof EntityLivingBase)
        {
            EntityLivingBase living = (EntityLivingBase)player;
            living.renderYawOffset = player.rotationYaw;
            living.prevRenderYawOffset = player.rotationYaw;
        }

        camera = new Camera(mc.theWorld);
        camera.setLocationAndAngles(
            player.posX,
            player.posY + (double)player.getEyeHeight(),
            player.posZ,
            player.rotationYaw,
            player.rotationPitch
        );

        syncPrevious();
        mc.setRenderViewEntity(camera);

        if (mc.ingameGUI != null)
        {
            mc.ingameGUI.setRecordPlaying("Freecam: ON", false);
        }
    }

    private static void resetPlayerRenderState(Minecraft mc)
    {
        Entity player = trackedPlayer != null ? trackedPlayer : (mc != null ? mc.thePlayer : null);

        if (player != null)
        {
            player.ignoreFrustumCheck = false;
        }

        trackedPlayer = null;
    }

    public static void disable(Minecraft mc)
    {
        if (camera == null)
        {
            resetPlayerRenderState(mc);
            return;
        }

        camera = null;
        resetPlayerRenderState(mc);

        if (mc != null)
        {
            if (mc.thePlayer != null)
            {
                mc.setRenderViewEntity(mc.thePlayer);
            }

            if (mc.ingameGUI != null)
            {
                mc.ingameGUI.setRecordPlaying("Freecam: OFF", false);
            }
        }
    }

    private static void syncPrevious()
    {
        camera.prevPosX = camera.lastTickPosX = camera.posX;
        camera.prevPosY = camera.lastTickPosY = camera.posY;
        camera.prevPosZ = camera.lastTickPosZ = camera.posZ;
        camera.prevRotationYaw = camera.rotationYaw;
        camera.prevRotationPitch = camera.rotationPitch;
    }

    private static boolean isDown(KeyBinding binding)
    {
        return binding != null && binding.isKeyDown();
    }

    private static AxisAlignedBB createCameraBox(double x, double y, double z)
    {
        return new AxisAlignedBB(
            x - 0.15D, y - 0.15D, z - 0.15D,
            x + 0.15D, y + 0.15D, z + 0.15D
        );
    }

    private static double moveAxisX(World world, double x, double y, double z, double dx)
    {
        if (dx == 0.0D)
        {
            return 0.0D;
        }

        AxisAlignedBB box = createCameraBox(x, y, z);
        List<AxisAlignedBB> list = world.getCollisionBoxes(camera, box.addCoord(dx, 0.0D, 0.0D));

        for (AxisAlignedBB bb : list)
        {
            dx = bb.calculateXOffset(box, dx);
        }

        return dx;
    }

    private static double moveAxisY(World world, double x, double y, double z, double dy)
    {
        if (dy == 0.0D)
        {
            return 0.0D;
        }

        AxisAlignedBB box = createCameraBox(x, y, z);
        List<AxisAlignedBB> list = world.getCollisionBoxes(camera, box.addCoord(0.0D, dy, 0.0D));

        for (AxisAlignedBB bb : list)
        {
            dy = bb.calculateYOffset(box, dy);
        }

        return dy;
    }

    private static double moveAxisZ(World world, double x, double y, double z, double dz)
    {
        if (dz == 0.0D)
        {
            return 0.0D;
        }

        AxisAlignedBB box = createCameraBox(x, y, z);
        List<AxisAlignedBB> list = world.getCollisionBoxes(camera, box.addCoord(0.0D, 0.0D, dz));

        for (AxisAlignedBB bb : list)
        {
            dz = bb.calculateZOffset(box, dz);
        }

        return dz;
    }

    /** Called every client tick. */
    public static void tick(Minecraft mc)
    {
        if (camera == null)
        {
            return;
        }

        if (mc == null || mc.theWorld == null || mc.thePlayer == null || mc.gameSettings == null
                || mc.thePlayer.isDead || mc.thePlayer.getHealth() <= 0.0F || camera.worldObj != mc.theWorld)
        {
            camera = null;
            resetPlayerRenderState(mc);

            if (mc != null && mc.thePlayer != null)
            {
                mc.setRenderViewEntity(mc.thePlayer);
            }

            return;
        }

        syncPrevious();

        double forward = 0.0D;
        double left = 0.0D;
        double up = 0.0D;

        if (mc.currentScreen == null)
        {
            // Keyboard movement
            if (isDown(mc.gameSettings.keyBindForward)) forward += 1.0D;
            if (isDown(mc.gameSettings.keyBindBack)) forward -= 1.0D;
            if (isDown(mc.gameSettings.keyBindLeft)) left += 1.0D;
            if (isDown(mc.gameSettings.keyBindRight)) left -= 1.0D;

            // Controller left stick
            forward += -(double)ControllerSupport.getLeftStickY();
            left += -(double)ControllerSupport.getLeftStickX();

            // Keyboard vertical movement
            if (isDown(mc.gameSettings.keyBindJump)) up += 1.0D;
            if (isDown(mc.gameSettings.keyBindSneak)) up -= 1.0D;

            // Controller vertical movement.
            // A = rise, LT = descend. Both are continuous while held.
            if (ControllerSupport.isControllerButtonDown(ControllerSupport.DOWN))
            {
                up += 1.0D;
            }

            if (ControllerSupport.isControllerButtonDown(ControllerSupport.LT))
            {
                up -= 1.0D;
            }
        }

        float yawRad = camera.rotationYaw * 0.017453292F;
        float pitchRad = camera.rotationPitch * 0.017453292F;

        double lookX = (double)(-MathHelper.sin(yawRad) * MathHelper.cos(pitchRad));
        double lookY = (double)(-MathHelper.sin(pitchRad));
        double lookZ = (double)(MathHelper.cos(yawRad) * MathHelper.cos(pitchRad));

        double strafeX = (double)MathHelper.cos(yawRad);
        double strafeZ = (double)MathHelper.sin(yawRad);

        double tx = lookX * forward + strafeX * left;
        double ty = lookY * forward + up;
        double tz = lookZ * forward + strafeZ * left;

        double length = Math.sqrt(tx * tx + ty * ty + tz * tz);
        double speed = SPEED * (isDown(mc.gameSettings.keyBindSprint) ? SPRINT_MULTIPLIER : 1.0D);

        if (length > 1.0D)
        {
            tx /= length;
            ty /= length;
            tz /= length;
        }

        camera.velX += (tx * speed - camera.velX) * SMOOTHING;
        camera.velY += (ty * speed - camera.velY) * SMOOTHING;
        camera.velZ += (tz * speed - camera.velZ) * SMOOTHING;

        World world = mc.theWorld;

        double nx = camera.posX;
        double ny = camera.posY;
        double nz = camera.posZ;

        double mx = moveAxisX(world, nx, ny, nz, camera.velX);
        if (Math.abs(mx - camera.velX) > 1.0E-7D) camera.velX = 0.0D;
        nx += mx;

        double my = moveAxisY(world, nx, ny, nz, camera.velY);
        if (Math.abs(my - camera.velY) > 1.0E-7D) camera.velY = 0.0D;
        ny += my;

        double mz = moveAxisZ(world, nx, ny, nz, camera.velZ);
        if (Math.abs(mz - camera.velZ) > 1.0E-7D) camera.velZ = 0.0D;
        nz += mz;

        camera.setPosition(nx, ny, nz);
    }
}