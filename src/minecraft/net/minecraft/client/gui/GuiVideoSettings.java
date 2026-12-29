package net.minecraft.client.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;

public class GuiVideoSettings extends GuiScreen
{
    private final GuiScreen parentGuiScreen;
    protected String screenTitle = "Video Settings";
    private final GameSettings guiGameSettings;
    private GuiListExtended optionsRowList;
    public GuiOptionsRowList getOptionsRowList()
    {
        return (GuiOptionsRowList)this.optionsRowList;
    }
    private int tab = 0;

    /** One name per tab. Add a name here and a row in TAB_OPTIONS to add a tab. */
    private static final String[] TAB_NAMES = new String[] {"Video", "Graphics", "Accessibility"};

    private static final GameSettings.Options[][] TAB_OPTIONS = new GameSettings.Options[][]
    {
        {GameSettings.Options.USE_FULLSCREEN, GameSettings.Options.ENABLE_VSYNC, GameSettings.Options.FRAMERATE_LIMIT, GameSettings.Options.RENDER_DISTANCE, GameSettings.Options.GUI_SCALE, GameSettings.Options.GAMMA, GameSettings.Options.SCREEN_GAMMA, GameSettings.Options.COLORED_LIGHTING, GameSettings.Options.DYNAMIC_LIGHTS},
        {GameSettings.Options.GRAPHICS, GameSettings.Options.AMBIENT_OCCLUSION, GameSettings.Options.RENDER_CLOUDS, GameSettings.Options.PARTICLES, GameSettings.Options.MIPMAP_LEVELS, GameSettings.Options.USE_VBO, GameSettings.Options.ENTITY_SHADOWS, GameSettings.Options.BETA_LEAVES, GameSettings.Options.BETA_LIGHTING, GameSettings.Options.BETA_FOG, GameSettings.Options.NIGHT_SKY, GameSettings.Options.CONNECTED_GLASS, GameSettings.Options.TABLE_DISPLAYS},
        {GameSettings.Options.VIEW_BOBBING, GameSettings.Options.ATTACK_INDICATOR, GameSettings.Options.ANAGLYPH, GameSettings.Options.ANIMATED_TEXTURES}
    };

    public GuiVideoSettings(GuiScreen parentScreenIn, GameSettings gameSettingsIn)
    {
        this.parentGuiScreen = parentScreenIn;
        this.guiGameSettings = gameSettingsIn;
    }

    public void initGui()
    {
        GameSettings.Options.GUI_SCALE.setValueMax((float)ScaledResolution.getMaxScale(this.mc));
        this.screenTitle = I18n.format("options.videoTitle", new Object[0]);
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(200, this.width / 2 - 100, this.height - 27, I18n.format("gui.done", new Object[0])));

        int tabWidth = 100;
        int gap = 4;
        int left = this.width / 2 - (TAB_NAMES.length * tabWidth + (TAB_NAMES.length - 1) * gap) / 2;

        for (int i = 0; i < TAB_NAMES.length; ++i)
        {
            GuiButton tabButton = new GuiButton(300 + i, left + i * (tabWidth + gap), 28, tabWidth, 20, TAB_NAMES[i]);
            tabButton.enabled = i != this.tab; // the open tab is greyed out
            this.buttonList.add(tabButton);
        }

        List<GameSettings.Options> options = new ArrayList<GameSettings.Options>();

        for (GameSettings.Options option : TAB_OPTIONS[this.tab])
        {
            if (option != GameSettings.Options.USE_VBO || OpenGlHelper.vboSupported)
            {
                options.add(option);
            }
        }

        this.optionsRowList = new GuiOptionsRowList(this.mc, this.width, this.height, 54, this.height - 32, 25, options.toArray(new GameSettings.Options[options.size()]));
    }

    public void handleMouseInput() throws IOException
    {
        super.handleMouseInput();
        this.optionsRowList.handleMouseInput();
    }

    protected void actionPerformed(GuiButton button) throws IOException
    {
        if (!button.enabled)
        {
            return;
        }

        if (button.id == 200)
        {
            this.mc.gameSettings.saveOptions();
            this.mc.displayGuiScreen(this.parentGuiScreen);
        }
        else if (button.id >= 300 && button.id < 300 + TAB_NAMES.length)
        {
            this.tab = button.id - 300;
            this.initGui();
        }
    }

    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException
    {
        int i = this.guiGameSettings.guiScale;
        super.mouseClicked(mouseX, mouseY, mouseButton);
        this.optionsRowList.mouseClicked(mouseX, mouseY, mouseButton);

        if (this.guiGameSettings.guiScale != i)
        {
            ScaledResolution scaledresolution = new ScaledResolution(this.mc);
            this.setWorldAndResolution(this.mc, scaledresolution.getScaledWidth(), scaledresolution.getScaledHeight());
        }
    }

    protected void mouseReleased(int mouseX, int mouseY, int state)
    {
        int i = this.guiGameSettings.guiScale;
        super.mouseReleased(mouseX, mouseY, state);
        this.optionsRowList.mouseReleased(mouseX, mouseY, state);

        if (this.guiGameSettings.guiScale != i)
        {
            ScaledResolution scaledresolution = new ScaledResolution(this.mc);
            this.setWorldAndResolution(this.mc, scaledresolution.getScaledWidth(), scaledresolution.getScaledHeight());
        }
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        this.drawDefaultBackground();
        this.optionsRowList.drawScreen(mouseX, mouseY, partialTicks);
        this.drawCenteredString(this.fontRendererObj, this.screenTitle, this.width / 2, 5, 16777215);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}