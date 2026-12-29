package net.minecraft.client.discord;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Session;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class DiscordPresence
{
    private static final Logger LOGGER = LogManager.getLogger();

    /** Head image service (Discord fetches this). Looked up by name, so it works on offline-mode servers too. */
    private static final String HEAD_BY_NAME = "https://mc-heads.net/avatar/%s/128";

    private static final long START_TIME = System.currentTimeMillis() / 1000L;

    private static volatile String clientId = "";
    private static volatile boolean running;
    private static volatile boolean reconnect;
    private static volatile boolean announce;
    private static Thread worker;
    private static int tickCounter;
    private static boolean wasInWorld;

    // Written by the game thread, read by the worker thread.
    private static volatile String details = "Starting up";
    private static volatile String state = "";
    private static volatile String largeImage = "";
    private static volatile String largeText = "";
    private static volatile boolean dirty = true;

    /* ------------------------- game side ------------------------- */

    /** Called once at startup with the ID saved in options.txt. */
    public static void start(String applicationId)
    {
        clientId = applicationId == null ? "" : applicationId.trim();

        if (clientId.isEmpty())
        {
            LOGGER.info("[Discord] No application ID set.");
            return;
        }

        startWorker();
    }

    /** switches to a new application ID right away. */
    public static void restart(String applicationId)
    {
        clientId = applicationId.trim();
        announce = true;
        tickCounter = 0;
        dirty = true;

        if (worker != null && worker.isAlive())
        {
            reconnect = true; // the worker drops the old connection and reconnects with the new ID
        }
        else
        {
            startWorker();
        }
    }

    private static void startWorker()
    {
        if (!System.getProperty("os.name").toLowerCase().contains("win"))
        {
            LOGGER.info("[Discord] Rich Presence is Windows-only for now, skipping.");
            return;
        }

        running = true;
        worker = new Thread(new Runnable()
        {
            public void run()
            {
                DiscordPresence.workerLoop();
            }
        }, "Discord RPC");
        worker.setDaemon(true);
        worker.start();
    }

    public static void stop()
    {
        running = false;

        if (worker != null)
        {
            worker.interrupt();
        }
    }

    /** Called every game tick. Re-reads the game state every 5 seconds. */
    public static void tick(Minecraft mc, Session session)
    {
        boolean inWorld = mc.theWorld != null && mc.thePlayer != null;

        /* every 5 seconds, and straight away on joining or leaving a world */
        if (!running || tickCounter++ % 100 != 0 && inWorld == wasInWorld)
        {
            return;
        }

        wasInWorld = inWorld;
        String name = session.getUsername();
        String image = String.format(HEAD_BY_NAME, name);

        String newDetails;
        String newState;

        if (!inWorld)
        {
            newDetails = "In the main menu";
            newState = "";
        }
        else
        {
            BlockPos pos = mc.thePlayer.getPosition();
            newDetails = (mc.isSingleplayer() ? "In " : "On a server, in ") + dimensionName(mc.thePlayer.dimension);
            newState = "Biome: " + mc.theWorld.getBiomeGenForCoords(pos).getBiomeName();
        }

        if (!newDetails.equals(details) || !newState.equals(state) || !image.equals(largeImage) || !name.equals(largeText))
        {
            details = newDetails;
            state = newState;
            largeImage = image;
            largeText = name;
            dirty = true;
        }
    }

    private static String dimensionName(int dimension)
    {
        switch (dimension)
        {
            case 0:  return "the Overworld";
            case -1: return "the Nether";
            case 1:  return "the End";
            default: return "dimension " + dimension;
        }
    }

    /** Prints to the chat from the worker thread (runs on the game thread). */
    private static void chat(final String text)
    {
        final Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(new Runnable()
        {
            public void run()
            {
                mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(text));
            }
        });
    }

    /* ------------------------- worker thread ------------------------- */

    /** Sleeps, but wakes up early if a new application ID arrives or the game is closing. */
    private static void pause(long millis) throws InterruptedException
    {
        long end = System.currentTimeMillis() + millis;

        while (running && !reconnect && System.currentTimeMillis() < end)
        {
            Thread.sleep(250L);
        }
    }

    private static void workerLoop()
    {
        boolean warnedMissing = false;

        while (running)
        {
            RandomAccessFile pipe = null;
            reconnect = false;

            try
            {
                pipe = connect();

                if (pipe == null)
                {
                    if (announce && !warnedMissing)
                    {
                        warnedMissing = true;
                        chat(TextFormatting.YELLOW + "Couldn't find Discord. Start Discord and it will connect automatically.");
                    }

                    pause(15000L);
                    continue;
                }

                JsonObject handshake = new JsonObject();
                handshake.addProperty("v", 1);
                handshake.addProperty("client_id", clientId);

                try
                {
                    writeFrame(pipe, 0, handshake.toString().getBytes(StandardCharsets.UTF_8));
                    readResponse(pipe);
                }
                catch (IOException e)
                {
                    if (announce)
                    {
                        announce = false;
                        chat(TextFormatting.RED + "Discord rejected that application ID. Check it at discord.com/developers/applications.");
                    }

                    throw e;
                }

                LOGGER.info("[Discord] Rich Presence connected.");

                if (announce)
                {
                    announce = false;
                    chat(TextFormatting.GREEN + "Discord Rich Presence connected.");
                }

                dirty = true;
                long lastSend = 0L;

                while (running && !reconnect)
                {
                    // Discord allows about 5 updates per 20 seconds, so wait at least 5 seconds between sends.
                    long since = System.currentTimeMillis() - lastSend;

                    /* sent again now and then, in case Discord dropped one */
                    if (dirty && since >= 5000L || since >= 30000L)
                    {
                        dirty = false;
                        sendActivity(pipe);
                        lastSend = System.currentTimeMillis();
                    }

                    Thread.sleep(500L);
                }
            }
            catch (InterruptedException e)
            {
                break;
            }
            catch (Exception e)
            {
                LOGGER.info("[Discord] Connection lost, retrying: " + e.getMessage());
            }
            finally
            {
                if (pipe != null)
                {
                    try
                    {
                        pipe.close();
                    }
                    catch (IOException e)
                    {
                        ;
                    }
                }
            }

            if (reconnect)
            {
                continue; // new application ID: reconnect immediately
            }

            try
            {
                pause(5000L);
            }
            catch (InterruptedException e)
            {
                break;
            }
        }
    }

    private static RandomAccessFile connect()
    {
        for (int i = 0; i < 10; ++i)
        {
            try
            {
                return new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
            }
            catch (IOException e)
            {
                ;
            }
        }

        return null;
    }

    private static void sendActivity(RandomAccessFile pipe) throws IOException
    {
        JsonObject activity = new JsonObject();
        activity.addProperty("details", details);

        if (!state.isEmpty())
        {
            activity.addProperty("state", state);
        }

        JsonObject timestamps = new JsonObject();
        timestamps.addProperty("start", START_TIME);
        activity.add("timestamps", timestamps);

        if (!largeImage.isEmpty())
        {
            JsonObject assets = new JsonObject();
            assets.addProperty("large_image", largeImage);
            assets.addProperty("large_text", largeText);
            activity.add("assets", assets);
        }

        JsonObject args = new JsonObject();
        args.addProperty("pid", getPid());
        args.add("activity", activity);

        JsonObject command = new JsonObject();
        command.addProperty("cmd", "SET_ACTIVITY");
        command.add("args", args);
        command.addProperty("nonce", UUID.randomUUID().toString());

        writeFrame(pipe, 1, command.toString().getBytes(StandardCharsets.UTF_8));
        readResponse(pipe);
    }

    private static int getPid()
    {
        try
        {
            String name = ManagementFactory.getRuntimeMXBean().getName(); // "1234@HOSTNAME"
            return Integer.parseInt(name.substring(0, name.indexOf('@')));
        }
        catch (Exception e)
        {
            return 0;
        }
    }

    /** Discord frames are: opcode (int, little-endian), length (int, little-endian), then JSON. */
    private static void writeFrame(RandomAccessFile pipe, int opcode, byte[] payload) throws IOException
    {
        ByteBuffer buffer = ByteBuffer.allocate(8 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(opcode).putInt(payload.length).put(payload);
        pipe.write(buffer.array());
    }

    private static void readResponse(RandomAccessFile pipe) throws IOException
    {
        while (true)
        {
            int opcode = Integer.reverseBytes(pipe.readInt());
            int length = Integer.reverseBytes(pipe.readInt());
            byte[] data = new byte[length];
            pipe.readFully(data);

            if (opcode == 3) // ping: answer with a pong
            {
                writeFrame(pipe, 4, data);
                continue;
            }

            if (opcode == 2)
            {
                throw new IOException("Discord closed the connection");
            }

            String reply = new String(data, StandardCharsets.UTF_8);

            if (reply.contains("\"evt\":\"ERROR\""))
            {
                LOGGER.warn("[Discord] Discord refused an update: {}", new Object[] {reply});
            }

            return;
        }
    }
}