package net.minecraft.server.dedicated;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.util.Base64;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Links server chat with one Discord channel through a bot. Messages are sent and fetched with Discord's web API
 * on background threads, so a slow connection never stalls the game. Set up in discord.properties.
 */
public class DiscordBridge
{
    private static final Logger LOGGER = LogManager.getLogger();
    private static final String API = "https://discord.com/api/v10/channels/";
    private static final int POLL_MILLIS = 2500;
    private static volatile DiscordBridge instance;

    private final DedicatedServer server;
    private final String token;
    private final String channel;
    private final LinkedBlockingQueue<String[]> outgoing = new LinkedBlockingQueue<String[]>(500);
    /* id/token of the webhook used for custom names and pictures; null falls back to plain bot messages */
    private String webhook;
    private volatile boolean running = true;
    private Thread sender;
    private Thread receiver;

    private DiscordBridge(DedicatedServer server, String token, String channel)
    {
        this.server = server;
        this.token = token;
        this.channel = channel;
    }

    public static void start(DedicatedServer server)
    {
        File file = new File("discord.properties");
        Properties settings = new Properties();

        try
        {
            if (!file.exists())
            {
                settings.setProperty("bot-token", "");
                settings.setProperty("channel-id", "");
                OutputStream out = new FileOutputStream(file);

                try
                {
                    settings.store(out, "Discord bridge. Fill in both to turn it on. Keep the token secret.");
                }
                finally
                {
                    out.close();
                }
            }

            InputStream in = new FileInputStream(file);

            try
            {
                settings.load(in);
            }
            finally
            {
                in.close();
            }
        }
        catch (IOException e)
        {
            LOGGER.warn("Couldn\'t read discord.properties: {}", new Object[] {e.toString()});
            return;
        }

        String token = settings.getProperty("bot-token", "").trim();
        String channel = settings.getProperty("channel-id", "").trim();

        if (token.isEmpty() || !channel.matches("[0-9]+"))
        {
            LOGGER.info("Discord bridge is off: set bot-token and channel-id in discord.properties");
            return;
        }

        final DiscordBridge bridge = new DiscordBridge(server, token, channel);
        bridge.sender = new Thread("Discord sender")
        {
            public void run()
            {
                bridge.sendLoop();
            }
        };
        bridge.receiver = new Thread("Discord receiver")
        {
            public void run()
            {
                bridge.receiveLoop();
            }
        };
        bridge.sender.setDaemon(true);
        bridge.receiver.setDaemon(true);
        instance = bridge;
        bridge.sender.start();
        bridge.receiver.start();
        send("**Server started**");
    }

    /** Queues a server line (joins, deaths and so on). Does nothing when the bridge is off. */
    public static void send(String line)
    {
        queue(null, line);
    }

    /** Takes anything broadcast to the server chat. Player chat keeps the player's name and head. */
    public static void relay(ITextComponent component)
    {
        if (component instanceof TextComponentTranslation)
        {
            TextComponentTranslation translation = (TextComponentTranslation)component;
            Object[] args = translation.getFormatArgs();

            if ("chat.type.text".equals(translation.getKey()) && args.length == 2)
            {
                String name = args[0] instanceof ITextComponent ? ((ITextComponent)args[0]).getUnformattedText() : String.valueOf(args[0]);
                String text = args[1] instanceof ITextComponent ? ((ITextComponent)args[1]).getUnformattedText() : String.valueOf(args[1]);
                queue(name, text);
                return;
            }
        }

        queue(null, component.getUnformattedText());
    }

    private static void queue(String player, String line)
    {
        DiscordBridge bridge = instance;

        if (bridge != null)
        {
            String name = player == null ? null : player.replaceAll("\u00a7.", "");
            bridge.outgoing.offer(new String[] {name, line.replaceAll("\u00a7.", "")});
        }
    }

    private String serverName()
    {
        String name = String.valueOf(this.server.getMOTD()).replaceAll("\u00a7.", "").replace('\n', ' ').trim();
        return name.isEmpty() ? "ReVenture" : name.length() > 80 ? name.substring(0, 80) : name;
    }

    /** Makes a fresh webhook each start, so a changed server-icon.png is picked up. */
    private void setUpWebhook()
    {
        try
        {
            HttpURLConnection list = this.open(API + this.channel + "/webhooks");

            if (list.getResponseCode() != 200)
            {
                LOGGER.warn("Give the bot Manage Webhooks to show player names and heads on Discord");
                return;
            }

            for (JsonElement element : read(list).getAsJsonArray())
            {
                JsonObject existing = element.getAsJsonObject();

                if ("ReVenture".equals(existing.get("name").getAsString()) && existing.has("token"))
                {
                    HttpURLConnection delete = this.open("https://discord.com/api/v10/webhooks/" + existing.get("id").getAsString());
                    delete.setRequestMethod("DELETE");
                    delete.getResponseCode();
                }
            }

            JsonObject body = new JsonObject();
            body.addProperty("name", "ReVenture");
            File icon = new File("server-icon.png");

            if (icon.isFile())
            {
                body.addProperty("avatar", "data:image/png;base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(icon.toPath())));
            }

            HttpURLConnection create = this.open(API + this.channel + "/webhooks");
            write(create, body);

            if (create.getResponseCode() < 300)
            {
                JsonObject made = read(create).getAsJsonObject();
                this.webhook = made.get("id").getAsString() + "/" + made.get("token").getAsString();
            }
            else
            {
                LOGGER.warn("Couldn\'t create a webhook (HTTP {})", new Object[] {Integer.valueOf(create.getResponseCode())});
            }
        }
        catch (Exception e)
        {
            LOGGER.warn("Couldn\'t set up the webhook: {}", new Object[] {e.toString()});
        }
    }

    private static void write(HttpURLConnection connection, JsonObject body) throws IOException
    {
        connection.setRequestMethod("POST");
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setDoOutput(true);
        OutputStream out = connection.getOutputStream();
        out.write(body.toString().getBytes("UTF-8"));
        out.close();
    }

    private static JsonElement read(HttpURLConnection connection) throws IOException
    {
        Reader reader = new InputStreamReader(connection.getInputStream(), "UTF-8");

        try
        {
            return (new JsonParser()).parse(reader);
        }
        finally
        {
            reader.close();
        }
    }

    public static void stop()
    {
        DiscordBridge bridge = instance;

        if (bridge == null)
        {
            return;
        }

        send("**Server stopped**");
        bridge.running = false;
        instance = null;
        bridge.receiver.interrupt();

        try
        {
            bridge.sender.join(5000L);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
    }

    private void sendLoop()
    {
        this.setUpWebhook();
        String[] waiting = null;

        while (this.running || waiting != null || !this.outgoing.isEmpty())
        {
            try
            {
                String[] first = waiting != null ? waiting : this.outgoing.poll(500L, TimeUnit.MILLISECONDS);
                waiting = null;

                if (first == null)
                {
                    continue;
                }

                String player = first[0];
                StringBuilder batch = new StringBuilder(first[1].length() > 1900 ? first[1].substring(0, 1900) : first[1]);

                /* Lines that piled up from the same speaker go out as one message */
                String[] next;

                while ((next = this.outgoing.peek()) != null && (player == null ? next[0] == null : player.equals(next[0])) && batch.length() + next[1].length() < 1900)
                {
                    batch.append('\n').append(this.outgoing.poll()[1]);
                }

                JsonObject body = new JsonObject();
                String text = batch.toString();

                if (this.webhook != null)
                {
                    /* Server lines go out under the server's name from server.properties */
                    String name = player != null ? player : this.serverName();
                    /* Discord rejects these two words in webhook names */
                    body.addProperty("username", name.replaceAll("(?i)discord", "d1scord").replaceAll("(?i)clyde", "c1yde"));

                    if (player != null)
                    {
                        body.addProperty("avatar_url", "https://mc-heads.net/head/" + URLEncoder.encode(player, "UTF-8") + "/128");
                    }
                }
                else if (player != null)
                {
                    text = "<" + player + "> " + text;
                }

                body.addProperty("content", text);
                JsonObject mentions = new JsonObject();
                mentions.add("parse", new JsonArray()); // players can't ping @everyone or anyone else
                body.add("allowed_mentions", mentions);
                HttpURLConnection connection = this.open(this.webhook != null ? "https://discord.com/api/v10/webhooks/" + this.webhook : API + this.channel + "/messages");
                write(connection, body);
                int code = connection.getResponseCode();

                if (code == 429)
                {
                    waiting = new String[] {player, batch.toString()};
                    Thread.sleep(5000L);
                }
                else if (code >= 300)
                {
                    LOGGER.warn("Discord refused a message (HTTP {}). Check the token, channel id and bot permissions.", new Object[] {Integer.valueOf(code)});
                }

                Thread.sleep(1000L);
            }
            catch (InterruptedException e)
            {
                return;
            }
            catch (Exception e)
            {
                LOGGER.warn("Couldn\'t send to Discord: {}", new Object[] {e.toString()});
            }
        }
    }

    private void receiveLoop()
    {
        String last = null;

        while (this.running)
        {
            int wait = POLL_MILLIS;

            try
            {
                /* The first request only notes where the channel is up to, so old messages aren't replayed */
                String query = last == null ? "?limit=1" : "?limit=50&after=" + last;
                HttpURLConnection connection = this.open(API + this.channel + "/messages" + query);
                int code = connection.getResponseCode();

                if (code == 200)
                {
                    Reader reader = new InputStreamReader(connection.getInputStream(), "UTF-8");
                    JsonArray messages;

                    try
                    {
                        messages = (new JsonParser()).parse(reader).getAsJsonArray();
                    }
                    finally
                    {
                        reader.close();
                    }

                    boolean first = last == null;

                    if (first && messages.size() == 0)
                    {
                        last = "0";
                    }

                    /* Discord lists newest first */
                    for (int i = messages.size() - 1; i >= 0; --i)
                    {
                        JsonObject message = messages.get(i).getAsJsonObject();
                        last = message.get("id").getAsString();

                        if (!first)
                        {
                            this.receive(message);
                        }
                    }
                }
                else
                {
                    LOGGER.warn("Couldn\'t read the Discord channel (HTTP {})", new Object[] {Integer.valueOf(code)});
                    wait = 15000;
                }
            }
            catch (Exception e)
            {
                LOGGER.warn("Couldn\'t read from Discord: {}", new Object[] {e.toString()});
                wait = 15000;
            }

            try
            {
                Thread.sleep((long)wait);
            }
            catch (InterruptedException e)
            {
                return;
            }
        }
    }

    private void receive(JsonObject message)
    {
        JsonObject author = message.getAsJsonObject("author");

        if (author.has("bot") && author.get("bot").getAsBoolean())
        {
            return;
        }

        final String name = (author.has("global_name") && !author.get("global_name").isJsonNull() ? author.get("global_name") : author.get("username")).getAsString().replaceAll("\u00a7", "");
        String text = message.get("content").getAsString().replaceAll("\u00a7", "").replace('\n', ' ').trim();

        if (text.isEmpty())
        {
            return;
        }

        final String line = text.length() > 256 ? text.substring(0, 256) + "..." : text;
        this.server.addScheduledTask(new Runnable()
        {
            public void run()
            {
                if (line.equalsIgnoreCase("!list"))
                {
                    Set<String> names = new HashSet<String>();

                    for (EntityPlayerMP player : DiscordBridge.this.server.getPlayerList().getPlayerList())
                    {
                        names.add(player.getName());
                    }

                    send(names.isEmpty() ? "Nobody is online" : names.size() + " online: " + names.toString().replaceAll("[\\[\\]]", ""));
                    return;
                }

                String shown = "[Discord] <" + name + "> " + line;
                LOGGER.info(shown);

                for (EntityPlayerMP player : DiscordBridge.this.server.getPlayerList().getPlayerList())
                {
                    player.addChatMessage(new TextComponentString(shown));
                }
            }
        });
    }

    private HttpURLConnection open(String address) throws IOException
    {
        HttpURLConnection connection = (HttpURLConnection)(new URL(address)).openConnection();
        connection.setRequestProperty("Authorization", "Bot " + this.token);
        connection.setRequestProperty("User-Agent", "DiscordBot (https://example.invalid/reventure, 1.0)");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        return connection;
    }
}
