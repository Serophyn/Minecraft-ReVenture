package net.minecraft.voice;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.util.SoundCategory;

public class VoiceClient
{
    private static final Logger LOGGER = LogManager.getLogger();

    private static final AudioFormat FORMAT = new AudioFormat(16000.0F, 16, 1, true, false);
    private static final int FRAME_SAMPLES = 320;                 // 20 ms
    private static final int FRAME_BYTES = FRAME_SAMPLES * 2;
    private static final int MAX_QUEUED_FRAMES = 10;              // 200 ms. Older frames are dropped so delay can't build up.

    /** How much a speaker's voice is muffled (one-pole low-pass) per wall in the way. */
    private static final float[] MUFFLE = {1.0F, 0.5F, 0.32F, 0.22F, 0.16F};

    private static class Speaker
    {
        final ConcurrentLinkedQueue<short[]> queue = new ConcurrentLinkedQueue<short[]>();
        float lowPass;
        volatile long lastHeard;
    }

    private static final Map<Integer, Speaker> SPEAKERS = new ConcurrentHashMap<Integer, Speaker>();

    private static volatile boolean running;
    private static volatile boolean talking;
    /* Open mic: whether it may send now, and until when the last sound keeps it sending */
    private static volatile boolean open;
    private static volatile long heardUntil;
    private static boolean muted;
    private static volatile TargetDataLine micLine;
    private static Minecraft mc;

    /* ---------------- lifecycle ---------------- */

    /** Called every client tick. */
    public static void tick(Minecraft minecraft)
    {
        mc = minecraft;
        boolean want = minecraft.theWorld != null && minecraft.thePlayer != null && minecraft.gameSettings.voiceEnabled;

        if (want && !running)
        {
            start();
        }
        else if (!want && running)
        {
            stop();
        }

        boolean openMic = minecraft.gameSettings.voiceOpenMic;
        boolean heard = want && hasListeners(minecraft);

        /* With an open mic the talk key mutes and unmutes instead */
        while (minecraft.gameSettings.keyBindVoice.isPressed())
        {
            if (openMic && want)
            {
                muted = !muted;
                net.minecraft.client.vr.QuickHands.popup(muted ? "Mic muted" : "Mic on");
            }
        }

        /* Menus don't cut an open mic off */
        open = heard && openMic && !muted;
        talking = openMic ? open && System.currentTimeMillis() < heardUntil
                : heard && minecraft.currentScreen == null && minecraft.gameSettings.keyBindVoice.isKeyDown();
    }

    /** In singleplayer nobody can hear you, so don't bother recording. */
    private static boolean hasListeners(Minecraft minecraft)
    {
        return minecraft.getIntegratedServer() == null || minecraft.getIntegratedServer().getPlayerList().getCurrentPlayerCount() > 1;
    }

    private static synchronized void start()
    {
        running = true;

        Thread capture = new Thread(new Runnable()
        {
            public void run()
            {
                VoiceClient.captureLoop();
            }
        }, "Voice capture");
        capture.setDaemon(true);
        capture.start();

        Thread playback = new Thread(new Runnable()
        {
            public void run()
            {
                VoiceClient.playbackLoop();
            }
        }, "Voice playback");
        playback.setDaemon(true);
        playback.start();
    }

    public static synchronized void stop()
    {
        running = false;
        talking = false;
        open = false;
        SPEAKERS.clear();
        TargetDataLine line = micLine;

        if (line != null)
        {
            line.stop();
            line.close(); // wakes up the capture thread if it is waiting for audio
        }
    }

    /* ---------------- microphone ---------------- */

    /** "" first (the system default), then every device that can record. */
    public static List<String> getInputDeviceNames()
    {
        List<String> names = new ArrayList<String>();
        names.add("");
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);

        for (Mixer.Info mixerInfo : AudioSystem.getMixerInfo())
        {
            if (AudioSystem.getMixer(mixerInfo).isLineSupported(info) && !names.contains(mixerInfo.getName()))
            {
                names.add(mixerInfo.getName());
            }
        }

        return names;
    }

    public static String nextDevice(String current)
    {
        List<String> names = getInputDeviceNames();
        int index = names.indexOf(current);
        return names.get((index + 1) % names.size());
    }

    public static String deviceLabel(String device)
    {
        if (device == null || device.isEmpty())
        {
            return "Default";
        }

        return device.length() > 20 ? device.substring(0, 20) + "..." : device;
    }

    private static TargetDataLine openMic(String device)
    {
        try
        {
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
            TargetDataLine line = null;

            if (device != null && !device.isEmpty())
            {
                for (Mixer.Info mixerInfo : AudioSystem.getMixerInfo())
                {
                    if (mixerInfo.getName().equals(device) && AudioSystem.getMixer(mixerInfo).isLineSupported(info))
                    {
                        line = (TargetDataLine)AudioSystem.getMixer(mixerInfo).getLine(info);
                        break;
                    }
                }
            }

            if (line == null)
            {
                line = (TargetDataLine)AudioSystem.getLine(info);
            }

            line.open(FORMAT, FRAME_BYTES * 8);
            line.start();
            return line;
        }
        catch (Exception e)
        {
            LOGGER.warn("[Voice] Couldn't open the microphone: " + e.getMessage());
            return null;
        }
    }

    private static void captureLoop()
    {
        byte[] pcm = new byte[FRAME_BYTES];

        while (running)
        {
            String device = mc.gameSettings.voiceDevice;
            TargetDataLine line = openMic(device);

            if (line == null)
            {
                sleep(2000L);
                continue;
            }

            micLine = line;

            try
            {
                // Runs until the game stops voice or you pick a different microphone.
                while (running && device.equals(mc.gameSettings.voiceDevice))
                {
                    int read = line.read(pcm, 0, FRAME_BYTES);

                    if (read < FRAME_BYTES)
                    {
                        break;
                    }

                    if (open && loudness(pcm) > threshold(mc.gameSettings.voiceThreshold))
                    {
                        /* Carries on for half a second so word endings aren't clipped */
                        heardUntil = System.currentTimeMillis() + 500L;
                    }

                    if ((talking || open && System.currentTimeMillis() < heardUntil) && mc.thePlayer != null)
                    {
                        send(pcm);
                    }
                }
            }
            finally
            {
                line.stop();
                line.close();
                micLine = null;
            }
        }
    }

    /* Average sample size below this is background noise; the slider runs from very keen to shouting only */
    private static int threshold(float slider)
    {
        return 50 + (int)(slider * 1950.0F);
    }

    public static boolean isTalking()
    {
        return running && talking;
    }

    private static int loudness(byte[] pcm)
    {
        int total = 0;

        for (int i = 0; i < FRAME_SAMPLES; ++i)
        {
            total += Math.abs((short)((pcm[i * 2] & 255) | (pcm[i * 2 + 1] << 8)));
        }

        return total / FRAME_SAMPLES;
    }

    private static void send(byte[] pcm)
    {
        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer(FRAME_SAMPLES));

        for (int i = 0; i < FRAME_SAMPLES; ++i)
        {
            short sample = (short)((pcm[i * 2] & 255) | (pcm[i * 2 + 1] << 8));
            buffer.writeByte(encodeMuLaw(sample));
        }

        mc.thePlayer.connection.sendPacket(new CPacketCustomPayload(VoiceServer.CHANNEL, buffer));
    }

    /* ---------------- receiving and playing ---------------- */

    /** A voice frame arrived from the server. */
    public static void receive(Minecraft minecraft, PacketBuffer buffer)
    {
        int speakerId = buffer.readVarIntFromBuffer();
        int volume = buffer.readUnsignedByte();
        int walls = buffer.readUnsignedByte();
        byte[] frame = new byte[buffer.readableBytes()];
        buffer.readBytes(frame);

        if (!running || frame.length != FRAME_SAMPLES)
        {
            return;
        }

        Speaker speaker = SPEAKERS.get(Integer.valueOf(speakerId));

        if (speaker == null)
        {
            speaker = new Speaker();
            SPEAKERS.put(Integer.valueOf(speakerId), speaker);
        }

        float gain = ((float)volume / 255.0F) * minecraft.gameSettings.getSoundLevel(SoundCategory.MASTER);
        float alpha = MUFFLE[Math.min(walls, MUFFLE.length - 1)];
        short[] samples = new short[FRAME_SAMPLES];

        for (int i = 0; i < FRAME_SAMPLES; ++i)
        {
            float input = (float)decodeMuLaw(frame[i]);
            speaker.lowPass += alpha * (input - speaker.lowPass); // walls = duller sound
            samples[i] = (short)Math.max(-32768.0F, Math.min(32767.0F, speaker.lowPass * gain));
        }

        speaker.queue.add(samples);

        while (speaker.queue.size() > MAX_QUEUED_FRAMES)
        {
            speaker.queue.poll();
        }

        speaker.lastHeard = System.currentTimeMillis();
    }

    private static void playbackLoop()
    {
        SourceDataLine line = null;
        byte[] out = new byte[FRAME_BYTES];
        int[] mix = new int[FRAME_SAMPLES];
        byte[] silence = new byte[FRAME_BYTES];
        /* Frames of silence still owed after the last voice, enough to fill the whole buffer */
        int tail = 0;

        while (running)
        {
            Arrays.fill(mix, 0);
            boolean any = false;

            for (Speaker speaker : SPEAKERS.values())
            {
                short[] frame = speaker.queue.poll();

                if (frame != null)
                {
                    any = true;

                    for (int i = 0; i < FRAME_SAMPLES; ++i)
                    {
                        mix[i] += frame[i];
                    }
                }
            }

            if (!any)
            {
                /*
                 * A line left to run dry can keep repeating what it last held. So follow the voice with silence,
                 * only once the buffer is nearly empty so short network gaps add no delay, then stop it.
                 */
                if (line != null && tail > 0 && line.available() >= line.getBufferSize() - FRAME_BYTES * 2)
                {
                    line.write(silence, 0, FRAME_BYTES);

                    if (--tail == 0)
                    {
                        line.drain();
                        line.stop();
                        line.flush();
                    }
                }

                sleep(4L);
                continue;
            }

            try
            {
                if (line == null)
                {
                    line = AudioSystem.getSourceDataLine(FORMAT);
                    line.open(FORMAT, FRAME_BYTES * 8);
                    line.start();
                }

                for (int i = 0; i < FRAME_SAMPLES; ++i)
                {
                    int value = Math.max(-32768, Math.min(32767, mix[i]));
                    out[i * 2] = (byte)value;
                    out[i * 2 + 1] = (byte)(value >> 8);
                }

                if (!line.isRunning())
                {
                    line.start();
                }

                tail = 12;
                line.write(out, 0, FRAME_BYTES); // blocks when full, which paces playback
            }
            catch (Exception e)
            {
                LOGGER.warn("[Voice] Playback problem: " + e.getMessage());
                line = null;
                sleep(1000L);
            }
        }

        if (line != null)
        {
            line.stop();
            line.close();
        }
    }

    /* ---------------- HUD ---------------- */

    public static final net.minecraft.util.ResourceLocation MIC_ICON = new net.minecraft.util.ResourceLocation("textures/gui/mic.png");
    private static final net.minecraft.util.ResourceLocation SPEAKER_ICON = new net.minecraft.util.ResourceLocation("textures/gui/speaker.png");

    /** Both the HUD and the nametag need blending on, or the see-through parts of the icons come out black. */
    private static void enableIconTransparency()
    {
        GlStateManager.enableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    /** A mic icon in the bottom-left corner while you are talking. */
    public static void drawHud(Minecraft minecraft, ScaledResolution resolution)
    {
        if (!running || !talking)
        {
            return;
        }

        int size = 27;
        enableIconTransparency();
        minecraft.getTextureManager().bindTexture(MIC_ICON);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.drawScaledCustomSizeModalRect(4, resolution.getScaledHeight() - size - 4, 0.0F, 0.0F, 16, 16, size, size, 16.0F, 16.0F);
        GlStateManager.disableBlend();
    }

    /* ---------------- nametag ---------------- */

    /** True while voice from this entity is coming in. */
    public static boolean isSpeaking(int entityId)
    {
        Speaker speaker = SPEAKERS.get(Integer.valueOf(entityId));
        return running && speaker != null && System.currentTimeMillis() - speaker.lastHeard < 600L;
    }

    /**
     * Draws the speaker icon just before a name. The position and rotation values are the same ones the nametag uses
     * (see EntityRenderer.func_189692_a), so the two stay lined up.
     */
    public static void drawNametagSpeaker(Minecraft minecraft, int nameWidth, float x, float y, float z, int textY, float yaw, float pitch, boolean frontView, boolean sneaking)
    {
        // no floating speaker when the hideNametags game rule is on
        if (net.minecraft.world.OldCombat.hideNametags(minecraft.theWorld))
        {
            return;
        }

        int left = -(nameWidth / 2) - 11;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.glNormal3f(0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-yaw, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate((float)(frontView ? -1 : 1) * pitch, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(-0.025F, -0.025F, 0.025F);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);

        if (!sneaking)
        {
            GlStateManager.disableDepth();
        }

        enableIconTransparency();

        // the same dark backing as the name, extended to sit behind the icon
        GlStateManager.disableTexture2D();
        net.minecraft.client.renderer.Tessellator tessellator = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.VertexBuffer buffer = tessellator.getBuffer();
        buffer.begin(7, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
        buffer.pos((double)left, (double)(textY - 1), 0.0D).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
        buffer.pos((double)left, (double)(textY + 8), 0.0D).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
        buffer.pos((double)(left + 10), (double)(textY + 8), 0.0D).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
        buffer.pos((double)(left + 10), (double)(textY - 1), 0.0D).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
        tessellator.draw();
        GlStateManager.enableTexture2D();

        minecraft.getTextureManager().bindTexture(SPEAKER_ICON);

        // like the name: faint through walls, solid where you can really see it, only faint while sneaking
        GlStateManager.color(1.0F, 1.0F, 1.0F, 0.125F);
        net.minecraft.client.gui.Gui.drawScaledCustomSizeModalRect(left + 1, textY - 1, 0.0F, 0.0F, 16, 16, 9, 9, 16.0F, 16.0F);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);

        if (!sneaking)
        {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            net.minecraft.client.gui.Gui.drawScaledCustomSizeModalRect(left + 1, textY - 1, 0.0F, 0.0F, 16, 16, 9, 9, 16.0F, 16.0F);
        }

        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /* ---------------- audio compression (mu-law) ---------------- */

    private static byte encodeMuLaw(short pcm)
    {
        int sign = (pcm >> 8) & 128;
        int sample = pcm;

        if (sign != 0)
        {
            sample = -sample;
        }

        if (sample > 32635)
        {
            sample = 32635;
        }

        sample += 132;
        int exponent = 7;

        for (int mask = 16384; (sample & mask) == 0 && exponent > 0; mask >>= 1)
        {
            --exponent;
        }

        int mantissa = (sample >> (exponent + 3)) & 15;
        return (byte)(~(sign | (exponent << 4) | mantissa));
    }

    private static short decodeMuLaw(byte value)
    {
        int u = ~value & 255;
        int sign = u & 128;
        int exponent = (u >> 4) & 7;
        int mantissa = u & 15;
        int sample = (((mantissa << 3) + 132) << exponent) - 132;
        return (short)(sign != 0 ? -sample : sample);
    }

    private static void sleep(long millis)
    {
        try
        {
            Thread.sleep(millis);
        }
        catch (InterruptedException e)
        {
            ;
        }
    }
}