package net.minecraft.client.vr;

import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import jopenvr.HmdMatrix34_t;
import jopenvr.HmdMatrix44_t;
import jopenvr.JOpenVRLibrary;
import jopenvr.Texture_t;
import jopenvr.VRControllerState_t;
import jopenvr.TrackedDevicePose_t;
import jopenvr.VR_IVRCompositor_FnTable;
import jopenvr.VR_IVRSystem_FnTable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.CPacketPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.BufferUtils;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

/**
 * VR through SteamVR: stereo view, head tracking, and the menus and HUD on a screen floating in front of you. Turned on with -Dreventure.vr=true.
 * Uses the OpenVR bindings from Vivecraft/Minecrift (see jopenvr/VIVECRAFT-LICENSE.md).
 */
public class VR
{
    /** The eye being drawn, 0 left or 1 right, or -1 for the normal flat view. */
    public static int eye = -1;
    /** True while menus and the HUD are drawn, so their see-through parts are recorded properly. */
    public static boolean capturingGui;
    private static final float[] SIZES = {1.2F, 1.6F, 2.1F, 2.7F};
    private static final String[] SIZE_NAMES = {"Small", "Medium", "Large", "Huge"};
    private static final float[] DISTANCES = {1.5F, 2.0F, 2.5F, 3.0F};
    private static java.util.Properties settings;
    /* The headset's latest pose, 3 rows of 4 */
    private static float[] head;
    private static float headYaw;
    /* Where a menu was opened, so it stays put while you look around it */
    private static Object openScreen;
    private static final float[] anchor = new float[3];
    private static float anchorYaw;
    private static boolean tried;
    private static boolean active;
    private static VR_IVRSystem_FnTable system;
    private static VR_IVRCompositor_FnTable compositor;
    private static TrackedDevicePose_t.ByReference poseReference;
    private static TrackedDevicePose_t[] poses;
    private static final Framebuffer[] buffers = new Framebuffer[2];
    private static final Texture_t[] textures = new Texture_t[2];
    private static final float[][] eyeOffset = new float[2][3];
    private static final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
    private static int width;
    private static int height;

    /* Where the head is relative to where it started, in head space, and how far it is tilted */
    private static float headX, headY, headZ, roll;
    private static float[] origin;
    private static float lastYaw;

    private static java.io.File file()
    {
        return new java.io.File(Minecraft.getMinecraft().mcDataDir, "settings.txt");
    }

    private static void read(java.io.File from)
    {
        if (!from.isFile())
        {
            return;
        }

        try
        {
            java.io.InputStream in = new java.io.FileInputStream(from);

            try
            {
                settings.load(in);
            }
            finally
            {
                in.close();
            }
        }
        catch (java.io.IOException e)
        {
            System.out.println("[VR] Couldn't read " + from.getName() + ": " + e);
        }
    }

    private static java.util.Properties settings()
    {
        if (settings == null)
        {
            settings = new java.util.Properties();
            /* Old vr.properties first, so earlier choices carry over. settings.txt wins */
            read(new java.io.File(Minecraft.getMinecraft().mcDataDir, "vr.properties"));
            read(file());
        }

        return settings;
    }

    /** Puts the bundled openvr_api.dll next to settings.txt if it isn't there yet. */
    private static void extractOpenVR(java.io.File folder)
    {
        java.io.File dll = new java.io.File(folder, "openvr_api.dll");

        if (dll.isFile() && dll.length() > 0L)
        {
            return;
        }

        java.io.InputStream in = VR.class.getResourceAsStream("/openvr_api.dll");

        if (in == null)
        {
            System.out.println("[VR] openvr_api.dll isn't bundled with the game; put it in " + folder.getAbsolutePath());
            return;
        }

        /* Written under another name first, so a half-copied file is never left behind */
        java.io.File part = new java.io.File(folder, "openvr_api.dll.part");

        try
        {
            try
            {
                java.io.OutputStream out = new java.io.FileOutputStream(part);

                try
                {
                    byte[] buffer = new byte[8192];

                    for (int n = in.read(buffer); n != -1; n = in.read(buffer))
                    {
                        out.write(buffer, 0, n);
                    }
                }
                finally
                {
                    out.close();
                }
            }
            finally
            {
                in.close();
            }

            dll.delete();

            if (!part.renameTo(dll))
            {
                System.out.println("[VR] Couldn't save openvr_api.dll to " + folder.getAbsolutePath());
            }
        }
        catch (java.io.IOException e)
        {
            System.out.println("[VR] Couldn't save openvr_api.dll: " + e);
        }
    }

    /* These are kept separately for headset and flat screen */
    private static final java.util.Set<String> PROFILED = new java.util.HashSet<String>(java.util.Arrays.asList("gestures", "mining", "climb", "wrist", "holdInteract",
            "quickAmount", "touch", "floating", "highlight", "blockClicks", "im_craft", "im_furnace", "im_brew", "im_chest", "im_storage", "im_anvil",
            "im_enchant", "im_beacon", "im_doors", "im_levers", "im_pet", "im_menus"));
    /** Set while the settings screen looks at one profile; null means however you're playing now. */
    public static Boolean editing;

    public static boolean editingVr()
    {
        return editing != null ? editing.booleanValue() : active;
    }

    private static String key(String name)
    {
        return PROFILED.contains(name) ? name + (editingVr() ? ".vr" : ".flat") : name;
    }

    /* Falls back to the old shared value, so nobody's choices are lost */
    private static String get(String name, String fallback)
    {
        return settings().getProperty(key(name), settings().getProperty(name, fallback));
    }

    private static void set(String name, String value)
    {
        settings().setProperty(key(name), value);

        try
        {
            java.io.OutputStream out = new java.io.FileOutputStream(file());

            try
            {
                settings.store(out, "ReVenture VR");
            }
            finally
            {
                out.close();
            }
        }
        catch (java.io.IOException e)
        {
            System.out.println("[VR] Couldn't save settings.txt: " + e);
        }
    }

    /** A saved choice between four steps. */
    private static int index(String name, int fallback)
    {
        String value = get(name, "");
        return value.matches("[0-3]") ? Integer.parseInt(value) : fallback;
    }

    /* Settings modelled on Vivecraft's. Each has four steps */
    private static final float[] MINE_POWERS = {0.6F, 1.0F, 1.5F, 2.0F};
    private static final String[] MINE_NAMES = {"Gentle", "Normal", "Strong", "Very Strong"};
    private static final float[] DUCKS = {0.0F, 0.2F, 0.35F, 0.5F};
    private static final String[] DUCK_NAMES = {"OFF", "Small", "Normal", "Deep"};
    private static final float[] HOPS = {0.0F, 0.06F, 0.12F, 0.2F};
    private static final String[] HOP_NAMES = {"OFF", "Small", "Normal", "Big"};
    private static final float[] OPACITIES = {1.0F, 0.8F, 0.6F, 0.4F};
    /* How far from the middle the comfort shade starts */
    private static final float[] VIGNETTES = {0.0F, 0.9F, 0.7F, 0.5F};
    private static final String[] VIGNETTE_NAMES = {"OFF", "Light", "Medium", "Strong"};
    private static final float[] CROSSHAIRS = {0.6F, 1.0F, 1.5F, 2.0F};
    private static final String[] CROSSHAIR_NAMES = {"Small", "Normal", "Large", "Huge"};
    private static final String[] AMOUNT_NAMES = {"Stack", "Half", "One"};
    private static final String[] QUICK_NAMES = {"VR Only", "VR and Flat", "OFF"};
    /* VR and flat screen both, unless changed */
    private static final int QUICK_DEFAULT = 1;

    public static void cycle(String name, int fallback)
    {
        set(name, Integer.toString((index(name, fallback) + 1) % (name.equals("quickHands") || name.equals("quickAmount") ? 3 : 4)));
    }

    private static boolean on(String name)
    {
        return !"false".equals(get(name, "true"));
    }

    public static void toggle(String name)
    {
        set(name, Boolean.toString(!on(name)));
    }

    static float miningPower()
    {
        return MINE_POWERS[index("mining", 1)];
    }

    public static String miningName()
    {
        return MINE_NAMES[index("mining", 1)];
    }

    /* How big you are compared with the world. Normal is the second one */
    private static final float[] SCALES = {0.7F, 1.0F, 1.4F, 2.0F};
    private static final String[] SCALE_NAMES = {"Small", "Normal", "Big", "Giant"};
    private static final float[] HUD_HEIGHTS = {0.0F, -0.35F, -0.7F, 0.35F};
    private static final String[] HUD_HEIGHT_NAMES = {"Middle", "Low", "Lowest", "High"};
    /* The way a HUD that follows your body is facing */
    private static float hudYaw;

    static float scale()
    {
        return SCALES[index("scale", 1)];
    }

    public static String scaleName()
    {
        return SCALE_NAMES[index("scale", 1)];
    }

    public static boolean seated()
    {
        return !on("standing");
    }

    public static String hudHeightName()
    {
        return HUD_HEIGHT_NAMES[index("hudHeight", 0)];
    }

    public static boolean hudFollowsHead()
    {
        return on("hudHead");
    }

    public static String duckName()
    {
        return DUCK_NAMES[index("duck", 2)];
    }

    public static String hopName()
    {
        return HOP_NAMES[index("hop", 2)];
    }

    static int quickAmount()
    {
        return Math.min(2, index("quickAmount", 0));
    }

    public static String quickAmountName()
    {
        return AMOUNT_NAMES[quickAmount()];
    }

    public static boolean floatingItems()
    {
        return on("floating");
    }

    public static boolean squareHighlight()
    {
        return on("highlight");
    }

    public static boolean holdToInteract()
    {
        return on("holdInteract");
    }

    /** Hand-worked things only answer to your hands. Not while seated, where reaching them is harder. */
    public static boolean handsOnly()
    {
        return isActive() && gestures() && holdToInteract() && !seated();
    }

    /* One choice for both ways of playing. A headset only, until changed */
    private static final String[] IMMERSIVE_MODES = {"VR", "Flat", "VR+Flat", "OFF"};

    private static int immersiveMode()
    {
        return index("immersiveMode", 0);
    }

    public static void toggleImmersives()
    {
        set("immersiveMode", Integer.toString((immersiveMode() + 1) % 4));
    }

    public static boolean enabled(String name)
    {
        return on(name);
    }

    /** Whether this kind of block has its by-hand behaviour switched on. */
    public static boolean immersive(net.minecraft.block.Block block)
    {
        if (block == net.minecraft.init.Blocks.CRAFTING_TABLE) return on("im_craft");
        if (block == net.minecraft.init.Blocks.FURNACE || block == net.minecraft.init.Blocks.LIT_FURNACE) return on("im_furnace");
        if (block == net.minecraft.init.Blocks.BREWING_STAND) return on("im_brew");
        if (block == net.minecraft.init.Blocks.CHEST || block == net.minecraft.init.Blocks.TRAPPED_CHEST || block == net.minecraft.init.Blocks.ENDER_CHEST) return on("im_chest");
        if (block == net.minecraft.init.Blocks.HOPPER || block == net.minecraft.init.Blocks.DISPENSER || block == net.minecraft.init.Blocks.DROPPER) return on("im_storage");
        if (block == net.minecraft.init.Blocks.ANVIL) return on("im_anvil");
        if (block == net.minecraft.init.Blocks.ENCHANTING_TABLE) return on("im_enchant");
        if (block == net.minecraft.init.Blocks.BEACON) return on("im_beacon");
        if (block instanceof net.minecraft.block.BlockLever) return on("im_levers");
        if (block instanceof net.minecraft.block.BlockDoor || block instanceof net.minecraft.block.BlockTrapDoor || block instanceof net.minecraft.block.BlockFenceGate
                || block instanceof net.minecraft.block.BlockButton) return on("im_doors");
        return true;
    }

    public static boolean handTouch()
    {
        return on("touch");
    }

    public static boolean handClimbing()
    {
        return on("climb");
    }

    public static boolean showOutline()
    {
        return on("outline");
    }

    public static String opacityName()
    {
        return Math.round(OPACITIES[index("hudOpacity", 0)] * 100.0F) + "%";
    }

    public static String vignetteName()
    {
        return VIGNETTE_NAMES[index("vignette", 0)];
    }

    public static String crosshairSizeName()
    {
        return CROSSHAIR_NAMES[index("crosshairSize", 1)];
    }

    static boolean quickHands()
    {
        int mode = immersiveMode();
        return mode == 2 || mode == (editingVr() ? 0 : 1);
    }

    public static String quickHandsName()
    {
        return IMMERSIVE_MODES[immersiveMode()];
    }

    private static final String[] BODY_STYLES = {"Attached Arms", "Detached Arms", "Hands"};

    /** How VR players' arms look to you: your own, or everyone else's. */
    public static boolean firstPersonBody()
    {
        return "true".equals(get("fpBody", "false"));
    }

    public static void toggleFirstPersonBody()
    {
        set("fpBody", Boolean.toString(!firstPersonBody()));
    }

    static int bodyStyle(boolean own)
    {
        return Math.min(2, index(own ? "bodySelf" : "bodyOthers", 0));
    }

    public static void cycleBodyStyle(boolean own)
    {
        set(own ? "bodySelf" : "bodyOthers", Integer.toString((bodyStyle(own) + 1) % 3));
    }

    public static String bodyStyleName(boolean own)
    {
        return BODY_STYLES[bodyStyle(own)];
    }

    private static final float[] SPYGLASS_ANGLES = {45.0F, 30.0F, 60.0F, 90.0F};

    /** How far the VR spyglass angles down from the way your hand points. */
    static float spyglassAngle()
    {
        return SPYGLASS_ANGLES[index("spyAngle", 0)];
    }

    public static String spyglassAngleName()
    {
        return (int)spyglassAngle() + " degrees";
    }

    public static boolean isEnabled()
    {
        return "true".equals(settings().getProperty("enabled"));
    }

    public static void toggleEnabled()
    {
        set("enabled", Boolean.toString(!isEnabled()));
    }

    public static void cycleSize()
    {
        set("size", Integer.toString((index("size", 1) + 1) % 4));
    }

    public static void cycleDistance()
    {
        set("distance", Integer.toString((index("distance", 1) + 1) % 4));
    }

    public static String sizeName()
    {
        return SIZE_NAMES[index("size", 1)];
    }

    public static String distanceName()
    {
        return DISTANCES[index("distance", 1)] + " m";
    }

    /** Makes wherever the head is now the new starting point, and brings an open menu back in front. */
    /** True while you're physically ducking: the head is well below where it was at the last recenter. */
    /** True when your head is below this much of the height you recentred at. */
    static boolean headLow(float part)
    {
        return active && !seated() && head != null && origin != null && origin[1] > 1.0F && head[7] < origin[1] * part;
    }

    /** Vive wands sit at a different angle in the hand from other controllers. */
    private static boolean wand(int hand)
    {
        return handDevice[hand] >= 0 && system.GetInt32TrackedDeviceProperty.apply(handDevice[hand], JOpenVRLibrary.ETrackedDeviceProperty.ETrackedDeviceProperty_Prop_Axis0Type_Int32, new com.sun.jna.ptr.IntByReference()) == 1;
    }

    public static boolean crouching()
    {
        float duck = DUCKS[index("duck", 2)];
        return duck > 0.0F && !seated() && active && head != null && origin != null && origin[1] - head[7] > duck;
    }

    /** True during a real hop: the head is well above where it was at the last recenter. */
    public static boolean jumping()
    {
        float hop = HOPS[index("hop", 2)];
        return hop > 0.0F && !seated() && active && head != null && origin != null && head[7] - origin[1] > hop;
    }

    private static final float[] WALK_SPEEDS = {1.0F, 0.75F, 0.5F, 0.35F};

    public static void cycleWalkSpeed()
    {
        set("walkSpeed", Integer.toString((index("walkSpeed", 0) + 1) % 4));
    }

    public static String walkSpeedName()
    {
        return Math.round(WALK_SPEEDS[index("walkSpeed", 0)] * 100.0F) + "%";
    }

    public static boolean showCrosshair()
    {
        return !"false".equals(settings().getProperty("crosshair"));
    }

    public static void toggleCrosshair()
    {
        set("crosshair", Boolean.toString(!showCrosshair()));
    }

    public static boolean showPointer()
    {
        return !"false".equals(settings().getProperty("pointer"));
    }

    public static void togglePointer()
    {
        set("pointer", Boolean.toString(!showPointer()));
    }

    public static void recenter()
    {
        origin = null;
        openScreen = null;
    }

    private static final int[] SNAPS = {0, 30, 45, 90};
    /* How far a teleport can go. Servers reject much longer jumps. */
    private static final double TELEPORT_RANGE = 8.0D;
    private static Vec3d teleportTarget;
    private static boolean teleportAiming;
    private static long markerTime;
    private static boolean snapped;

    /* VR key binds, by the numbers in ControllerSupport.VR_INPUTS. -1 is unbound */
    private static int defaultBind(String key)
    {
        String[] keys = {"key.attack", "key.use", "", "", "key.jump", "key.inventory", "key.swapHands", "key.sprint", "key.sneak"};
        return java.util.Arrays.asList(keys).indexOf(key);
    }

    public static int bind(String key)
    {
        String value = settings().getProperty("vr." + key, "");
        return value.matches("-1|[0-8]") ? Integer.parseInt(value) : defaultBind(key);
    }

    public static void setBind(String key, int input)
    {
        set("vr." + key, Integer.toString(input));
    }

    public static void resetBind(String key)
    {
        setBind(key, defaultBind(key));
    }

    public static boolean isDefaultBind(String key)
    {
        return bind(key) == defaultBind(key);
    }

    public static boolean teleporting()
    {
        return "true".equals(settings().getProperty("teleport"));
    }

    public static void toggleTeleport()
    {
        set("teleport", Boolean.toString(!teleporting()));
    }

    private static boolean walksByHand()
    {
        return "true".equals(settings().getProperty("walkByHand"));
    }

    public static void toggleWalkDirection()
    {
        set("walkByHand", Boolean.toString(!walksByHand()));
    }

    public static String walkDirectionName()
    {
        return walksByHand() ? "Left Hand" : "Head";
    }

    public static void cycleTurning()
    {
        set("turning", Integer.toString((index("turning", 0) + 1) % 4));
    }

    public static String turningName()
    {
        int snap = SNAPS[index("turning", 0)];
        return snap == 0 ? "Smooth" : "Snap " + snap;
    }

    /** Turns the stick's {forward, left} so that forward means where the left hand points, if chosen. */
    public static float[] steer(float forward, float left)
    {
        float[] h = handPose[0];

        /* Boats and mounts read the raw stick. Slowing or turning it stops them steering */
        EntityPlayerSP rider = Minecraft.getMinecraft().thePlayer;

        if (rider != null && rider.isRiding())
        {
            return new float[] {forward, left};
        }

        if (active)
        {
            float speed = WALK_SPEEDS[index("walkSpeed", 0)];
            forward *= speed;
            left *= speed;
        }

        if (!active || !walksByHand() || h == null)
        {
            return new float[] {forward, left};
        }

        double turn = Math.atan2(-h[2], h[10]) - Math.toRadians(headYaw);
        float c = (float)Math.cos(turn);
        float s = (float)Math.sin(turn);
        return new float[] {forward * c + left * s, left * c - forward * s};
    }

    /** Handles snap turning. Returns false if turning should stay smooth. */
    public static boolean snapTurn(Entity target, float stickX)
    {
        int snap = SNAPS[index("turning", 0)];

        if (!active || snap == 0)
        {
            return false;
        }

        if (Math.abs(stickX) < 0.3F)
        {
            snapped = false;
        }
        else if (!snapped && Math.abs(stickX) > 0.6F)
        {
            snapped = true;
            /* setAngles scales by 0.15 */
            target.setAngles(Math.signum(stickX) * (float)snap / 0.15F, 0.0F);
        }

        return true;
    }

    /** Push the left stick forward to aim with the right hand, let go to jump there. */
    public static void teleport(EntityPlayerSP player, float push)
    {
        if (!active || !teleporting() || player.isRiding())
        {
            teleportAiming = false;
            return;
        }

        if (push > 0.6F)
        {
            teleportAiming = true;
            teleportTarget = null;
            Vec3d[] aim = aim(player, 1.0F);

            if (aim == null)
            {
                return;
            }

            RayTraceResult hit = player.worldObj.rayTraceBlocks(aim[0], aim[0].add(aim[1].scale(TELEPORT_RANGE)), false, true, false);

            if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK || hit.sideHit != EnumFacing.UP)
            {
                return;
            }

            Vec3d to = hit.hitVec;
            AxisAlignedBB room = player.getEntityBoundingBox().offset(to.xCoord - player.posX, to.yCoord + 0.01D - player.posY, to.zCoord - player.posZ);

            if (player.worldObj.getCollisionBoxes(player, room).isEmpty())
            {
                teleportTarget = to;

                if (Minecraft.getSystemTime() - markerTime > 50L)
                {
                    markerTime = Minecraft.getSystemTime();
                    player.worldObj.spawnParticle(EnumParticleTypes.VILLAGER_HAPPY, to.xCoord, to.yCoord + 0.1D, to.zCoord, 0.0D, 0.0D, 0.0D, new int[0]);
                }
            }
        }
        else if (teleportAiming && push < 0.3F)
        {
            teleportAiming = false;

            if (teleportTarget != null)
            {
                player.setPosition(teleportTarget.xCoord, teleportTarget.yCoord + 0.01D, teleportTarget.zCoord);
                player.prevPosX = player.lastTickPosX = player.posX;
                player.prevPosY = player.lastTickPosY = player.posY;
                player.prevPosZ = player.lastTickPosZ = player.posZ;
                player.motionX = player.motionY = player.motionZ = 0.0D;
                player.fallDistance = 0.0F;
                teleportTarget = null;
            }
        }
    }

    /* Motion controllers: 0 left, 1 right */
    private static final int[] handDevice = {-1, -1};
    private static final float[][] handPose = new float[2][];
    public static final boolean[][] buttons = new boolean[2][5];
    public static final float[][] stick = new float[2][2];
    public static final float[] trigger = new float[2];

    /** Reads both motion controllers. Returns false if VR is off or neither is connected. */
    /* Auto, then degrees */
    private static final String[] AIM_ANGLES = {"auto", "0", "10", "20", "30", "40", "50"};

    /**
     * How far to tip a controller down so it points where your hand does. Many report a pose angled upward;
     * Vive wands don't. Auto picks one, and the setting is there for when it picks wrong.
     */
    private static float aimAngle(int hand)
    {
        String chosen = settings().getProperty("aimAngle", "auto");

        for (int i = 1; i < AIM_ANGLES.length; ++i)
        {
            if (AIM_ANGLES[i].equals(chosen))
            {
                return Float.parseFloat(chosen);
            }
        }

        return wand(hand) ? 0.0F : 40.0F;
    }

    public static void cycleAimAngle()
    {
        int next = (java.util.Arrays.asList(AIM_ANGLES).indexOf(settings().getProperty("aimAngle", "auto")) + 1) % AIM_ANGLES.length;
        set("aimAngle", AIM_ANGLES[next]);
    }

    public static String aimAngleName()
    {
        String chosen = settings().getProperty("aimAngle", "auto");
        return chosen.equals("auto") ? "Auto" : chosen + " degrees";
    }

    /** Turns a tracked pose about its own left-to-right axis, so forward tips toward its floor. */
    private static void tiltDown(float[] m, float degrees)
    {
        float cos = (float)Math.cos(Math.toRadians(degrees));
        float sin = (float)Math.sin(Math.toRadians(degrees));

        for (int row = 0; row < 3; ++row)
        {
            float up = m[row * 4 + 1];
            float back = m[row * 4 + 2];
            m[row * 4 + 1] = up * cos - back * sin;
            m[row * 4 + 2] = up * sin + back * cos;
        }
    }

    public static boolean readHands()
    {
        if (!active)
        {
            return false;
        }

        boolean any = false;

        for (int hand = 0; hand < 2; ++hand)
        {
            int device = system.GetTrackedDeviceIndexForControllerRole.apply(hand == 0 ? JOpenVRLibrary.ETrackedControllerRole.ETrackedControllerRole_TrackedControllerRole_LeftHand : JOpenVRLibrary.ETrackedControllerRole.ETrackedControllerRole_TrackedControllerRole_RightHand);
            handDevice[hand] = -1;
            handPose[hand] = null;
            trigger[hand] = stick[hand][0] = stick[hand][1] = 0.0F;
            java.util.Arrays.fill(buttons[hand], false);

            if (device <= 0 || device >= poses.length)
            {
                continue;
            }

            VRControllerState_t state = new VRControllerState_t();

            if (system.GetControllerState.apply(device, state, state.size()) == 0)
            {
                continue;
            }

            state.read();
            any = true;
            handDevice[hand] = device;
            long pressed = state.ulButtonPressed;
            long touched = state.ulButtonTouched;
            /* 0 menu or B/Y, 1 grip, 2 A/X, 3 stick click, 4 trigger */
            int[] bits = {1, 2, 7, 32, 33};

            for (int i = 0; i < bits.length; ++i)
            {
                buttons[hand][i] = (pressed & 1L << bits[i]) != 0L;
            }

            trigger[hand] = state.rAxis[1].x;

            /* Wands have a touchpad, which only reports a position while touched */
            if ((touched & 1L << 32) != 0L || Math.abs(state.rAxis[0].x) > 0.15F || Math.abs(state.rAxis[0].y) > 0.15F)
            {
                stick[hand][0] = state.rAxis[0].x;
                stick[hand][1] = state.rAxis[0].y;
            }

            TrackedDevicePose_t pose = poses[device];
            pose.read();

            if (pose.bPoseIsValid != 0)
            {
                handPose[hand] = pose.mDeviceToAbsoluteTracking.m.clone();
                tiltDown(handPose[hand], aimAngle(hand));
            }
        }

        return any;
    }

    /* The inventory opened from the wrist, floating over the left hand: its middle, right, up and facing */
    private static net.minecraft.client.gui.GuiScreen wristScreen;
    private static final float WRIST_WIDTH = 0.7F;
    private static Vec3d panel, panelRight, panelUp, panelFront;
    private static float panelDistance = 1.5F;
    private static long wristSince;
    private static boolean wristLatched;
    private static Vec3d wristRest;
    private static long wristSeen;

    public static boolean wristInventory()
    {
        return on("wrist");
    }

    public static boolean onWrist(net.minecraft.client.gui.GuiScreen screen)
    {
        return screen != null && screen == wristScreen;
    }

    /** Opens the inventory when you look at the top of your left wrist, like checking a watch, and closes it when you look away. */
    private static void wrist(Minecraft mc)
    {
        EntityPlayerSP player = mc.thePlayer;
        float[] h = handPose[0];

        if (wristScreen != null && mc.currentScreen != wristScreen)
        {
            wristScreen = null;
            wristSince = 0L;
        }

        if (player == null || mc.theWorld == null)
        {
            return;
        }

        Vec3d eyes = new Vec3d(head[3], head[7], head[11]);
        Vec3d forward = new Vec3d(-head[2], -head[6], -head[10]);
        boolean looking = false;
        Vec3d at = null;

        if (h != null)
        {
            Vec3d right = new Vec3d(h[0], h[4], h[8]);
            Vec3d up = new Vec3d(h[1], h[5], h[9]);
            /* A little behind the hand, on top */
            at = new Vec3d(h[3], h[7], h[11]).add(up.scale(0.05D)).add(new Vec3d(h[2], h[6], h[10]).scale(0.09D));
            Vec3d toEyes = eyes.subtract(at).normalize();
            double top = toEyes.dotProduct(up);
            double side = toEyes.dotProduct(right);
            /* Like checking a watch: the top of the arm squarely toward you, raised, close, and looked right at */
            boolean facing = top > 0.72D && Math.abs(side) < 0.5D;
            boolean raised = eyes.yCoord - at.yCoord < 0.6D;
            boolean idle = !(buttons[0][1] || buttons[0][4] || trigger[0] > 0.3F || buttons[1][1] || buttons[1][4] || trigger[1] > 0.3F);
            looking = facing && raised && idle && eyes.distanceTo(at) < 0.7D && forward.dotProduct(toEyes.scale(-1.0D)) > 0.91D;
        }

        long now = Minecraft.getSystemTime();

        if (wristScreen == null)
        {
            if (looking)
            {
                wristSeen = now;
            }
            else if (wristSince != 0L && now - wristSeen < 200L)
            {
                /* A wobble doesn't start the wait over */
                return;
            }
            else
            {
                wristSince = 0L;

                /* Only properly looking away lets it open again, not a wobble */
                if (at == null || forward.dotProduct(at.subtract(eyes).normalize()) < 0.8D)
                {
                    wristLatched = false;
                }

                return;
            }

            if (!wristInventory() || wristLatched || mc.currentScreen != null || player.isSpectator() || !player.isEntityAlive() || player.isPlayerSleeping() || player.isHandActive())
            {
                return;
            }

            /* The wrist has to be held still, so a hand passing through your view does nothing */
            if (wristSince == 0L || at.distanceTo(wristRest) > 0.09D)
            {
                wristSince = now;
                wristRest = at;
                buzz(0, 400);
            }
            else if (now - wristSince > 500L)
            {
                /* Look away before it can open again, so closing it sticks */
                wristLatched = true;
                wristSince = 0L;
                mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(player));
                wristScreen = mc.currentScreen;
                buzz(0, 2000);
                placePanel(at, eyes);
            }

            return;
        }

        if (at != null)
        {
            placePanel(at, eyes);
        }

        boolean away = at == null || forward.dotProduct(panel.subtract(eyes).normalize()) < 0.75D;

        /* Closing while carrying something would drop it */
        if (!away || player.inventory.getItemStack() != null)
        {
            wristSince = 0L;
        }
        else if (wristSince == 0L)
        {
            wristSince = now;
        }
        else if (now - wristSince > 600L)
        {
            player.closeScreen();
        }
    }

    private static void placePanel(Vec3d wrist, Vec3d eyes)
    {
        panel = wrist.addVector(0.0D, 0.17D, 0.0D);
        panelFront = eyes.subtract(panel).normalize();
        panelRight = new Vec3d(0.0D, 1.0D, 0.0D).crossProduct(panelFront).normalize();
        panelUp = panelFront.crossProduct(panelRight);
    }

    /** Where the right hand points on the menu screen becomes the mouse position. */
    private static void point(Minecraft mc, float shape)
    {
        float[] h = handPose[1];

        if (h == null || mc.currentScreen == null)
        {
            return;
        }

        if (onWrist(mc.currentScreen))
        {
            Vec3d from = new Vec3d(h[3], h[7], h[11]);
            Vec3d way = new Vec3d(-h[2], -h[6], -h[10]);
            double toward = way.dotProduct(panelFront);

            if (toward < -0.05D)
            {
                double along = panel.subtract(from).dotProduct(panelFront) / toward;
                Vec3d off = from.add(way.scale(along)).subtract(panel);
                panelDistance = (float)along;
                moveMouse(mc, (float)(off.dotProduct(panelRight) / WRIST_WIDTH) + 0.5F, (float)(off.dotProduct(panelUp) / (WRIST_WIDTH * shape)) + 0.5F);
            }

            return;
        }

        float c = (float)Math.cos(Math.toRadians(anchorYaw));
        float s = (float)Math.sin(Math.toRadians(anchorYaw));
        float distance = DISTANCES[index("distance", 1)];
        float size = SIZES[index("size", 1)];
        float cx = origin[0] + anchor[0] + s * distance;
        float cy = origin[1] + anchor[1];
        float cz = origin[2] + anchor[2] - c * distance;
        float facing = -h[2] * -s + -h[10] * c;

        if (facing >= -0.05F)
        {
            return;
        }

        float t = ((cx - h[3]) * -s + (cz - h[11]) * c) / facing;
        float x = h[3] - h[2] * t - cx;
        float y = h[7] - h[6] * t - cy;
        float z = h[11] - h[10] * t - cz;
        float u = (x * c + z * s) / size + 0.5F;
        float v = y / (size * shape) + 0.5F;
        moveMouse(mc, u, v);
    }

    private static void moveMouse(Minecraft mc, float u, float v)
    {
        if (u >= 0.0F && u <= 1.0F && v >= 0.0F && v <= 1.0F)
        {
            int mouseX = (int)(u * (float)mc.displayWidth);
            int mouseY = (int)(v * (float)mc.displayHeight);
            net.minecraft.client.controller.ControllerSupport.pointerMoved(mouseX, mouseY);
        }
    }

    /** Multiplies in the reverse of the head's turn, and of its position if asked. */
    private static void undoHead(boolean position)
    {
        matrix.clear();
        matrix.put(head[0]).put(head[1]).put(head[2]).put(0.0F);
        matrix.put(head[4]).put(head[5]).put(head[6]).put(0.0F);
        matrix.put(head[8]).put(head[9]).put(head[10]).put(0.0F);

        for (int i = 0; i < 3; ++i)
        {
            matrix.put(position ? -(head[i] * head[3] + head[4 + i] * head[7] + head[8 + i] * head[11]) : 0.0F);
        }

        matrix.put(1.0F);
        matrix.flip();
        GL11.glMultMatrix(matrix);
    }

    /** Starts drawing in the current eye's own space. Always paired with endScene. */
    private static void beginScene()
    {
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        projection(0.05F, 100.0F);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.translate(-eyeOffset[eye][0], -eyeOffset[eye][1], -eyeOffset[eye][2]);
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.disableBlend();
    }

    private static void endScene()
    {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableDepth();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
    }

    /** The title screen panorama as a box all around you. */
    private static void drawPanorama(Minecraft mc)
    {
        beginScene();
        undoHead(false);
        GlStateManager.disableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.resetColor();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);

        for (int face = 0; face < 6; ++face)
        {
            mc.getTextureManager().bindTexture(new net.minecraft.util.ResourceLocation("textures/gui/title/background/panorama_" + face + ".png"));
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, 0x812F);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, 0x812F);
            GlStateManager.pushMatrix();

            if (face >= 1 && face <= 3)
            {
                GlStateManager.rotate(face == 1 ? 90.0F : (face == 2 ? 180.0F : -90.0F), 0.0F, 1.0F, 0.0F);
            }
            else if (face >= 4)
            {
                GlStateManager.rotate(face == 4 ? 90.0F : -90.0F, 1.0F, 0.0F, 0.0F);
            }

            GlStateManager.scale(20.0F, 20.0F, 20.0F);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(0.0F, 0.0F);
            GL11.glVertex3f(-1.0F, -1.0F, 1.0F);
            GL11.glTexCoord2f(1.0F, 0.0F);
            GL11.glVertex3f(1.0F, -1.0F, 1.0F);
            GL11.glTexCoord2f(1.0F, 1.0F);
            GL11.glVertex3f(1.0F, 1.0F, 1.0F);
            GL11.glTexCoord2f(0.0F, 1.0F);
            GL11.glVertex3f(-1.0F, 1.0F, 1.0F);
            GL11.glEnd();
            GlStateManager.popMatrix();
        }

        endScene();
    }

    private static Framebuffer hotbar;

    /** True when the hotbar is drawn on the left arm rather than the floating screen. */
    public static boolean hotbarOnArm()
    {
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        return active && handPose[0] != null && player != null && !player.isSpectator();
    }

    /** Draws the hotbar into its own picture, to be stuck on the arm. */
    private static void captureHotbar(Minecraft mc, float partialTicks)
    {
        if (hotbar == null)
        {
            hotbar = new Framebuffer(960, 256, true);
        }

        ScaledResolution sr = new ScaledResolution(mc);
        double middle = (double)(sr.getScaledWidth() / 2);
        double bottom = (double)sr.getScaledHeight();
        hotbar.bindFramebuffer(true);
        GlStateManager.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
        GlStateManager.clear(16640);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        /* Only the strip along the bottom of the screen, offhand slot included */
        GlStateManager.ortho(middle - 120.0D, middle + 120.0D, bottom, bottom - 64.0D, 1000.0D, 3000.0D);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.translate(0.0F, 0.0F, -2000.0F);
        capturingGui = true;
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        mc.ingameGUI.renderArmHotbar(sr, partialTicks);
        capturingGui = false;
        GlStateManager.disableLighting();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
    }

    /** Your own arm and whatever it holds, drawn at the controller. */
    private static void drawArm(Minecraft mc, int hand)
    {
        EntityPlayerSP player = mc.thePlayer;
        ItemStack stack = hand == 1 ? player.getHeldItemMainhand() : player.getHeldItemOffhand();
        int light = mc.theWorld.getCombinedLight(new BlockPos(player.posX, player.posY + (double)player.getEyeHeight(), player.posZ), 0);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableRescaleNormal();
        mc.entityRenderer.enableLightmap();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)(light % 65536), (float)(light / 65536));
        RenderHelper.enableStandardItemLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        if (hand == 1)
        {
            GlStateManager.rotate(-30.0F * MathHelper.sin(player.getSwingProgress(1.0F) * (float)Math.PI), 1.0F, 0.0F, 0.0F);
        }

        if (!player.isInvisible())
        {
            RenderPlayer render = (RenderPlayer)mc.getRenderManager().<AbstractClientPlayer>getEntityRenderObject(player);
            mc.getTextureManager().bindTexture(player.getLocationSkin());
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0F, 0.0F, 0.04F);
            GlStateManager.scale(0.4F, 0.4F, 0.4F);
            GlStateManager.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
            /* Centre the arm on the aim line. Slim arms are a pixel narrower on the inner side */
            float out = "slim".equals(player.getSkinType()) ? 0.34375F : 0.375F;
            GlStateManager.translate(hand == 1 ? out : -out, -0.75F, 0.0F);
            /* The arm model leans 0.1 radians as it idles, which left your hand beside the pointer. Turn that back
             * about the shoulder it leans from */
            float shoulder = hand == 1 ? -0.3125F : 0.3125F;
            GlStateManager.translate(shoulder, 0.125F, 0.0F);
            GlStateManager.rotate(hand == 1 ? -5.7296F : 5.7296F, 0.0F, 0.0F, 1.0F);
            GlStateManager.translate(-shoulder, -0.125F, 0.0F);

            if (hand == 1)
            {
                render.renderRightArm(player);
            }
            else
            {
                render.renderLeftArm(player);
            }

            GlStateManager.popMatrix();
        }

        if (stack != null && !Spyglass.is(stack))
        {
            GlStateManager.pushMatrix();
            HeldItemPose.render(mc, player, stack, hand, true);
            GlStateManager.popMatrix();
        }

        RenderHelper.disableStandardItemLighting();
        mc.entityRenderer.disableLightmap();
        GlStateManager.disableRescaleNormal();
        GlStateManager.disableBlend();
    }

    /** Your arms where the controllers are, or plain blocks on the title screen, with a pointer line. */
    private static void drawWrist(Framebuffer gui, float shape)
    {
        /* Over everything drawn so far, including the left arm */
        GlStateManager.clear(256);
        beginScene();
        undoHead(true);
        matrix.clear();

        for (Vec3d axis : new Vec3d[] {panelRight, panelUp, panelFront, panel})
        {
            matrix.put((float)axis.xCoord).put((float)axis.yCoord).put((float)axis.zCoord).put(axis == panel ? 1.0F : 0.0F);
        }

        matrix.flip();
        GL11.glMultMatrix(matrix);
        quad(gui, WRIST_WIDTH / 2.0F, WRIST_WIDTH / 2.0F * shape, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        endScene();
        /* The right hand and its pointer still go on top, so you can see where you're clicking */
        GlStateManager.clear(256);
    }

    /** The talking icon, flat against the arm's side just to the left of the hotbar, at its elbow end. */
    private static void micIcon(Minecraft mc)
    {
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        mc.getTextureManager().bindTexture(net.minecraft.voice.VoiceClient.MIC_ICON);
        GlStateManager.resetColor();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        /* The same face of the arm as the hotbar. Slim arms are a pixel narrower */
        GlStateManager.pushMatrix();
        GlStateManager.translate(mc.thePlayer != null && "slim".equals(mc.thePlayer.getSkinType()) ? 0.046F : 0.058F, 0.008F, 0.37F);
        GlStateManager.rotate(90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.0F, 1.0F);
        GL11.glVertex3f(-0.022F, -0.022F, 0.0F);
        GL11.glTexCoord2f(1.0F, 1.0F);
        GL11.glVertex3f(0.022F, -0.022F, 0.0F);
        GL11.glTexCoord2f(1.0F, 0.0F);
        GL11.glVertex3f(0.022F, 0.022F, 0.0F);
        GL11.glTexCoord2f(0.0F, 0.0F);
        GL11.glVertex3f(-0.022F, 0.022F, 0.0F);
        GL11.glEnd();
        GlStateManager.popMatrix();
        GlStateManager.disableBlend();
    }

    private static void drawHands(Minecraft mc, Framebuffer gui, float shape)
    {
        /*
         * Blocks hide your hands, so the world's depth is kept. Over a menu or the title screen they go on top
         * instead, so you can see where you're pointing.
         */
        boolean behindBlocks = mc.theWorld != null && mc.currentScreen == null;

        if (!behindBlocks)
        {
            GlStateManager.clear(256);
        }

        for (int hand = 0; hand < 2; ++hand)
        {
            float[] h = handPose[hand];

            if (hand == 1 && onWrist(mc.currentScreen))
            {
                drawWrist(gui, shape);
            }

            if (h == null)
            {
                continue;
            }

            beginScene();

            if (behindBlocks)
            {
                /* The world is in blocks and hands are in metres, so match the depth range to compare them */
                GlStateManager.matrixMode(GL11.GL_PROJECTION);
                GlStateManager.loadIdentity();
                projection(0.05F / scale(), 100.0F / scale());
                GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            }

            undoHead(true);
            matrix.clear();

            for (int column = 0; column < 4; ++column)
            {
                matrix.put(h[column]).put(h[4 + column]).put(h[8 + column]).put(column == 3 ? 1.0F : 0.0F);
            }

            matrix.flip();
            GL11.glMultMatrix(matrix);
            GlStateManager.enableDepth();

            if (mc.theWorld != null && mc.thePlayer != null && !mc.thePlayer.isSpectator())
            {
                GlStateManager.pushMatrix();
                drawArm(mc, hand);
                GlStateManager.popMatrix();

                if (Spyglass.is(hand == 1 ? mc.thePlayer.getHeldItemMainhand() : mc.thePlayer.getHeldItemOffhand()))
                {
                    Spyglass.draw(mc, hand);
                }
            }
            else
            {
                GlStateManager.disableTexture2D();
                GlStateManager.resetColor();
                box(-0.03F, -0.035F, 0.0F, 0.03F, 0.01F, 0.14F);
            }

            if (hand == 0 && net.minecraft.voice.VoiceClient.isTalking() && !mc.gameSettings.hideGUI)
            {
                micIcon(mc);
            }

            float[] other = handPose[0];

            if (hand == 1 && other != null && VRGestures.stretching() && mc.thePlayer != null && VRGestures.slingshot(mc.thePlayer.getHeldItemMainhand()))
            {
                /* Where the pulling hand is, seen from this one */
                double[] to = new double[3];

                for (int axis = 0; axis < 3; ++axis)
                {
                    for (int i = 0; i < 3; ++i)
                    {
                        to[axis] += h[i * 4 + axis] * (other[i * 4 + 3] - h[i * 4 + 3]);
                    }
                }

                /* Lit like the arm holding it */
                int light = mc.theWorld.getCombinedLight(new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + (double)mc.thePlayer.getEyeHeight(), mc.thePlayer.posZ), 0);
                mc.entityRenderer.enableLightmap();
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)(light % 65536), (float)(light / 65536));
                HeldItemPose.bands(to[0], to[1], to[2]);
                mc.entityRenderer.disableLightmap();
            }

            if (hand == 0 && mc.theWorld != null && !mc.gameSettings.hideGUI && mc.currentScreen == null && hotbar != null && hotbarOnArm())
            {
                /* Flat against the arm's right side, reading from elbow to hand. Slim arms are a pixel narrower */
                GlStateManager.pushMatrix();
                GlStateManager.translate("slim".equals(mc.thePlayer.getSkinType()) ? 0.046F : 0.058F, 0.008F, 0.19F);
                GlStateManager.rotate(90.0F, 0.0F, 1.0F, 0.0F);
                /* Leaves no depth behind, so your other hand is never hidden by it */
                GlStateManager.depthMask(false);
                quad(hotbar, 0.15F, 0.04F, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, 1.0F, true);
                GlStateManager.depthMask(true);
                GlStateManager.popMatrix();
            }

            if (hand == 1 && mc.currentScreen == null && mc.theWorld != null && !mc.gameSettings.hideGUI && VRGestures.bowAim == null && showCrosshair() && !Spyglass.inRightHand())
            {
                crosshair(mc, pointerLength(mc));
            }

            GlStateManager.disableTexture2D();
            GlStateManager.disableDepth();
            GlStateManager.resetColor();

            /* Menus always keep the pointer line, since you need it to click */
            if (hand == 1 && !Spyglass.inRightHand() && (showPointer() || mc.currentScreen != null))
            {
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glBegin(GL11.GL_LINES);
                /* Out of the middle of your hand */
                GL11.glVertex3f(0.0F, 0.0F, 0.04F);
                GL11.glVertex3f(0.0F, 0.0F, -pointerLength(mc));
                GL11.glEnd();
            }

            endScene();
        }
    }

    /** The pointer stops at whatever it is aimed at. */
    private static float pointerLength(Minecraft mc)
    {
        if (onWrist(mc.currentScreen))
        {
            return panelDistance;
        }

        /* The pointer and crosshair stop on a floating item */
        if (mc.currentScreen == null && QuickHands.pointDistance() > 0.0D)
        {
            return (float)QuickHands.pointDistance() / scale();
        }

        if (teleportAiming && mc.currentScreen == null && mc.thePlayer != null)
        {
            Vec3d[] aim = aim(mc.thePlayer, 1.0F);

            if (aim != null)
            {
                return (teleportTarget == null ? (float)TELEPORT_RANGE : (float)aim[0].distanceTo(teleportTarget)) / scale();
            }
        }

        if (mc.currentScreen == null && mc.thePlayer != null && mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit != RayTraceResult.Type.MISS)
        {
            Vec3d[] aim = aim(mc.thePlayer, 1.0F);

            if (aim != null)
            {
                return (float)aim[0].distanceTo(mc.objectMouseOver.hitVec) / scale();
            }
        }

        return 1.5F;
    }

    /** The game's crosshair at the far end of the pointer, the same apparent size at any distance. */
    private static void crosshair(Minecraft mc, float distance)
    {
        float size = 0.015F * distance * CROSSHAIRS[index("crosshairSize", 1)];
        float uv = 15.0F / 256.0F;
        GlStateManager.disableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(Gui.ICONS);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.0F, uv);
        GL11.glVertex3f(-size, -size, -distance);
        GL11.glTexCoord2f(uv, uv);
        GL11.glVertex3f(size, -size, -distance);
        GL11.glTexCoord2f(uv, 0.0F);
        GL11.glVertex3f(size, size, -distance);
        GL11.glTexCoord2f(0.0F, 0.0F);
        GL11.glVertex3f(-size, size, -distance);
        GL11.glEnd();
        GlStateManager.disableBlend();
    }

    private static void box(float x1, float y1, float z1, float x2, float y2, float z2)
    {
        float[][] faces = {
            {x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2, 1.0F},
            {x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, 0.55F},
            {x1, y1, z1, x1, y2, z1, x1, y2, z2, x1, y1, z2, 0.75F},
            {x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, 0.75F},
            {x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1, 0.65F},
            {x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, 0.85F}};

        for (float[] f : faces)
        {
            GlStateManager.color(0.78F * f[12], 0.56F * f[12], 0.43F * f[12], 1.0F);
            GL11.glBegin(GL11.GL_QUADS);

            for (int i = 0; i < 12; i += 3)
            {
                GL11.glVertex3f(f[i], f[i + 1], f[i + 2]);
            }

            GL11.glEnd();
        }
    }

    private static float savedYaw, savedPitch;
    private static boolean aiming;

    /** Turns a direction or offset in the room into one in the world. */
    private static Vec3d toWorld(double x, double y, double z, float turn)
    {
        double c = Math.cos(Math.toRadians(turn));
        double s = Math.sin(Math.toRadians(turn));
        return new Vec3d(-x * c + z * s, y, -x * s - z * c);
    }

    /** Where the right hand is in the world and which way it points, or null to aim with the head as usual. */
    /** Set while casting with a flick, when the hand points anywhere but where you mean. */
    static Vec3d[] castAim;

    public static Vec3d[] aim(Entity entity, float partialTicks)
    {
        if (castAim != null && entity == Minecraft.getMinecraft().thePlayer)
        {
            return castAim;
        }

        /* A drawn bow aims along the arrow instead */
        if (active && VRGestures.bowAim != null && entity == Minecraft.getMinecraft().thePlayer)
        {
            return VRGestures.bowAim;
        }

        return hand(entity, partialTicks, 1);
    }

    /** Where a hand is in the world and which way it points, or null. */
    static Vec3d[] hand(Entity entity, float partialTicks, int hand)
    {
        float[] h = handPose[hand];

        if (!active || h == null || origin == null || entity != Minecraft.getMinecraft().thePlayer)
        {
            return null;
        }

        /* How far the mouse or stick has turned the room */
        float turn = entity.rotationYaw - headYaw;
        Vec3d from = entity.getPositionEyes(partialTicks).add(toWorld(h[3] - origin[0], h[7] - origin[1], h[11] - origin[2], turn).scale(scale()));

        if (entity.worldObj != null)
        {
            Vec3d eyes = entity.getPositionEyes(partialTicks);
            RayTraceResult wall = entity.worldObj.rayTraceBlocks(eyes, from, false, true, false);

            if (wall != null && wall.typeOfHit == RayTraceResult.Type.BLOCK)
            {
                from = wall.hitVec.add(eyes.subtract(wall.hitVec).normalize().scale(0.05D));
            }
        }

        return new Vec3d[] {from, toWorld(-h[2], -h[6], -h[10], turn)};
    }

    /** A hand's place and direction in the room, unaffected by turning or walking. */
    static Vec3d[] roomHand(int hand)
    {
        float[] h = handPose[hand];
        return h == null ? null : new Vec3d[] {new Vec3d(h[3], h[7], h[11]), new Vec3d(-h[2], -h[6], -h[10])};
    }

    /** Which way is up out of the hand, in the world, or null. */
    static Vec3d handUp(Entity entity, int hand)
    {
        float[] h = handPose[hand];
        return h == null ? null : toWorld(h[1], h[5], h[9], entity.rotationYaw - headYaw);
    }

    /** The same in the room. */
    static Vec3d roomHandUp(int hand)
    {
        float[] h = handPose[hand];
        return h == null ? null : new Vec3d(h[1], h[5], h[9]);
    }

    /** Turns a movement in the room into one in the world. */
    static Vec3d roomToWorld(Entity entity, Vec3d move)
    {
        return toWorld(move.xCoord, move.yCoord, move.zCoord, entity.rotationYaw - headYaw).scale(scale());
    }

    /**
     * The way the headset faces in the world as yaw, pitch and roll in degrees, then how far in blocks it has
     * come down from standing height, then 1 if it is so low you must be lying down. Null without a headset.
     */
    static float[] headState(Entity entity)
    {
        if (!active || head == null || origin == null)
        {
            return null;
        }

        float turn = entity.rotationYaw - headYaw;
        Vec3d way = toWorld(-head[2], -head[6], -head[10], turn).normalize();
        Vec3d up = toWorld(head[1], head[5], head[9], turn).normalize();
        double yaw = Math.atan2(-way.xCoord, way.zCoord);
        /* Sideways and up for a level head facing this way, to measure the tilt against */
        Vec3d right = new Vec3d(-Math.cos(yaw), 0.0D, -Math.sin(yaw));
        Vec3d level = right.crossProduct(way);
        boolean standing = !seated() && origin[1] > 1.0F;
        return new float[] {(float)Math.toDegrees(yaw), (float)-Math.toDegrees(Math.asin(Math.max(-1.0D, Math.min(1.0D, way.yCoord)))),
            (float)Math.toDegrees(Math.atan2(up.dotProduct(right), up.dotProduct(level))),
            standing ? Math.max(0.0F, (origin[1] - head[7]) * scale()) : 0.0F, standing && head[7] < origin[1] * 0.35F ? 1.0F : 0.0F};
    }

    /** How far the head is from the player's eyes, in the world. */
    static Vec3d headOffset(Entity entity)
    {
        return head == null || origin == null ? Vec3d.ZERO : toWorld(head[3] - origin[0], head[7] - origin[1], head[11] - origin[2], entity.rotationYaw - headYaw).scale(scale());
    }

    public static void buzz(int hand, int microseconds)
    {
        if (active && handDevice[hand] >= 0)
        {
            system.TriggerHapticPulse.apply(handDevice[hand], 0, (short)Math.min(3999, microseconds));
        }
    }

    static boolean teleportAiming()
    {
        return teleportAiming;
    }

    public static boolean gestures()
    {
        return on("gestures");
    }

    public static void toggleGestures()
    {
        set("gestures", Boolean.toString(!gestures()));
    }

    /** Has the server see the player facing where the hand points, for throwing and shooting. Always paired with endAim. */
    public static void startAim(EntityPlayer player, NetHandlerPlayClient connection)
    {
        Vec3d[] aim = aim(player, 1.0F);

        if (aim == null)
        {
            return;
        }

        aiming = true;
        savedYaw = player.rotationYaw;
        savedPitch = player.rotationPitch;
        Vec3d way = aim[1];
        float yaw = (float)Math.toDegrees(Math.atan2(-way.xCoord, way.zCoord));
        /* Keep the number near the old one, so nothing spins the long way round */
        yaw = savedYaw + (yaw - savedYaw - 360.0F * (float)Math.floor((yaw - savedYaw + 180.0F) / 360.0F));
        player.rotationYaw = yaw;
        player.rotationPitch = (float)-Math.toDegrees(Math.asin(Math.max(-1.0D, Math.min(1.0D, way.yCoord))));
        connection.sendPacket(new CPacketPlayer.Rotation(player.rotationYaw, player.rotationPitch, player.onGround));
    }

    public static void endAim(EntityPlayer player)
    {
        if (aiming)
        {
            aiming = false;
            player.rotationYaw = savedYaw;
            player.rotationPitch = savedPitch;
        }
    }

    public static boolean isActive()
    {
        return active;
    }

    private static boolean init(Minecraft mc)
    {
        if (tried)
        {
            return active;
        }

        tried = true;

        if (!Boolean.getBoolean("reventure.vr") && !isEnabled())
        {
            return false;
        }

        try
        {
            extractOpenVR(mc.mcDataDir);
            NativeLibrary.addSearchPath("openvr_api", mc.mcDataDir.getAbsolutePath());
            IntBuffer error = IntBuffer.allocate(1);
            JOpenVRLibrary.VR_InitInternal(error, JOpenVRLibrary.EVRApplicationType.EVRApplicationType_VRApplication_Scene);
            check(error);
            system = new VR_IVRSystem_FnTable(JOpenVRLibrary.VR_GetGenericInterface(JOpenVRLibrary.IVRSystem_Version, error));
            check(error);
            system.setAutoSynch(false);
            system.read();
            compositor = new VR_IVRCompositor_FnTable(JOpenVRLibrary.VR_GetGenericInterface(JOpenVRLibrary.IVRCompositor_Version, error));
            check(error);
            compositor.setAutoSynch(false);
            compositor.read();

            IntByReference w = new IntByReference();
            IntByReference h = new IntByReference();
            system.GetRecommendedRenderTargetSize.apply(w, h);
            width = w.getValue();
            height = h.getValue();

            poseReference = new TrackedDevicePose_t.ByReference();
            poses = (TrackedDevicePose_t[])poseReference.toArray(JOpenVRLibrary.k_unMaxTrackedDeviceCount);

            for (int i = 0; i < 2; ++i)
            {
                buffers[i] = new Framebuffer(width, height, true);
                textures[i] = new Texture_t();
                textures[i].handle = Pointer.createConstant(buffers[i].framebufferTexture);
                textures[i].eType = JOpenVRLibrary.ETextureType.ETextureType_TextureType_OpenGL;
                textures[i].eColorSpace = JOpenVRLibrary.EColorSpace.EColorSpace_ColorSpace_Gamma;
                textures[i].write();
                HmdMatrix34_t m = system.GetEyeToHeadTransform.apply(i == 0 ? JOpenVRLibrary.EVREye.EVREye_Eye_Left : JOpenVRLibrary.EVREye.EVREye_Eye_Right);
                eyeOffset[i] = new float[] {m.m[3], m.m[7], m.m[11]};
            }

            /* The headset sets the pace, so the monitor must not hold frames back */
            Display.setVSyncEnabled(false);
            active = true;
            capturingGui = true;
            System.out.println("[VR] Started, " + width + "x" + height + " per eye");
        }
        catch (Throwable t)
        {
            System.out.println("[VR] Couldn't start, playing flat: " + t);
        }

        return active;
    }

    private static void check(IntBuffer error)
    {
        if (error.get(0) != 0)
        {
            throw new IllegalStateException(JOpenVRLibrary.VR_GetVRInitErrorAsEnglishDescription(error.get(0)).getString(0));
        }
    }

    /** Called where the world would be drawn. In VR it is drawn later, so this leaves a see-through background for the HUD. */
    public static boolean deferWorld()
    {
        if (!active)
        {
            return false;
        }

        GlStateManager.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
        GlStateManager.clear(16640);
        return true;
    }

    /** Called once the menus and HUD are drawn: renders both eyes, sends them to the headset and mirrors to the window. */
    public static void endFrame(float partialTicks)
    {
        Minecraft mc = Minecraft.getMinecraft();

        if (!init(mc))
        {
            return;
        }

        capturingGui = false;
        boolean inWorld = mc.theWorld != null && mc.thePlayer != null;
        trackHead(inWorld ? mc.thePlayer : null);

        if (head == null)
        {
            capturingGui = true;
            return;
        }

        Framebuffer gui = mc.getFramebuffer();

        if (inWorld && !mc.skipRenderWorld)
        {
            Spyglass.frame(mc, partialTicks);
        }

        VRKeyboard.update(mc, head, handPose);

        /* A menu is pinned where you were looking when it opened; the HUD follows your head */
        if (mc.currentScreen != openScreen)
        {
            if (openScreen == null)
            {
                anchor[0] = head[3] - origin[0];
                anchor[1] = head[7] - origin[1];
                anchor[2] = head[11] - origin[2];
                anchorYaw = headYaw;
            }

            openScreen = mc.currentScreen;
        }

        wrist(mc);
        point(mc, (float)mc.displayHeight / (float)mc.displayWidth);

        /* The headset can't see the system cursor, so draw a marker where the mouse is */
        if (mc.currentScreen != null)
        {
            gui.bindFramebuffer(true);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(net.minecraft.client.controller.ControllerSupport.getX() - 5, net.minecraft.client.controller.ControllerSupport.getY() - 5, 10, 10);
            GL11.glClearColor(0.0F, 0.0F, 0.0F, 1.0F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL11.glScissor(net.minecraft.client.controller.ControllerSupport.getX() - 3, net.minecraft.client.controller.ControllerSupport.getY() - 3, 6, 6);
            GL11.glClearColor(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }

        if (inWorld && !mc.gameSettings.hideGUI && mc.currentScreen == null && hotbarOnArm())
        {
            captureHotbar(mc, partialTicks);
        }

        int displayWidth = mc.displayWidth;
        int displayHeight = mc.displayHeight;

        try
        {
            for (int i = 0; i < 2; ++i)
            {
                eye = i;
                mc.displayWidth = width;
                mc.displayHeight = height;
                mc.setFramebuffer(buffers[i]);
                buffers[i].bindFramebuffer(true);
                GlStateManager.clearColor(0.05F, 0.05F, 0.07F, 1.0F);
                GlStateManager.clear(16640);

                if (inWorld && !mc.skipRenderWorld)
                {
                    mc.entityRenderer.renderWorld(partialTicks, System.nanoTime() + 4000000L);
                    buffers[i].bindFramebuffer(true);
                }
                else if (!inWorld)
                {
                    drawPanorama(mc);
                }

                drawBlackout(mc, partialTicks);
                drawVignette(mc);
                drawScreen(mc, gui, (float)displayHeight / (float)displayWidth);
                beginScene();
                undoHead(true);
                VRKeyboard.draw(mc);
                endScene();
                drawFootprint(mc, partialTicks);
                drawHands(mc, gui, (float)displayHeight / (float)displayWidth);
            }
        }
        finally
        {
            eye = -1;
            mc.displayWidth = displayWidth;
            mc.displayHeight = displayHeight;
            mc.setFramebuffer(gui);
        }

        compositor.Submit.apply(JOpenVRLibrary.EVREye.EVREye_Eye_Left, textures[0], null, JOpenVRLibrary.EVRSubmitFlags.EVRSubmitFlags_Submit_Default);
        compositor.Submit.apply(JOpenVRLibrary.EVREye.EVREye_Eye_Right, textures[1], null, JOpenVRLibrary.EVRSubmitFlags.EVRSubmitFlags_Submit_Default);
        GL11.glFlush();
        mirror(gui);
        capturingGui = true;
    }

    /** The floating screen with the menus or HUD on it, drawn over the current eye. */
    private static void drawScreen(Minecraft mc, Framebuffer gui, float shape)
    {
        beginScene();

        /* The wrist inventory is drawn with the hands, so it can go over the arm it floats above */
        if (onWrist(mc.currentScreen))
        {
            endScene();
            return;
        }

        if (mc.currentScreen != null && mc.theWorld != null || mc.theWorld == null)
        {
            /* Undo the head's turn and position, leaving the screen fixed in the room */
            undoHead(true);
            GlStateManager.translate(origin[0] + anchor[0], origin[1] + anchor[1], origin[2] + anchor[2]);
            GlStateManager.rotate(-anchorYaw, 0.0F, 1.0F, 0.0F);
        }
        else if (mc.currentScreen == null)
        {
            if (!hudFollowsHead())
            {
                /* Stays level and in front of your body, coming along once you've looked well away */
                float away = headYaw - hudYaw;
                away -= 360.0F * (float)Math.floor((away + 180.0F) / 360.0F);
                hudYaw += away - Math.max(-35.0F, Math.min(35.0F, away));
                undoHead(true);
                GlStateManager.translate(head[3], head[7], head[11]);
                GlStateManager.rotate(-hudYaw, 0.0F, 1.0F, 0.0F);
            }

            GlStateManager.translate(0.0F, HUD_HEIGHTS[index("hudHeight", 0)], 0.0F);
        }

        GlStateManager.translate(0.0F, 0.0F, -DISTANCES[index("distance", 1)]);
        float x = SIZES[index("size", 1)] / 2.0F;
        /* Recorded colours are already scaled by their opacity */
        float shade = mc.currentScreen == null && mc.theWorld != null ? OPACITIES[index("hudOpacity", 0)] : 1.0F;
        quad(gui, x, x * shape, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, shade, false);

        if (mc.theWorld == null && mc.currentScreen instanceof net.minecraft.client.gui.GuiMainMenu)
        {
            TitleModel.draw(mc, x, x * shape);
        }

        endScene();
    }

    /** Puts the left eye behind the menus in the window, so the monitor still shows the game. */
    private static void mirror(Framebuffer screen)
    {
        screen.bindFramebuffer(true);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        /* Show only the middle of the eye, in the window's shape: the whole lens view looks stretched and very wide */
        float window = (float)Math.max(1, org.lwjgl.opengl.Display.getWidth()) / (float)Math.max(1, org.lwjgl.opengl.Display.getHeight());
        float eyeShape = (float)width / (float)height;
        float across = 0.75F;
        float up = across * eyeShape / window;

        if (up > 1.0F)
        {
            across /= up;
            up = 1.0F;
        }

        /* Drawing a larger quad than the window crops the rest away */
        /* Covers the menus and HUD, so the window shows only what you see of the world */
        quad(buffers[0], 1.0F / across, 1.0F / up, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
    }

    private static void quad(Framebuffer source, float x, float y, int sourceBlend, int destBlend)
    {
        quad(source, x, y, sourceBlend, destBlend, 1.0F, false);
    }

    private static void quad(Framebuffer source, float x, float y, int sourceBlend, int destBlend, float shade, boolean depth)
    {
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        if (depth)
        {
            GlStateManager.enableDepth();
        }
        else
        {
            GlStateManager.disableDepth();
        }

        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(sourceBlend, destBlend);
        GlStateManager.resetColor();
        GlStateManager.color(shade, shade, shade, shade);
        source.bindFramebufferTexture();
        float u = (float)source.framebufferWidth / (float)source.framebufferTextureWidth;
        float v = (float)source.framebufferHeight / (float)source.framebufferTextureHeight;
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.0F, 0.0F);
        GL11.glVertex3f(-x, -y, 0.0F);
        GL11.glTexCoord2f(u, 0.0F);
        GL11.glVertex3f(x, -y, 0.0F);
        GL11.glTexCoord2f(u, v);
        GL11.glVertex3f(x, y, 0.0F);
        GL11.glTexCoord2f(0.0F, v);
        GL11.glVertex3f(-x, y, 0.0F);
        GL11.glEnd();
        source.unbindFramebufferTexture();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableDepth();
    }

    /** Waits for the headset, then turns the player to look where the head does. */
    private static void trackHead(EntityPlayerSP player)
    {
        compositor.WaitGetPoses.apply(poseReference, JOpenVRLibrary.k_unMaxTrackedDeviceCount, null, 0);
        TrackedDevicePose_t pose = poses[0];
        pose.read();

        if (pose.bPoseIsValid == 0)
        {
            return;
        }

        /* Rows of a 3x4: columns are the head's right, up and back directions, then its position */
        float[] m = pose.mDeviceToAbsoluteTracking.m;
        head = m.clone();

        if (origin == null)
        {
            origin = new float[] {m[3], m[7], m[11]};
        }

        if (player != null)
        {
            follow(player);
        }

        float dx = m[3] - origin[0];
        float dy = m[7] - origin[1];
        float dz = m[11] - origin[2];
        headX = dx * m[0] + dy * m[4] + dz * m[8];
        headY = dx * m[1] + dy * m[5] + dz * m[9];
        headZ = dx * m[2] + dy * m[6] + dz * m[10];

        float yaw = (float)Math.toDegrees(Math.atan2(-m[2], m[10]));
        float pitch = (float)-Math.toDegrees(Math.asin(Math.max(-1.0F, Math.min(1.0F, -m[6]))));
        roll = (float)-Math.toDegrees(Math.atan2(m[4], m[5]));

        /* The mouse still turns the body; the head adds to it */
        headYaw = yaw;

        if (player == null)
        {
            lastYaw = yaw;
            return;
        }

        float turn = yaw - lastYaw;
        turn -= 360.0F * (float)Math.floor((turn + 180.0F) / 360.0F);
        lastYaw = yaw;
        player.rotationYaw += turn;
        player.prevRotationYaw += turn;
        player.rotationPitch = pitch;
        player.prevRotationPitch = pitch;
    }

    private static boolean leaned;

    /**
     * Walks the player to wherever your head has got to, so the hitbox stays under you and turning
     * pivots on you rather than on the spot you started from.
     */
    private static void follow(EntityPlayerSP player)
    {
        if (player.isRiding() || player.isPlayerSleeping() || !player.isEntityAlive() || Minecraft.getMinecraft().isGamePaused())
        {
            return;
        }

        float turn = player.rotationYaw - lastYaw;
        float roomX = head[3] - origin[0];
        float roomZ = head[11] - origin[2];
        float distance = roomX * roomX + roomZ * roomZ;

        if (distance < 1.0E-6F)
        {
            return;
        }

        Vec3d want = toWorld(roomX, 0.0D, roomZ, turn).scale(scale());

        /* In a chair, leaning about only moves your head */
        if (seated())
        {
            if (distance > 1.0F)
            {
                shiftOrigin(roomX, roomZ);
            }
            else
            {
                lean(player, want, roomX, roomZ);
            }

            return;
        }

        /* Crouched, the hitbox stays put and only your head moves, so you can peer over edges */
        if (!player.capabilities.isFlying && (player.isSneaking() || crouching()))
        {
            leaned = true;
            lean(player, want, roomX, roomZ);
            return;
        }

        /* A jump this big is the tracking finding itself again, not a step */
        if (distance > 1.0F)
        {
            shiftOrigin(roomX, roomZ);
            return;
        }

        /* Standing up while still leaning out must not drop you: wait until your head is back over ground */
        if (leaned && player.onGround && player.worldObj.getCollisionBoxes(player, player.getEntityBoundingBox().offset(want.xCoord, -0.6D, want.zCoord)).isEmpty())
        {
            lean(player, want, roomX, roomZ);
            return;
        }

        leaned = false;

        /* Creep there, so a big step can't skip past a pane, fence or door */
        int pieces = (int)Math.ceil(want.lengthVector() / 0.05D);

        for (int i = 0; i < pieces; ++i)
        {
            step(player, want.xCoord / pieces, 0.0D);
            step(player, 0.0D, want.zCoord / pieces);
        }

        /* Whatever a wall stopped is forgotten, so your view stays on this side of it */
        shiftOrigin(roomX, roomZ);
    }

    /** Lets the head move away from the hitbox, but not into or through anything. */
    private static void lean(EntityPlayerSP player, Vec3d want, float roomX, float roomZ)
    {
        double y = player.posY + player.getEyeHeight() + (head[7] - origin[1]) * scale();
        int pieces = (int)Math.ceil(want.lengthVector() / 0.05D);

        for (int i = 0; i <= pieces; ++i)
        {
            double part = (double)i / pieces;

            if (blocked(player, player.posX + want.xCoord * part, y, player.posZ + want.zCoord * part, 0.15D))
            {
                /* Nothing to do if even the start is inside something */
                if (i > 0)
                {
                    float over = 1.0F - (float)(i - 1) / pieces;
                    shiftOrigin(roomX * over, roomZ * over);
                }

                return;
            }
        }
    }

    private static boolean blocked(EntityPlayerSP player, double x, double y, double z, double size)
    {
        return !player.worldObj.getCollisionBoxes(player, new AxisAlignedBB(x - size, y - size, z - size, x + size, y + size, z + size)).isEmpty();
    }

    private static float vignetteFade;

    /** Darkens the edge of your view while you're moving, which helps against motion sickness. */
    private static void drawVignette(Minecraft mc)
    {
        float inner = VIGNETTES[index("vignette", 0)];
        EntityPlayerSP player = mc.thePlayer;

        if (inner == 0.0F || player == null || mc.theWorld == null || mc.currentScreen != null)
        {
            vignetteFade = 0.0F;
            return;
        }

        /* Once a frame, not once an eye. Real steps move the previous position too, so they don't count */
        if (eye == 0)
        {
            double x = player.posX - player.prevPosX;
            double y = player.posY - player.prevPosY;
            double z = player.posZ - player.prevPosZ;
            float want = x * x + y * y + z * z > 0.002D ? 1.0F : 0.0F;
            vignetteFade += MathHelper.clamp_float(want - vignetteFade, -0.05F, 0.1F);
        }

        if (vignetteFade <= 0.0F)
        {
            return;
        }

        beginScene();
        GlStateManager.disableDepth();
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        float[] radius = {inner, inner + 0.25F, 6.0F};
        float[] alpha = {0.0F, vignetteFade, vignetteFade};

        for (int ring = 0; ring < 2; ++ring)
        {
            GL11.glBegin(GL11.GL_QUAD_STRIP);

            for (int i = 0; i <= 48; ++i)
            {
                float angle = (float)i / 48.0F * (float)Math.PI * 2.0F;

                for (int edge = ring; edge <= ring + 1; ++edge)
                {
                    GL11.glColor4f(0.0F, 0.0F, 0.0F, alpha[edge]);
                    GL11.glVertex3f(MathHelper.cos(angle) * radius[edge], MathHelper.sin(angle) * radius[edge], -1.0F);
                }
            }

            GL11.glEnd();
        }

        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.disableBlend();
        endScene();
    }

    /** Blacks out the world if your head still ends up inside something, like standing up into a ceiling. */
    private static void drawBlackout(Minecraft mc, float partialTicks)
    {
        EntityPlayerSP player = mc.thePlayer;

        if (mc.theWorld == null || player == null || origin == null || player.isSpectator() || player.isRiding() || player.isPlayerSleeping())
        {
            return;
        }

        Vec3d at = player.getPositionEyes(partialTicks).add(headOffset(player));

        if (!blocked(player, at.xCoord, at.yCoord, at.zCoord, 0.08D))
        {
            return;
        }

        beginScene();
        GlStateManager.disableDepth();
        GlStateManager.disableTexture2D();
        GlStateManager.color(0.0F, 0.0F, 0.0F, 1.0F);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex3f(-2.0F, -2.0F, -0.2F);
        GL11.glVertex3f(2.0F, -2.0F, -0.2F);
        GL11.glVertex3f(2.0F, 2.0F, -0.2F);
        GL11.glVertex3f(-2.0F, 2.0F, -0.2F);
        GL11.glEnd();
        endScene();
    }

    /** Moves the starting point, leaving an open menu where it is in the room. */
    private static void shiftOrigin(float x, float z)
    {
        origin[0] += x;
        origin[2] += z;
        anchor[0] -= x;
        anchor[2] -= z;
    }

    /** Moves the player a little if nothing is in the way, stepping up onto low things. */
    private static boolean step(EntityPlayerSP player, double x, double z)
    {
        if (x == 0.0D && z == 0.0D)
        {
            return false;
        }

        AxisAlignedBB box = player.getEntityBoundingBox().offset(x, 0.0D, z);

        for (double up = 0.0D; up <= (player.onGround ? 0.6D : 0.0D); up += 0.0625D)
        {
            if (player.worldObj.getCollisionBoxes(player, box.offset(0.0D, up, 0.0D)).isEmpty())
            {
                player.setPosition(player.posX + x, player.posY + up, player.posZ + z);
                /* Last tick's position moves too, or the view would lag behind your head */
                player.prevPosX += x;
                player.prevPosY += up;
                player.prevPosZ += z;
                player.lastTickPosX += x;
                player.lastTickPosY += up;
                player.lastTickPosZ += z;
                return true;
            }
        }

        return false;
    }

    /** A square on the ground the size of your hitbox. */
    private static void drawFootprint(Minecraft mc, float partialTicks)
    {
        EntityPlayerSP player = mc.thePlayer;

        if (mc.theWorld == null || player == null || origin == null || player.isSpectator() || player.isRiding() || player.isPlayerSleeping() || mc.gameSettings.hideGUI)
        {
            return;
        }

        float turn = player.rotationYaw - headYaw;
        double c = Math.cos(Math.toRadians(turn));
        double n = Math.sin(Math.toRadians(turn));
        double half = (double)player.width / 2.0D / scale();
        float y = origin[1] - player.getEyeHeight() / scale() + 0.01F;
        beginScene();
        undoHead(true);
        GlStateManager.disableTexture2D();
        GlStateManager.disableDepth();
        GlStateManager.resetColor();
        /* A faint shadow, so it doesn't pull your eye */
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.color(0.0F, 0.0F, 0.0F, 0.25F);
        GL11.glBegin(GL11.GL_QUADS);

        for (int corner = 0; corner < 4; ++corner)
        {
            /* Corners in world directions, so the square stays lined up with the hitbox */
            double x = corner == 1 || corner == 2 ? half : -half;
            double z = corner >= 2 ? half : -half;
            GL11.glVertex3f(origin[0] + (float)(-c * x - n * z), y, origin[2] + (float)(n * x - c * z));
        }

        GL11.glEnd();
        GlStateManager.disableBlend();
        endScene();
    }

    /** Replaces the flat projection with the headset lens projection while drawing an eye. */
    public static void projection(float near, float far)
    {
        if (eye < 0)
        {
            return;
        }

        HmdMatrix44_t m = system.GetProjectionMatrix.apply(eye == 0 ? JOpenVRLibrary.EVREye.EVREye_Eye_Left : JOpenVRLibrary.EVREye.EVREye_Eye_Right, near, far);
        matrix.clear();

        for (int column = 0; column < 4; ++column)
        {
            for (int row = 0; row < 4; ++row)
            {
                matrix.put(m.m[row * 4 + column]);
            }
        }

        matrix.flip();
        GL11.glLoadMatrix(matrix);
    }

    /** Moves the camera to this eye and tilts it with the head. Called right after the view matrix is reset. */
    public static void camera()
    {
        if (eye >= 0)
        {
            float s = scale();
            GlStateManager.translate(-(headX + eyeOffset[eye][0]) * s, -(headY + eyeOffset[eye][1]) * s, -(headZ + eyeOffset[eye][2]) * s);
            GlStateManager.rotate(roll, 0.0F, 0.0F, 1.0F);
        }
    }
}
