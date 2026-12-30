package net.minecraft.client.vr;

import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.IntBuffer;
import jopenvr.HmdMatrix34_t;
import jopenvr.HmdMatrix44_t;
import jopenvr.JOpenVRLibrary;
import jopenvr.Texture_t;
import jopenvr.TrackedDevicePose_t;
import jopenvr.VRControllerState_t;
import jopenvr.VR_IVRCompositor_FnTable;
import jopenvr.VR_IVRSystem_FnTable;

/** The headset through SteamVR. */
public class OpenVRRuntime implements VRRuntime, VRRuntime.Resizable
{
    private VR_IVRSystem_FnTable system;
    private VR_IVRCompositor_FnTable compositor;
    private TrackedDevicePose_t.ByReference poseReference;
    private TrackedDevicePose_t[] poses;
    private final Texture_t[] textures = new Texture_t[2];
    private final int[] handDevice = {-1, -1};
    private int width, height;

    public void start(File gameDir) throws Exception
    {
        extractOpenVR(gameDir);
        NativeLibrary.addSearchPath("openvr_api", gameDir.getAbsolutePath());
        IntBuffer error = IntBuffer.allocate(1);
        JOpenVRLibrary.VR_InitInternal(error, JOpenVRLibrary.EVRApplicationType.EVRApplicationType_VRApplication_Scene);
        check(error);
        this.system = new VR_IVRSystem_FnTable(JOpenVRLibrary.VR_GetGenericInterface(JOpenVRLibrary.IVRSystem_Version, error));
        check(error);
        this.system.setAutoSynch(false);
        this.system.read();
        this.compositor = new VR_IVRCompositor_FnTable(JOpenVRLibrary.VR_GetGenericInterface(JOpenVRLibrary.IVRCompositor_Version, error));
        check(error);
        this.compositor.setAutoSynch(false);
        this.compositor.read();

        IntByReference w = new IntByReference();
        IntByReference h = new IntByReference();
        this.system.GetRecommendedRenderTargetSize.apply(w, h);
        this.width = w.getValue();
        this.height = h.getValue();
        this.poseReference = new TrackedDevicePose_t.ByReference();
        this.poses = (TrackedDevicePose_t[])this.poseReference.toArray(JOpenVRLibrary.k_unMaxTrackedDeviceCount);
    }

    private static void check(IntBuffer error)
    {
        if (error.get(0) != 0)
        {
            throw new IllegalStateException(JOpenVRLibrary.VR_GetVRInitErrorAsEnglishDescription(error.get(0)).getString(0));
        }
    }

    public float defaultScale()
    {
        return 1.0F;
    }

    public float maxScale()
    {
        return 1.5F;
    }

    /* SteamVR takes textures of any size */
    public void setEyeSize(int width, int height)
    {
    }

    public int width()
    {
        return this.width;
    }

    public int height()
    {
        return this.height;
    }

    public void setEyeTextures(int left, int right)
    {
        for (int i = 0; i < 2; ++i)
        {
            this.textures[i] = new Texture_t();
            this.textures[i].handle = Pointer.createConstant(i == 0 ? left : right);
            this.textures[i].eType = JOpenVRLibrary.ETextureType.ETextureType_TextureType_OpenGL;
            this.textures[i].eColorSpace = JOpenVRLibrary.EColorSpace.EColorSpace_ColorSpace_Gamma;
            this.textures[i].write();
        }
    }

    private static int eyeId(int eye)
    {
        return eye == 0 ? JOpenVRLibrary.EVREye.EVREye_Eye_Left : JOpenVRLibrary.EVREye.EVREye_Eye_Right;
    }

    public float[] eyeToHead(int eye)
    {
        HmdMatrix34_t m = this.system.GetEyeToHeadTransform.apply(eyeId(eye));
        return m.m.clone();
    }

    public float[] projection(int eye, float near, float far)
    {
        HmdMatrix44_t m = this.system.GetProjectionMatrix.apply(eyeId(eye), near, far);
        return m.m.clone();
    }

    public float[] waitPoses()
    {
        this.compositor.WaitGetPoses.apply(this.poseReference, JOpenVRLibrary.k_unMaxTrackedDeviceCount, null, 0);
        return this.pose(0);
    }

    private float[] pose(int device)
    {
        TrackedDevicePose_t pose = this.poses[device];
        pose.read();
        return pose.bPoseIsValid == 0 ? null : pose.mDeviceToAbsoluteTracking.m.clone();
    }

    public Controller controller(int hand)
    {
        int device = this.system.GetTrackedDeviceIndexForControllerRole.apply(hand == 0 ? JOpenVRLibrary.ETrackedControllerRole.ETrackedControllerRole_TrackedControllerRole_LeftHand : JOpenVRLibrary.ETrackedControllerRole.ETrackedControllerRole_TrackedControllerRole_RightHand);
        this.handDevice[hand] = -1;

        if (device <= 0 || device >= this.poses.length)
        {
            return null;
        }

        VRControllerState_t state = new VRControllerState_t();

        if (this.system.GetControllerState.apply(device, state, state.size()) == 0)
        {
            return null;
        }

        state.read();
        this.handDevice[hand] = device;
        Controller controller = new Controller();
        controller.pressed = state.ulButtonPressed;
        controller.touched = state.ulButtonTouched;
        controller.trigger = state.rAxis[1].x;
        controller.stickX = state.rAxis[0].x;
        controller.stickY = state.rAxis[0].y;
        controller.pose = this.pose(device);
        return controller;
    }

    public boolean isWand(int hand)
    {
        return this.handDevice[hand] >= 0 && this.system.GetInt32TrackedDeviceProperty.apply(this.handDevice[hand], JOpenVRLibrary.ETrackedDeviceProperty.ETrackedDeviceProperty_Prop_Axis0Type_Int32, new IntByReference()) == 1;
    }

    public void haptic(int hand, int microseconds)
    {
        if (this.handDevice[hand] >= 0)
        {
            this.system.TriggerHapticPulse.apply(this.handDevice[hand], 0, (short)Math.min(3999, microseconds));
        }
    }

    public void submit()
    {
        for (int i = 0; i < 2; ++i)
        {
            this.compositor.Submit.apply(eyeId(i), this.textures[i], null, JOpenVRLibrary.EVRSubmitFlags.EVRSubmitFlags_Submit_Default);
        }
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
}
