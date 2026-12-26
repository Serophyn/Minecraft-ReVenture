package net.minecraft.client.gui.achievement;

import java.io.IOException;
import java.util.List;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.IProgressMeter;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.network.play.client.CPacketClientStatus;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.AchievementList;
import net.minecraft.stats.StatisticsManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentTranslation;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** A large achievement tree: drag to move, scroll to zoom. */
public class GuiAchievements extends GuiScreen implements IProgressMeter
{
    private static final int SPACING = 24;
    private static final ResourceLocation ACHIEVEMENT_BACKGROUND = new ResourceLocation("textures/gui/achievement/achievement_background.png");
    private static final float[] ZOOMS = {0.5F, 0.75F, 1.0F, 1.5F, 2.0F};
    protected GuiScreen parentScreen;
    private final StatisticsManager statFileWriter;
    private boolean loadingAchievements = true;

    /* Panel and the tree area inside it */
    private int panelLeft;
    private int panelTop;
    private int panelRight;
    private int panelBottom;
    private int areaLeft;
    private int areaTop;
    private int areaRight;
    private int areaBottom;

    /* The point of the tree shown in the middle of the area */
    private double camX;
    private double camY;
    private int zoomStep = 2;
    private boolean centered;
    private boolean dragging;
    private int lastMouseX;
    private int lastMouseY;

    public GuiAchievements(GuiScreen parentScreenIn, StatisticsManager statFileWriterIn)
    {
        this.parentScreen = parentScreenIn;
        this.statFileWriter = statFileWriterIn;
    }

    public void initGui()
    {
        this.mc.getConnection().sendPacket(new CPacketClientStatus(CPacketClientStatus.State.REQUEST_STATS));
        int w = Math.min(this.width - 24, 440);
        int h = Math.min(this.height - 16, 270);
        this.panelLeft = (this.width - w) / 2;
        this.panelTop = (this.height - h) / 2;
        this.panelRight = this.panelLeft + w;
        this.panelBottom = this.panelTop + h;
        this.areaLeft = this.panelLeft + 16;
        this.areaTop = this.panelTop + 17;
        this.areaRight = this.panelRight - 16;
        this.areaBottom = this.panelBottom - 30;
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(1, this.panelRight - 96, this.panelBottom - 27, 80, 20, I18n.format("gui.done", new Object[0])));
        this.buttonList.add(new GuiButton(2, this.panelRight - 180, this.panelBottom - 27, 80, 20, "Recenter"));
    }

    protected void actionPerformed(GuiButton button) throws IOException
    {
        if (button.id == 1)
        {
            this.mc.displayGuiScreen(this.parentScreen);
        }
        else if (button.id == 2)
        {
            this.centered = false;
        }
    }

    protected void keyTyped(char typedChar, int keyCode) throws IOException
    {
        if (keyCode == this.mc.gameSettings.keyBindInventory.getKeyCode())
        {
            this.mc.displayGuiScreen((GuiScreen)null);
            this.mc.setIngameFocus();
        }
        else
        {
            super.keyTyped(typedChar, keyCode);
        }
    }

    public void doneLoading()
    {
        this.loadingAchievements = false;
    }

    public boolean doesGuiPauseGame()
    {
        return !this.loadingAchievements;
    }

    private boolean isHidden(Achievement achievement)
    {
        return achievement == AchievementList.CLASH && !net.minecraft.world.OldCombat.swordBlocking(this.mc.theWorld) && !this.statFileWriter.hasAchievementUnlocked(achievement);
    }

    /** Only what has been earned, what can be earned now and the step after it */
    private boolean isShown(Achievement achievement)
    {
        return !this.isHidden(achievement) && (this.mc.gameSettings.showAllAchievements || this.statFileWriter.countRequirementsUntilAvailable(achievement) <= 1);
    }

    /** Puts everything that is shown in the middle, zoomed to fit */
    private void center()
    {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (Achievement achievement : AchievementList.ACHIEVEMENTS)
        {
            if (this.isShown(achievement))
            {
                minX = Math.min(minX, achievement.displayColumn * SPACING);
                maxX = Math.max(maxX, achievement.displayColumn * SPACING);
                minY = Math.min(minY, achievement.displayRow * SPACING);
                maxY = Math.max(maxY, achievement.displayRow * SPACING);
            }
        }

        if (minX > maxX)
        {
            minX = maxX = minY = maxY = 0;
        }

        this.camX = (minX + maxX) / 2.0D;
        this.camY = (minY + maxY) / 2.0D;
        this.zoomStep = 3;

        while (this.zoomStep > 1 && ((maxX - minX + 48) * ZOOMS[this.zoomStep] > this.areaRight - this.areaLeft || (maxY - minY + 48) * ZOOMS[this.zoomStep] > this.areaBottom - this.areaTop))
        {
            --this.zoomStep;
        }

        this.centered = true;
    }

    private void clampCamera()
    {
        this.camX = MathHelper.clamp_double(this.camX, AchievementList.minDisplayColumn * SPACING, AchievementList.maxDisplayColumn * SPACING);
        this.camY = MathHelper.clamp_double(this.camY, AchievementList.minDisplayRow * SPACING, AchievementList.maxDisplayRow * SPACING);
    }

    private boolean inArea(int x, int y)
    {
        return x >= this.areaLeft && x < this.areaRight && y >= this.areaTop && y < this.areaBottom;
    }

    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException
    {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        this.dragging = mouseButton == 0 && this.inArea(mouseX, mouseY);
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;
    }

    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick)
    {
        if (this.dragging)
        {
            this.camX -= (mouseX - this.lastMouseX) / (double)ZOOMS[this.zoomStep];
            this.camY -= (mouseY - this.lastMouseY) / (double)ZOOMS[this.zoomStep];
            this.clampCamera();
            this.lastMouseX = mouseX;
            this.lastMouseY = mouseY;
        }
    }

    protected void mouseReleased(int mouseX, int mouseY, int state)
    {
        super.mouseReleased(mouseX, mouseY, state);
        this.dragging = false;
    }

    public void handleMouseInput() throws IOException
    {
        super.handleMouseInput();
        int wheel = net.minecraft.client.controller.ControllerSupport.getEventDWheel();

        if (wheel != 0 && !this.loadingAchievements)
        {
            this.zoomStep = MathHelper.clamp_int(this.zoomStep + (wheel > 0 ? 1 : -1), 0, ZOOMS.length - 1);
        }
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        this.drawDefaultBackground();

        if (this.loadingAchievements)
        {
            this.drawCenteredString(this.fontRendererObj, I18n.format("multiplayer.downloadingStats", new Object[0]), this.width / 2, this.height / 2, 16777215);
            this.drawCenteredString(this.fontRendererObj, LOADING_STRINGS[(int)(Minecraft.getSystemTime() / 150L % (long)LOADING_STRINGS.length)], this.width / 2, this.height / 2 + this.fontRendererObj.FONT_HEIGHT * 2, 16777215);
            return;
        }

        if (!this.centered)
        {
            this.center();
        }

        this.drawPanel();
        Achievement hovered = this.drawTree(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partialTicks);

        if (hovered != null)
        {
            this.drawInfo(hovered, mouseX, mouseY);
        }
    }

    /** The vanilla achievement window, stretched to the panel's size */
    private void drawPanel()
    {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager().bindTexture(ACHIEVEMENT_BACKGROUND);
        GlStateManager.enableBlend();
        int[] u = {0, 16, 240, 256};
        int[] v = {0, 17, 172, 202};
        int[] x = {this.panelLeft, this.areaLeft, this.areaRight, this.panelRight};
        int[] y = {this.panelTop, this.areaTop, this.areaBottom, this.panelBottom};

        for (int i = 0; i < 3; ++i)
        {
            for (int j = 0; j < 3; ++j)
            {
                if (i != 1 || j != 1)
                {
                    drawScaledCustomSizeModalRect(x[i], y[j], (float)u[i], (float)v[j], u[i + 1] - u[i], v[j + 1] - v[j], x[i + 1] - x[i], y[j + 1] - y[j], 256.0F, 256.0F);
                }
            }
        }

        int total = 0;
        int done = 0;

        for (Achievement achievement : AchievementList.ACHIEVEMENTS)
        {
            if (!this.isHidden(achievement))
            {
                ++total;

                if (this.statFileWriter.hasAchievementUnlocked(achievement))
                {
                    ++done;
                }
            }
        }

        this.fontRendererObj.drawString(I18n.format("gui.achievements", new Object[0]), this.panelLeft + 15, this.panelTop + 5, 4210752);
        String count = done + " / " + total;
        this.fontRendererObj.drawString(count, this.panelRight - 16 - this.fontRendererObj.getStringWidth(count), this.panelTop + 5, 4210752);
    }

    /** Draws the tree and returns the achievement under the mouse */
    private Achievement drawTree(int mouseX, int mouseY)
    {
        float zoom = ZOOMS[this.zoomStep];
        int scale = (new ScaledResolution(this.mc)).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(this.areaLeft * scale, this.mc.displayHeight - this.areaBottom * scale, (this.areaRight - this.areaLeft) * scale, (this.areaBottom - this.areaTop) * scale);
        int centerX = (this.areaLeft + this.areaRight) / 2;
        int centerY = (this.areaTop + this.areaBottom) / 2;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float)Math.floor(centerX - this.camX * zoom), (float)Math.floor(centerY - this.camY * zoom), 0.0F);
        GlStateManager.scale(zoom, zoom, 1.0F);
        GlStateManager.disableDepth();
        GlStateManager.disableLighting();
        this.drawBlocks(zoom);
        GlStateManager.enableDepth();

        for (Achievement achievement : AchievementList.ACHIEVEMENTS)
        {
            Achievement parent = achievement.parentAchievement;

            if (parent != null && this.isShown(achievement) && this.isShown(parent))
            {
                int x = achievement.displayColumn * SPACING;
                int y = achievement.displayRow * SPACING;
                int px = parent.displayColumn * SPACING;
                int py = parent.displayRow * SPACING;
                int color = this.statFileWriter.hasAchievementUnlocked(achievement) ? -6250336 : (this.statFileWriter.canUnlockAchievement(achievement) ? -16711936 : -16777216);
                this.drawHorizontalLine(x, px, y, color);
                this.drawVerticalLine(px, y, py, color);
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                this.mc.getTextureManager().bindTexture(ACHIEVEMENT_BACKGROUND);
                GlStateManager.enableBlend();

                if (x > px)
                {
                    this.drawTexturedModalRect(x - 11 - 7, y - 5, 114, 234, 7, 11);
                }
                else if (x < px)
                {
                    this.drawTexturedModalRect(x + 11, y - 5, 107, 234, 7, 11);
                }
                else if (y > py)
                {
                    this.drawTexturedModalRect(x - 5, y - 11 - 7, 96, 234, 11, 7);
                }
                else if (y < py)
                {
                    this.drawTexturedModalRect(x - 5, y + 11, 96, 241, 11, 7);
                }
            }
        }

        Achievement hovered = null;
        double treeX = (mouseX - centerX) / (double)zoom + this.camX;
        double treeY = (mouseY - centerY) / (double)zoom + this.camY;
        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableColorMaterial();

        for (Achievement achievement : AchievementList.ACHIEVEMENTS)
        {
            if (!this.isShown(achievement))
            {
                continue;
            }

            int x = achievement.displayColumn * SPACING;
            int y = achievement.displayRow * SPACING;
            boolean unlocked = this.statFileWriter.hasAchievementUnlocked(achievement);
            boolean available = this.statFileWriter.canUnlockAchievement(achievement);
            float shade = unlocked ? 0.75F : (available ? 1.0F : 0.3F);
            GlStateManager.color(shade, shade, shade, 1.0F);
            this.mc.getTextureManager().bindTexture(ACHIEVEMENT_BACKGROUND);
            GlStateManager.enableBlend();
            this.drawTexturedModalRect(x - 13, y - 13, achievement.getSpecial() ? 26 : 0, 202, 26, 26);

            if (!available)
            {
                GlStateManager.color(0.1F, 0.1F, 0.1F, 1.0F);
                this.itemRender.isNotRenderingEffectsInGUI(false);
            }

            GlStateManager.enableLighting();
            GlStateManager.enableCull();
            this.itemRender.renderItemAndEffectIntoGUI(achievement.theItemStack, x - 8, y - 8);
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableLighting();

            if (!available)
            {
                this.itemRender.isNotRenderingEffectsInGUI(true);
            }

            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

            if (this.inArea(mouseX, mouseY) && Math.abs(treeX - x) <= 11.0D && Math.abs(treeY - y) <= 11.0D)
            {
                hovered = achievement;
            }
        }

        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        return hovered;
    }

    /** The vanilla underground backdrop: sand at the top, going down through dirt and ores to bedrock */
    private void drawBlocks(float zoom)
    {
        double halfWidth = (this.areaRight - this.areaLeft) / 2.0D / zoom;
        double halfHeight = (this.areaBottom - this.areaTop) / 2.0D / zoom;
        int firstColumn = MathHelper.floor_double((this.camX - halfWidth) / 16.0D) - 1;
        int lastColumn = MathHelper.floor_double((this.camX + halfWidth) / 16.0D) + 1;
        int firstRow = MathHelper.floor_double((this.camY - halfHeight) / 16.0D) - 1;
        int lastRow = MathHelper.floor_double((this.camY + halfHeight) / 16.0D) + 1;
        int topRow = AchievementList.minDisplayRow * SPACING / 16 - 6;
        int seed = this.mc.getSession().getPlayerID().hashCode();
        Random random = new Random();
        this.mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);

        for (int row = firstRow; row <= lastRow; ++row)
        {
            int depth = MathHelper.clamp_int((row - topRow) * 2 / 3, 0, 35);
            float shade = 0.6F - (float)depth / 25.0F * 0.3F;
            GlStateManager.color(shade, shade, shade, 1.0F);

            for (int column = firstColumn; column <= lastColumn; ++column)
            {
                random.setSeed((long)(seed + column + row * 16));
                int roll = random.nextInt(1 + depth) + depth / 2;
                Block block = Blocks.SAND;

                if (roll > 37 || depth == 35)
                {
                    block = Blocks.BEDROCK;
                }
                else if (roll == 22)
                {
                    block = random.nextInt(2) == 0 ? Blocks.DIAMOND_ORE : Blocks.REDSTONE_ORE;
                }
                else if (roll == 10)
                {
                    block = Blocks.IRON_ORE;
                }
                else if (roll == 8)
                {
                    block = Blocks.COAL_ORE;
                }
                else if (roll > 4)
                {
                    block = Blocks.STONE;
                }
                else if (roll > 0)
                {
                    block = Blocks.DIRT;
                }

                TextureAtlasSprite sprite = this.mc.getBlockRendererDispatcher().getBlockModelShapes().getTexture(block.getDefaultState());
                this.drawTexturedModalRect(column * 16, row * 16, sprite, 16, 16);
            }
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawInfo(Achievement achievement, int mouseX, int mouseY)
    {
        boolean unlocked = this.statFileWriter.hasAchievementUnlocked(achievement);
        boolean available = this.statFileWriter.canUnlockAchievement(achievement);
        String name = achievement.getStatName().getUnformattedText();
        String text = available ? achievement.getDescription() : (new TextComponentTranslation("achievement.requires", new Object[] {achievement.parentAchievement.getStatName()})).getUnformattedText();
        int width = Math.max(this.fontRendererObj.getStringWidth(name), 120);
        List<String> lines = this.fontRendererObj.listFormattedStringToWidth(text, width);
        int height = 12 + lines.size() * 9 + (unlocked ? 12 : 0);
        int x = mouseX + 12 + width + 3 > this.width ? mouseX - width - 12 : mouseX + 12;
        int y = Math.max(4, Math.min(mouseY - 4, this.height - height - 4));
        GlStateManager.disableDepth();
        this.drawGradientRect(x - 3, y - 3, x + width + 3, y + height + 3, -1073741824, -1073741824);
        this.fontRendererObj.drawStringWithShadow(name, (float)x, (float)y, available ? (achievement.getSpecial() ? -128 : -1) : (achievement.getSpecial() ? -8355776 : -8355712));

        for (int i = 0; i < lines.size(); ++i)
        {
            this.fontRendererObj.drawString(lines.get(i), x, y + 12 + i * 9, available ? -6250336 : -9416624);
        }

        if (unlocked)
        {
            this.fontRendererObj.drawStringWithShadow(I18n.format("achievement.taken", new Object[0]), (float)x, (float)(y + 12 + lines.size() * 9 + 3), -7302913);
        }

        GlStateManager.enableDepth();
    }
}
