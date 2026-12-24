package net.minecraft.util;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.IntBuffer;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import javax.imageio.ImageIO;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.event.ClickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.BufferUtils;

public class ScreenShotHelper
{
    private static final Logger LOGGER = LogManager.getLogger();
    private static final DateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss");

    /** A buffer to hold pixel values returned by OpenGL. */
    private static IntBuffer pixelBuffer;

    /**
     * The built-up array that contains all the pixel values returned by OpenGL.
     */
    private static int[] pixelValues;

    /**
     * Saves a screenshot in the game directory with a time-stamped filename.
     * Returns an ITextComponent indicating the success/failure of the saving.
     */
    public static ITextComponent saveScreenshot(File gameDirectory, int width, int height, Framebuffer buffer)
    {
        return saveScreenshot(gameDirectory, (String)null, width, height, buffer);
    }

    /**
     * Saves a screenshot in the game directory with the given file name (or null to generate a time-stamped name).
     * Returns an ITextComponent indicating the success/failure of the saving.
     */
    public static ITextComponent saveScreenshot(File gameDirectory, String screenshotName, int width, int height, Framebuffer buffer)
    {
        try
        {
            File file1 = new File(gameDirectory, "screenshots");
            file1.mkdir();
            BufferedImage bufferedimage = createScreenshot(width, height, buffer);
            File file2;

            if (screenshotName == null)
            {
                file2 = getTimestampedPNGFileForDirectory(file1);
            }
            else
            {
                file2 = new File(file1, screenshotName);
            }

            writeWithMetadata(bufferedimage, file2);
            copyToClipboard(bufferedimage);
            ITextComponent itextcomponent = new TextComponentString(file2.getName());
            itextcomponent.getStyle().setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, file2.getAbsolutePath()));
            itextcomponent.getStyle().setUnderlined(Boolean.valueOf(true));
            return new TextComponentTranslation("screenshot.success", new Object[] {itextcomponent});
        }
        catch (Exception exception)
        {
            LOGGER.warn((String)"Couldn\'t save screenshot", (Throwable)exception);
            return new TextComponentTranslation("screenshot.failure", new Object[] {exception.getMessage()});
        }
    }

    /** Result of the last camera screenshot, shown by the camera screen */
    public static volatile String statusText;
    public static volatile long statusTime;

    private static void report(final net.minecraft.client.Minecraft mc, String text)
    {
        statusText = text;
        statusTime = System.currentTimeMillis();
        mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(text));
    }

    /** Copies and saves a camera screenshot on a background thread (a big PNG takes a few seconds). */
    public static void saveBigScreenshot(final net.minecraft.client.Minecraft mc, final BufferedImage image)
    {
        final File dir = new File(mc.mcDataDir, "screenshots");
        dir.mkdir();
        final File file = getTimestampedPNGFileForDirectory(dir);
        report(mc, "Saving screenshot " + image.getWidth() + "x" + image.getHeight() + "...");

        try
        {
            file.createNewFile(); // claims the name, so a second quick screenshot gets its own
        }
        catch (java.io.IOException var5)
        {
            LOGGER.warn("Could not create screenshot file", var5);
        }

        new Thread(new Runnable()
        {
            public void run()
            {
                String result;

                try
                {
                    writeWithMetadata(image, file);
                    result = copyToClipboard(image) ? "Saved and copied to clipboard" : "Saved, but couldn't copy to clipboard";
                }
                catch (Throwable var2)
                {
                    LOGGER.warn("Could not save screenshot", var2);
                    result = "Couldn't save screenshot";
                }

                final String text = result;
                mc.addScheduledTask(new Runnable()
                {
                    public void run()
                    {
                        report(mc, text);
                    }
                });
            }
        }, "Screenshot writer").start();
    }

    private static void writeWithMetadata(BufferedImage image, File file) throws java.io.IOException
    {
        java.util.Map<String, String> info = new java.util.LinkedHashMap<String, String>();

        try
        {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            info.put("Software", "Minecraft ReVenture");
            info.put("Screenshot Taken", new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date()));

            if (mc.thePlayer != null && mc.theWorld != null)
            {
                net.minecraft.client.entity.EntityPlayerSP p = mc.thePlayer;
                net.minecraft.world.World w = mc.theWorld;
                long time = w.getWorldTime();
                info.put("Player", p.getName());
                info.put("Coordinates", String.format("%.1f, %.1f, %.1f", new Object[] {Double.valueOf(p.posX), Double.valueOf(p.posY), Double.valueOf(p.posZ)}));
                info.put("Facing", String.format("yaw %.1f, pitch %.1f", new Object[] {Float.valueOf(p.rotationYaw), Float.valueOf(p.rotationPitch)}));
                info.put("Dimension", w.provider.getDimensionType().getName());
                info.put("Biome", w.getBiomeGenForCoords(p.getPosition()).getBiomeName());
                info.put("World Day", String.valueOf(time / 24000L + 1L));
                info.put("Time of Day", String.valueOf(time % 24000L));
                info.put("Weather", w.isThundering() ? "Thunder" : (w.isRaining() ? "Rain" : "Clear"));
                info.put("Game Mode", mc.playerController.getCurrentGameType().getName());
                info.put("Health", String.valueOf(p.getHealth()));
                info.put("Light Level", String.valueOf(w.getLightFromNeighbors(p.getPosition())));

                if (mc.isIntegratedServerRunning() && mc.getIntegratedServer() != null)
                {
                    info.put("Server", "Singleplayer");
                    info.put("World Name", mc.getIntegratedServer().getWorldName());
                    info.put("Seed", String.valueOf(w.getSeed()));
                }
                else if (mc.getCurrentServerData() != null)
                {
                    info.put("Server", mc.getCurrentServerData().serverName + " (" + mc.getCurrentServerData().serverIP + ")");
                }
            }
        }
        catch (Throwable var11)
        {
            // metadata is best effort: never lose the screenshot because of it
        }

        javax.imageio.ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
        javax.imageio.ImageWriteParam param = writer.getDefaultWriteParam();
        javax.imageio.metadata.IIOMetadata meta = writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(image), param);
        javax.imageio.metadata.IIOMetadataNode root = new javax.imageio.metadata.IIOMetadataNode("javax_imageio_png_1.0");
        javax.imageio.metadata.IIOMetadataNode text = new javax.imageio.metadata.IIOMetadataNode("tEXt");

        for (java.util.Map.Entry<String, String> e : info.entrySet())
        {
            javax.imageio.metadata.IIOMetadataNode node = new javax.imageio.metadata.IIOMetadataNode("tEXtEntry");
            node.setAttribute("keyword", e.getKey());
            node.setAttribute("value", e.getValue());
            text.appendChild(node);
        }

        root.appendChild(text);
        meta.mergeTree("javax_imageio_png_1.0", root);
        javax.imageio.stream.ImageOutputStream out = ImageIO.createImageOutputStream(file);

        try
        {
            writer.setOutput(out);
            writer.write(meta, new javax.imageio.IIOImage(image, (java.util.List)null, meta), param);
        }
        finally
        {
            out.close();
            writer.dispose();
        }
    }

    private static boolean copyToClipboard(final BufferedImage image)
    {
        try
        {
            java.awt.datatransfer.Transferable data = new java.awt.datatransfer.Transferable()
            {
                public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors()
                {
                    return new java.awt.datatransfer.DataFlavor[] {java.awt.datatransfer.DataFlavor.imageFlavor};
                }

                public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor flavor)
                {
                    return java.awt.datatransfer.DataFlavor.imageFlavor.equals(flavor);
                }

                public Object getTransferData(java.awt.datatransfer.DataFlavor flavor) throws java.awt.datatransfer.UnsupportedFlavorException
                {
                    if (!this.isDataFlavorSupported(flavor))
                    {
                        throw new java.awt.datatransfer.UnsupportedFlavorException(flavor);
                    }

                    return image;
                }
            };
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(data, null);
            return true;
        }
        catch (Throwable var2)
        {
            // headless or locked clipboard: skip
            return false;
        }
    }

    public static BufferedImage createScreenshot(int width, int height, Framebuffer framebufferIn)
    {
        if (OpenGlHelper.isFramebufferEnabled())
        {
            width = framebufferIn.framebufferTextureWidth;
            height = framebufferIn.framebufferTextureHeight;
        }

        int i = width * height;

        if (pixelBuffer == null || pixelBuffer.capacity() < i)
        {
            pixelBuffer = BufferUtils.createIntBuffer(i);
            pixelValues = new int[i];
        }

        GlStateManager.glPixelStorei(3333, 1);
        GlStateManager.glPixelStorei(3317, 1);
        pixelBuffer.clear();

        if (OpenGlHelper.isFramebufferEnabled())
        {
            GlStateManager.bindTexture(framebufferIn.framebufferTexture);
            GlStateManager.glGetTexImage(3553, 0, 32993, 33639, pixelBuffer);
        }
        else
        {
            GlStateManager.glReadPixels(0, 0, width, height, 32993, 33639, pixelBuffer);
        }

        pixelBuffer.get(pixelValues);
        TextureUtil.processPixelValues(pixelValues, width, height);
        BufferedImage bufferedimage;

        if (OpenGlHelper.isFramebufferEnabled())
        {
            bufferedimage = new BufferedImage(framebufferIn.framebufferWidth, framebufferIn.framebufferHeight, 1);
            int j = framebufferIn.framebufferTextureHeight - framebufferIn.framebufferHeight;

            for (int k = j; k < framebufferIn.framebufferTextureHeight; ++k)
            {
                for (int l = 0; l < framebufferIn.framebufferWidth; ++l)
                {
                    bufferedimage.setRGB(l, k - j, pixelValues[k * framebufferIn.framebufferTextureWidth + l]);
                }
            }
        }
        else
        {
            bufferedimage = new BufferedImage(width, height, 1);
            bufferedimage.setRGB(0, 0, width, height, pixelValues, 0, width);
        }

        return bufferedimage;
    }

    /**
     * Creates a unique PNG file in the given directory named by a timestamp.  Handles cases where the timestamp alone
     * is not enough to create a uniquely named file, though it still might suffer from an unlikely race condition where
     * the filename was unique when this method was called, but another process or thread created a file at the same
     * path immediately after this method returned.
     */
    private static File getTimestampedPNGFileForDirectory(File gameDirectory)
    {
        String s = DATE_FORMAT.format(new Date()).toString();
        int i = 1;

        while (true)
        {
            File file1 = new File(gameDirectory, s + (i == 1 ? "" : "_" + i) + ".png");

            if (!file1.exists())
            {
                return file1;
            }

            ++i;
        }
    }
}
