package net.minecraft.client.vr;

import java.io.File;

/**
 * Everything the game needs from a headset. PC uses OpenVRRuntime (SteamVR). Another one can be picked with
 * -Dreventure.vr.runtime=class.name, which is how a standalone headset plugs in.
 * <p>
 * Poses are 3x4 matrices in rows: right, up, back and position. Eye 0 and hand 0 are the left ones.
 */
public interface VRRuntime
{
    /**
     * A runtime whose eye pictures can be drawn at a chosen size, changed while playing. Its width() and height() are
     * the headset's full (100%) size, and setEyeSize comes before the textures of that size.
     */
    interface Resizable
    {
        /* The part of the full size to start at, and the most it can go to */
        float defaultScale();

        float maxScale();

        void setEyeSize(int width, int height);
    }

    /** One controller as it is this frame. */
    final class Controller
    {
        /** Null while the controller isn't tracked. */
        public float[] pose;
        /** Bits: 1 menu or B/Y, 2 grip, 7 A/X, 32 stick click or touch, 33 trigger. */
        public long pressed, touched;
        public float trigger, stickX, stickY;
    }

    /** Connects to the headset, or throws if there isn't one. */
    void start(File gameDir) throws Exception;

    /* The size to draw each eye at */
    int width();

    int height();

    /** The GL textures the eyes are drawn into, given once after start. */
    void setEyeTextures(int left, int right);

    /** Where an eye sits relative to the head, as a 3x4 matrix. */
    float[] eyeToHead(int eye);

    /** A 4x4 projection matrix in rows. */
    float[] projection(int eye, float near, float far);

    /** Waits for the next frame and returns the head's pose, or null if it isn't tracked. */
    float[] waitPoses();

    /** Null if that controller isn't there. */
    Controller controller(int hand);

    /** A Vive wand, which sits at a different angle in the hand. */
    boolean isWand(int hand);

    void haptic(int hand, int microseconds);

    /** Sends both eye textures to the headset. */
    void submit();
}
