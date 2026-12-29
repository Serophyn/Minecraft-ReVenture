package net.minecraft.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Locale;
import java.util.Properties;

/**
 * Protects usernames on offline-mode servers. Each PC makes its own key pair; the server remembers which public
 * key first joined under a name and afterwards only lets that key use it. The private key never leaves the PC.
 */
public final class OfflineKey
{
    /** Sent in place of the server id to ask the client to prove who it is. */
    public static final String REQUEST = "RVKEY";

    private OfflineKey()
    {
    }

    /** The client's key pair, made the first time it is needed. Kept outside the game folder so it isn't shared with it. */
    public static synchronized KeyPair identity() throws IOException, GeneralSecurityException
    {
        File folder = new File(System.getProperty("user.home"), ".reventure");
        File file = new File(folder, "identity.key");

        if (file.isFile())
        {
            Properties stored = load(file);
            KeyFactory factory = KeyFactory.getInstance("RSA");
            PublicKey open = factory.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(stored.getProperty("public", ""))));
            PrivateKey secret = factory.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(stored.getProperty("private", ""))));
            return new KeyPair(open, secret);
        }

        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        Properties stored = new Properties();
        stored.setProperty("public", Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
        stored.setProperty("private", Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()));
        folder.mkdirs();
        save(file, stored, "Your ReVenture identity. Never send this file to anyone. Copy it to a new PC to keep your name.");
        return pair;
    }

    public static byte[] sign(PrivateKey key, PublicKey server, byte[] challenge) throws GeneralSecurityException
    {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(key);
        signature.update(server.getEncoded());
        signature.update(challenge);
        return signature.sign();
    }

    /** True when the answer was signed by the owner of this public key, for this server and this challenge. */
    public static boolean verify(byte[] publicKey, byte[] answer, PublicKey server, byte[] challenge)
    {
        try
        {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(publicKey)));
            signature.update(server.getEncoded());
            signature.update(challenge);
            return signature.verify(answer);
        }
        catch (GeneralSecurityException e)
        {
            return false;
        }
    }

    /**
     * Server side. A name nobody has used yet is given to this key. Returns false when the name belongs to another
     * key. The file is read every time, so deleting a line frees that name without a restart.
     */
    public static synchronized boolean claim(File file, String name, byte[] publicKey) throws IOException
    {
        Properties names = file.exists() ? load(file) : new Properties();
        String key = name.toLowerCase(Locale.ROOT);
        String offered = Base64.getEncoder().encodeToString(publicKey);
        String owner = names.getProperty(key);

        if (owner != null)
        {
            return owner.equals(offered);
        }

        names.setProperty(key, offered);
        save(file, names, "Which key owns each name. Delete a player's line if they lose their key or change PC.");
        return true;
    }

    private static Properties load(File file) throws IOException
    {
        Properties properties = new Properties();
        InputStream in = new FileInputStream(file);

        try
        {
            properties.load(in);
        }
        finally
        {
            in.close();
        }

        return properties;
    }

    private static void save(File file, Properties properties, String comment) throws IOException
    {
        File temp = new File(file.getAbsolutePath() + ".tmp");
        OutputStream out = new FileOutputStream(temp);

        try
        {
            properties.store(out, comment);
        }
        finally
        {
            out.close();
        }

        java.nio.file.Files.move(temp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
}
