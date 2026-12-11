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
import net.minecraft.entity.Entity;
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

        talking = want && minecraft.currentScreen == null && minecraft.gameSettings.keyBindVoice.isKeyDown() && hasListeners(minecraft);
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

                    if (talking && mc.thePlayer != null)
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

    /** A small indicator top-left: your mic, and who you can hear. */
    public static void drawHud(Minecraft minecraft, ScaledResolution resolution)
    {
        if (!running)
        {
            return;
        }

        float scale = 3F; // change to 2.0F for double size, etc.
        int baseX = 4;
        int baseY = 4;
        int y = 0;

        GlStateManager.pushMatrix();
        GlStateManager.translate((float)baseX, (float)baseY, 0.0F);
        GlStateManager.scale(scale, scale, 1.0F);

        if (talking)
        {
            minecraft.fontRendererObj.drawStringWithShadow("\u00a7c[MIC] \u00a7fTalking", 0.0F, (float)y, 16777215);
            y += 10;
        }

        long now = System.currentTimeMillis();

        for (Map.Entry<Integer, Speaker> entry : SPEAKERS.entrySet())
        {
            if (now - entry.getValue().lastHeard < 600L && minecraft.theWorld != null)
            {
                Entity entity = minecraft.theWorld.getEntityByID(entry.getKey().intValue());
                String name = entity != null ? entity.getName() : "Someone";
                minecraft.fontRendererObj.drawStringWithShadow("\u00a7a> \u00a7f" + name, 0.0F, (float)y, 16777215);
                y += 10;
            }
        }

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