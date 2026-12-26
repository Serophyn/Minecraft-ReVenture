package net.minecraft.client.gui;

import java.io.IOException;
import java.util.Random;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.IntCache;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** A biome map of the seed being typed on the create world screen. */
public class GuiSeedPreview extends GuiScreen
{
    private static final int PIXELS = 128;
    private static final int[] SPANS = {1024, 2048, 4096, 8192, 16384, 32768};
    private final GuiCreateWorld parent;
    private final WorldType type;
    private final String settings;
    private final int preset;
    private final int[] biomes = new int[PIXELS * PIXELS];
    private GuiTextField seedField;
    /* Block coordinates at the middle of the map */
    private int centerX;
    private int centerZ;
    private boolean dragging;
    private int dragX;
    private int dragY;
    private DynamicTexture texture;
    /* Finished 128x128 cell pieces of the map, kept so moving and zooming reuse them */
    private java.util.Map<Long, byte[]> tiles = new java.util.concurrent.ConcurrentHashMap<Long, byte[]>();
    private final java.util.Set<Long> queued = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Long, Boolean>());
    private java.util.concurrent.ExecutorService worker;
    private GenLayer layer;
    private ResourceLocation location;
    private String seed;
    private int zoom = 1;
    private int delay = 1;

    public GuiSeedPreview(GuiCreateWorld parent, String seed, WorldType type, String settings, int preset)
    {
        this.parent = parent;
        this.seed = seed;
        this.type = type;
        this.settings = settings;
        this.preset = preset;
    }

    public void initGui()
    {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();
        this.seedField = new GuiTextField(0, this.fontRendererObj, this.width / 2 - 100, 20, 200, 18);
        this.seedField.setMaxStringLength(64);
        this.seedField.setText(this.seed);
        this.seedField.setFocused(true);
        this.buttonList.add(new GuiButton(1, this.width / 2 - 154, this.height - 26, 100, 20, "Random"));
        this.buttonList.add(new GuiButton(2, this.width / 2 - 50, this.height - 26, 100, 20, "Go to 0, 0"));
        this.buttonList.add(new GuiButton(3, this.width / 2 + 54, this.height - 26, 100, 20, "Done"));

        if (this.texture == null)
        {
            this.texture = new DynamicTexture(PIXELS, PIXELS);
            this.location = this.mc.getTextureManager().getDynamicTextureLocation("seed_preview", this.texture);
            this.delay = 1;
        }
    }

    public void onGuiClosed()
    {
        this.stopWorker();

        Keyboard.enableRepeatEvents(false);

        if (this.texture != null)
        {
            this.mc.getTextureManager().deleteTexture(this.location);
            this.texture = null;
        }
    }

    public void updateScreen()
    {
        this.seedField.updateCursorCounter();

        /* Wait for a short pause in typing before starting a new map */
        if (this.delay > 0 && --this.delay == 0)
        {
            this.restart();
        }

        this.refresh();
    }

    protected void actionPerformed(GuiButton button) throws IOException
    {
        if (button.id == 1)
        {
            this.seed = Long.toString((new Random()).nextLong());
            this.seedField.setText(this.seed);
            this.delay = 1;
        }
        else if (button.id == 2)
        {
            this.centerX = 0;
            this.centerZ = 0;
        }
        else if (button.id == 3)
        {
            this.close();
        }
    }

    private void close()
    {
        this.parent.setSeedText(this.seed);
        this.mc.displayGuiScreen(this.parent);
    }

    protected void keyTyped(char typedChar, int keyCode) throws IOException
    {
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN)
        {
            this.close();
        }
        else if (this.seedField.textboxKeyTyped(typedChar, keyCode))
        {
            this.seed = this.seedField.getText();
            this.delay = 10;
        }
    }

    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException
    {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        this.seedField.mouseClicked(mouseX, mouseY, mouseButton);
        int size = this.size();
        int left = (this.width - size) / 2;

        if (mouseButton == 0 && this.hasMap() && mouseX >= left && mouseX < left + size && mouseY >= 44 && mouseY < 44 + size)
        {
            this.dragging = true;
            this.dragX = mouseX;
            this.dragY = mouseY;
        }
    }

    protected void mouseReleased(int mouseX, int mouseY, int state)
    {
        super.mouseReleased(mouseX, mouseY, state);

        if (this.dragging && state == 0)
        {
            this.dragging = false;

        }
    }

    public void handleMouseInput() throws IOException
    {
        super.handleMouseInput();
        int wheel = net.minecraft.client.controller.ControllerSupport.getEventDWheel();

        if (wheel != 0 && !this.dragging)
        {
            /* Scrolling up zooms in */
            int next = Math.max(0, Math.min(SPANS.length - 1, this.zoom + (wheel > 0 ? -1 : 1)));

            if (next != this.zoom)
            {
                this.zoom = next;
            }
        }
    }

    private int size()
    {
        return Math.max(64, Math.min(this.width - 20, this.height - 86));
    }

    /** The same number the create button would use, or null for a random one. */
    private Long number()
    {
        if (this.seed.isEmpty())
        {
            return null;
        }

        try
        {
            long value = Long.parseLong(this.seed);
            return value == 0L ? null : Long.valueOf(value);
        }
        catch (NumberFormatException e)
        {
            return Long.valueOf((long)this.seed.hashCode());
        }
    }

    private boolean hasMap()
    {
        return this.type != WorldType.FLAT && this.type != WorldType.DEBUG_WORLD && this.number() != null;
    }

    /** The background thread must be finished before a world starts, as both use the generator's shared buffers. */
    private void stopWorker()
    {
        if (this.worker != null)
        {
            this.worker.shutdownNow();

            try
            {
                this.worker.awaitTermination(5L, java.util.concurrent.TimeUnit.SECONDS);
            }
            catch (InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }

            this.worker = null;
        }

        this.queued.clear();
    }

    private void restart()
    {
        this.stopWorker();
        this.tiles = new java.util.concurrent.ConcurrentHashMap<Long, byte[]>();

        if (this.hasMap())
        {
            this.layer = GenLayer.initializeAllBiomeGenerators(this.number().longValue(), this.type, this.settings, this.preset)[0];
            this.worker = java.util.concurrent.Executors.newSingleThreadExecutor();
        }
    }

    /** Paints what is ready and asks the background thread for a few missing pieces. */
    private void refresh()
    {
        if (this.worker == null || this.texture == null)
        {
            return;
        }

        if (this.tiles.size() > 6000)
        {
            this.tiles.clear();
        }

        int cells = SPANS[this.zoom] / 4;
        int step = cells / PIXELS;
        int startX = (this.centerX >> 2) - cells / 2;
        int startZ = (this.centerZ >> 2) - cells / 2;
        int[] pixels = this.texture.getTextureData();

        for (int z = 0; z < PIXELS; ++z)
        {
            for (int x = 0; x < PIXELS; ++x)
            {
                int cellX = startX + x * step;
                int cellZ = startZ + z * step;
                /* Pieces are kept per zoom level, holding only the samples that level draws */
                Long key = Long.valueOf((long)this.zoom << 56 | ((long)(cellX >> 7) & 268435455L) << 28 | (long)(cellZ >> 7) & 268435455L);
                byte[] tile = this.tiles.get(key);
                int id = -1;

                if (tile != null)
                {
                    id = tile[(cellX & 127) / step + (cellZ & 127) / step * (128 / step)] & 255;
                }
                else if (this.queued.size() < 8 && this.queued.add(key))
                {
                    this.request(key, cellX >> 7, cellZ >> 7, step, startX & step - 1, startZ & step - 1);
                }

                this.biomes[x + z * PIXELS] = id;
                pixels[x + z * PIXELS] = id < 0 ? -14671840 : -16777216 | color(id);
            }
        }

        this.texture.updateDynamicTexture();
    }

    private void request(final Long key, final int tileX, final int tileZ, final int step, final int offsetX, final int offsetZ)
    {
        final GenLayer source = this.layer;
        final java.util.Map<Long, byte[]> target = this.tiles;
        this.worker.execute(new Runnable()
        {
            public void run()
            {
                try
                {
                    IntCache.resetIntCache();
                    int[] ids = source.getInts(tileX * 128, tileZ * 128, 128, 128);
                    int width = 128 / step;
                    byte[] tile = new byte[width * width];

                    for (int i = 0; i < tile.length; ++i)
                    {
                        tile[i] = (byte)ids[offsetX + i % width * step + (offsetZ + i / width * step) * 128];
                    }

                    target.put(key, tile);
                }
                finally
                {
                    GuiSeedPreview.this.queued.remove(key);
                }
            }
        });
    }

    private static int color(int id)
    {
        switch (id > 128 && id < 168 ? id - 128 : id)
        {
            case 0: return 0x2850B0;
            case 24: return 0x142C70;
            case 10: return 0x9090D0;
            case 7: case 11: return 0x3C78E0;
            case 16: case 25: return 0xE8DCA0;
            case 26: return 0xF4F0D8;
            case 1: return 0x8DB360;
            case 2: case 17: return 0xE0B050;
            case 3: case 20: case 34: return 0x707070;
            case 4: case 18: return 0x2E7028;
            case 5: case 19: case 32: case 33: return 0x1F5A48;
            case 6: return 0x4C6038;
            case 12: case 13: return 0xF0F8FF;
            case 14: case 15: return 0x9060A0;
            case 21: case 22: case 23: return 0x4A8010;
            case 27: case 28: return 0x60A060;
            case 29: return 0x304818;
            case 30: case 31: return 0x88B0A0;
            case 35: case 36: return 0xB0A850;
            case 37: case 38: case 39: return 0xC06030;
            default:
                /* Biomes added by the mod: a steady green shade for each */
                return 0x208040 + (id * 37 % 64 << 16) + (id * 53 % 64 << 8);
        }
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        this.drawDefaultBackground();
        this.drawCenteredString(this.fontRendererObj, "Seed Preview", this.width / 2, 7, 16777215);
        this.seedField.drawTextBox();
        int size = this.size();
        int left = (this.width - size) / 2;
        int top = 44;

        if (this.hasMap())
        {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            this.mc.getTextureManager().bindTexture(this.location);
            if (this.dragging)
            {
                this.centerX -= (mouseX - this.dragX) * SPANS[this.zoom] / size;
                this.centerZ -= (mouseY - this.dragY) * SPANS[this.zoom] / size;
                this.dragX = mouseX;
                this.dragY = mouseY;
            }

            drawModalRectWithCustomSizedTexture(left, top, 0.0F, 0.0F, size, size, (float)size, (float)size);
            int originX = left + size / 2 - this.centerX * size / SPANS[this.zoom];
            int originZ = top + size / 2 - this.centerZ * size / SPANS[this.zoom];

            if (originX > left && originX < left + size - 2 && originZ > top && originZ < top + size - 2)
            {
                drawRect(originX - 1, originZ - 1, originX + 2, originZ + 2, -65536);
            }

            int x = Mouse.isInsideWindow() ? mouseX - left : -1;
            int z = mouseY - top;

            if (x >= 0 && x < size && z >= 0 && z < size)
            {
                Biome biome = Biome.getBiome(this.biomes[x * PIXELS / size + z * PIXELS / size * PIXELS]);
                int blockX = this.centerX + x * SPANS[this.zoom] / size - SPANS[this.zoom] / 2;
                int blockZ = this.centerZ + z * SPANS[this.zoom] / size - SPANS[this.zoom] / 2;

                if (this.biomes[x * PIXELS / size + z * PIXELS / size * PIXELS] >= 0 && biome != null)
                {
                    this.drawCenteredString(this.fontRendererObj, biome.getBiomeName() + " (" + blockX + ", " + blockZ + ")", this.width / 2, this.height - 39, 16777215);
                }
            }
        }
        else
        {
            boolean flat = this.type == WorldType.FLAT || this.type == WorldType.DEBUG_WORLD;
            this.drawCenteredString(this.fontRendererObj, flat ? "No map for this world type" : "Type a seed or press Random", this.width / 2, top + size / 2, 10526880);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
