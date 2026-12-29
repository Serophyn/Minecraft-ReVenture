package net.minecraft.server.network;

import com.google.common.base.Charsets;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.properties.Property;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.util.concurrent.GenericFutureListener;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.PrivateKey;
import java.util.Arrays;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.SecretKey;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.login.INetHandlerLoginServer;
import net.minecraft.network.login.client.CPacketEncryptionResponse;
import net.minecraft.network.login.client.CPacketLoginStart;
import net.minecraft.network.login.server.SPacketDisconnect;
import net.minecraft.network.login.server.SPacketEnableCompression;
import net.minecraft.network.login.server.SPacketEncryptionRequest;
import net.minecraft.network.login.server.SPacketLoginSuccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.CryptManager;
import net.minecraft.util.ITickable;
import net.minecraft.util.OfflineKey;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import org.apache.commons.lang3.Validate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class NetHandlerLoginServer implements INetHandlerLoginServer, ITickable
{
    private static final AtomicInteger AUTHENTICATOR_THREAD_ID = new AtomicInteger(0);
    private static final Logger LOGGER = LogManager.getLogger();
    private static final Random RANDOM = new Random();
    /* Skins looked up for offline mode, kept a while so rejoining doesn't trip Mojang's rate limit */
    private static final ConcurrentHashMap<String, Property> SKINS = new ConcurrentHashMap<String, Property>();
    private static final ConcurrentHashMap<String, Long> SKIN_TIMES = new ConcurrentHashMap<String, Long>();
    private final byte[] verifyToken = new byte[4];
    private final byte[] keyChallenge = new byte[32];
    private final MinecraftServer server;
    public final NetworkManager networkManager;
    private NetHandlerLoginServer.LoginState currentLoginState = NetHandlerLoginServer.LoginState.HELLO;

    /** How long has player been trying to login into the server. */
    private int connectionTimer;
    private GameProfile loginGameProfile;
    private final String serverId = "";
    private SecretKey secretKey;
    private EntityPlayerMP player;

    public NetHandlerLoginServer(MinecraftServer serverIn, NetworkManager networkManagerIn)
    {
        this.server = serverIn;
        this.networkManager = networkManagerIn;
        RANDOM.nextBytes(this.verifyToken);
    }

    /**
     * Like the old updateEntity(), except more generic.
     */
    public void update()
    {
        if (this.currentLoginState == NetHandlerLoginServer.LoginState.READY_TO_ACCEPT)
        {
            this.tryAcceptPlayer();
        }
        else if (this.currentLoginState == NetHandlerLoginServer.LoginState.DELAY_ACCEPT)
        {
            EntityPlayerMP entityplayermp = this.server.getPlayerList().getPlayerByUUID(this.loginGameProfile.getId());

            if (entityplayermp == null)
            {
                this.currentLoginState = NetHandlerLoginServer.LoginState.READY_TO_ACCEPT;
                this.server.getPlayerList().initializeConnectionToPlayer(this.networkManager, this.player);
                this.player = null;
            }
        }

        if (this.connectionTimer++ == 600)
        {
            this.closeConnection("Took too long to log in");
        }
    }

    public void closeConnection(String reason)
    {
        try
        {
            LOGGER.info("Disconnecting {}: {}", new Object[] {this.getConnectionInfo(), reason});
            TextComponentString textcomponentstring = new TextComponentString(reason);
            this.networkManager.sendPacket(new SPacketDisconnect(textcomponentstring));
            this.networkManager.closeChannel(textcomponentstring);
        }
        catch (Exception exception)
        {
            LOGGER.error((String)"Error whilst disconnecting player", (Throwable)exception);
        }
    }

    public void tryAcceptPlayer()
    {
        if (!this.loginGameProfile.isComplete())
        {
            this.loginGameProfile = this.getOfflineProfile(this.loginGameProfile);
        }

        String s = this.server.getPlayerList().allowUserToConnect(this.networkManager.getRemoteAddress(), this.loginGameProfile);

        if (s != null)
        {
            this.closeConnection(s);
        }
        else
        {
            this.currentLoginState = NetHandlerLoginServer.LoginState.ACCEPTED;

            if (this.server.getNetworkCompressionThreshold() >= 0 && !this.networkManager.isLocalChannel())
            {
                this.networkManager.sendPacket(new SPacketEnableCompression(this.server.getNetworkCompressionThreshold()), new ChannelFutureListener()
                {
                    public void operationComplete(ChannelFuture p_operationComplete_1_) throws Exception
                    {
                        NetHandlerLoginServer.this.networkManager.setCompressionThreshold(NetHandlerLoginServer.this.server.getNetworkCompressionThreshold());
                    }
                }, new GenericFutureListener[0]);
            }

            this.networkManager.sendPacket(new SPacketLoginSuccess(this.loginGameProfile));
            EntityPlayerMP entityplayermp = this.server.getPlayerList().getPlayerByUUID(this.loginGameProfile.getId());

            if (entityplayermp != null)
            {
                this.currentLoginState = NetHandlerLoginServer.LoginState.DELAY_ACCEPT;
                this.player = this.server.getPlayerList().createPlayerForUser(this.loginGameProfile);
            }
            else
            {
                this.server.getPlayerList().initializeConnectionToPlayer(this.networkManager, this.server.getPlayerList().createPlayerForUser(this.loginGameProfile));
            }
        }
    }

    /**
     * Invoked when disconnecting, the parameter is a ChatComponent describing the reason for termination
     */
    public void onDisconnect(ITextComponent reason)
    {
        LOGGER.info("{} lost connection: {}", new Object[] {this.getConnectionInfo(), reason.getUnformattedText()});
    }

    public String getConnectionInfo()
    {
        return this.loginGameProfile != null ? this.loginGameProfile + " (" + this.networkManager.getRemoteAddress() + ")" : String.valueOf(this.networkManager.getRemoteAddress());
    }

    public void processLoginStart(CPacketLoginStart packetIn)
    {
        Validate.validState(this.currentLoginState == NetHandlerLoginServer.LoginState.HELLO, "Unexpected hello packet", new Object[0]);
        this.loginGameProfile = packetIn.getProfile();

        if (this.server.isServerInOnlineMode() && !this.networkManager.isLocalChannel())
        {
            this.currentLoginState = NetHandlerLoginServer.LoginState.KEY;
            this.networkManager.sendPacket(new SPacketEncryptionRequest("", this.server.getKeyPair().getPublic(), this.verifyToken));
        }
        else if (this.networkManager.isLocalChannel())
        {
            this.currentLoginState = NetHandlerLoginServer.LoginState.READY_TO_ACCEPT;
        }
        else
        {
            /* Offline mode: make the player prove the name is theirs before going any further */
            this.currentLoginState = NetHandlerLoginServer.LoginState.KEY;
            RANDOM.nextBytes(this.keyChallenge);
            this.networkManager.sendPacket(new SPacketEncryptionRequest(OfflineKey.REQUEST, this.server.getKeyPair().getPublic(), this.keyChallenge));
        }
    }

    private void checkIdentity(CPacketEncryptionResponse packetIn)
    {
        String name = this.loginGameProfile.getName();

        if (!name.matches("[A-Za-z0-9_]{1,16}"))
        {
            this.closeConnection("Usernames can only use letters, numbers and _ (16 at most)");
            return;
        }

        if (!OfflineKey.verify(packetIn.getRawKey(), packetIn.getRawToken(), this.server.getKeyPair().getPublic(), this.keyChallenge))
        {
            this.closeConnection("Couldn\'t check your identity. Make sure your ReVenture is up to date.");
            return;
        }

        try
        {
            if (!OfflineKey.claim(new File("offline_keys.properties"), name, packetIn.getRawKey()))
            {
                LOGGER.warn("Refused {} from {}: that name belongs to a different key", new Object[] {name, this.networkManager.getRemoteAddress()});
                this.closeConnection("That name belongs to someone else. If it is yours, ask the server owner to reset it.");
                return;
            }
        }
        catch (IOException e)
        {
            LOGGER.error("Couldn\'t use offline_keys.properties", e);
            this.closeConnection("The server couldn\'t check your name. Tell the owner to look at the console.");
            return;
        }

        this.lookUpSkin();
    }

    private void lookUpSkin()
    {
        this.currentLoginState = NetHandlerLoginServer.LoginState.AUTHENTICATING;
        (new Thread("Skin lookup #" + AUTHENTICATOR_THREAD_ID.incrementAndGet())
        {
            public void run()
            {
                GameProfile profile = NetHandlerLoginServer.this.getOfflineProfile(NetHandlerLoginServer.this.loginGameProfile);
                NetHandlerLoginServer.addSkin(profile);
                LOGGER.info("UUID of player {} is {}", new Object[] {profile.getName(), profile.getId()});
                NetHandlerLoginServer.this.loginGameProfile = profile;
                NetHandlerLoginServer.this.currentLoginState = NetHandlerLoginServer.LoginState.READY_TO_ACCEPT;
            }
        }).start();
    }

    /** Gives an offline profile the skin of the Minecraft account with the same name, if there is one. */
    private static void addSkin(GameProfile profile)
    {
        String name = profile.getName();

        if (!name.matches("[A-Za-z0-9_]{1,16}"))
        {
            return;
        }

        String key = name.toLowerCase(java.util.Locale.ROOT);
        Long fetched = SKIN_TIMES.get(key);
        Property skin = SKINS.get(key);

        if (skin == null || fetched == null || System.currentTimeMillis() - fetched.longValue() > 600000L)
        {
            try
            {
                JsonObject account = getJson("https://api.mojang.com/users/profiles/minecraft/" + name);

                if (account != null)
                {
                    JsonObject session = getJson("https://sessionserver.mojang.com/session/minecraft/profile/" + account.get("id").getAsString() + "?unsigned=false");

                    if (session != null)
                    {
                        for (JsonElement element : session.getAsJsonArray("properties"))
                        {
                            JsonObject property = element.getAsJsonObject();

                            if ("textures".equals(property.get("name").getAsString()))
                            {
                                skin = new Property("textures", property.get("value").getAsString(), property.has("signature") ? property.get("signature").getAsString() : null);
                                SKINS.put(key, skin);
                                SKIN_TIMES.put(key, Long.valueOf(System.currentTimeMillis()));
                            }
                        }
                    }
                }
            }
            catch (Exception e)
            {
                LOGGER.warn("Couldn\'t fetch the skin for {}: {}", new Object[] {name, e.toString()});
            }
        }

        if (skin != null)
        {
            profile.getProperties().put("textures", skin);
        }
    }

    /** Null when Mojang has nothing for the request. */
    private static JsonObject getJson(String address) throws java.io.IOException
    {
        HttpURLConnection connection = (HttpURLConnection)(new URL(address)).openConnection();
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(4000);

        if (connection.getResponseCode() != 200)
        {
            return null;
        }

        Reader reader = new InputStreamReader(connection.getInputStream(), "UTF-8");

        try
        {
            return (new JsonParser()).parse(reader).getAsJsonObject();
        }
        finally
        {
            reader.close();
        }
    }

    public void processEncryptionResponse(CPacketEncryptionResponse packetIn)
    {
        Validate.validState(this.currentLoginState == NetHandlerLoginServer.LoginState.KEY, "Unexpected key packet", new Object[0]);

        if (!this.server.isServerInOnlineMode())
        {
            this.checkIdentity(packetIn);
            return;
        }

        PrivateKey privatekey = this.server.getKeyPair().getPrivate();

        if (!Arrays.equals(this.verifyToken, packetIn.getVerifyToken(privatekey)))
        {
            throw new IllegalStateException("Invalid nonce!");
        }
        else
        {
            this.secretKey = packetIn.getSecretKey(privatekey);
            this.currentLoginState = NetHandlerLoginServer.LoginState.AUTHENTICATING;
            this.networkManager.enableEncryption(this.secretKey);
            (new Thread("User Authenticator #" + AUTHENTICATOR_THREAD_ID.incrementAndGet())
            {
                public void run()
                {
                    GameProfile gameprofile = NetHandlerLoginServer.this.loginGameProfile;

                    try
                    {
                        String s = (new BigInteger(CryptManager.getServerIdHash("", NetHandlerLoginServer.this.server.getKeyPair().getPublic(), NetHandlerLoginServer.this.secretKey))).toString(16);
                        NetHandlerLoginServer.this.loginGameProfile = NetHandlerLoginServer.this.server.getMinecraftSessionService().hasJoinedServer(new GameProfile((UUID)null, gameprofile.getName()), s);

                        if (NetHandlerLoginServer.this.loginGameProfile != null)
                        {
                            NetHandlerLoginServer.LOGGER.info("UUID of player {} is {}", new Object[] {NetHandlerLoginServer.this.loginGameProfile.getName(), NetHandlerLoginServer.this.loginGameProfile.getId()});
                            NetHandlerLoginServer.this.currentLoginState = NetHandlerLoginServer.LoginState.READY_TO_ACCEPT;
                        }
                        else if (NetHandlerLoginServer.this.server.isSinglePlayer())
                        {
                            NetHandlerLoginServer.LOGGER.warn("Failed to verify username but will let them in anyway!");
                            NetHandlerLoginServer.this.loginGameProfile = NetHandlerLoginServer.this.getOfflineProfile(gameprofile);
                            NetHandlerLoginServer.this.currentLoginState = NetHandlerLoginServer.LoginState.READY_TO_ACCEPT;
                        }
                        else
                        {
                            NetHandlerLoginServer.this.closeConnection("Failed to verify username!");
                            NetHandlerLoginServer.LOGGER.error("Username \'{}\' tried to join with an invalid session", new Object[] {gameprofile.getName()});
                        }
                    }
                    catch (AuthenticationUnavailableException var3)
                    {
                        if (NetHandlerLoginServer.this.server.isSinglePlayer())
                        {
                            NetHandlerLoginServer.LOGGER.warn("Authentication servers are down but will let them in anyway!");
                            NetHandlerLoginServer.this.loginGameProfile = NetHandlerLoginServer.this.getOfflineProfile(gameprofile);
                            NetHandlerLoginServer.this.currentLoginState = NetHandlerLoginServer.LoginState.READY_TO_ACCEPT;
                        }
                        else
                        {
                            NetHandlerLoginServer.this.closeConnection("Authentication servers are down. Please try again later, sorry!");
                            NetHandlerLoginServer.LOGGER.error("Couldn\'t verify username because servers are unavailable");
                        }
                    }
                }
            }).start();
        }
    }

    protected GameProfile getOfflineProfile(GameProfile original)
    {
        UUID uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + original.getName()).getBytes(Charsets.UTF_8));
        return new GameProfile(uuid, original.getName());
    }

    static enum LoginState
    {
        HELLO,
        KEY,
        AUTHENTICATING,
        READY_TO_ACCEPT,
        DELAY_ACCEPT,
        ACCEPTED;
    }
}
