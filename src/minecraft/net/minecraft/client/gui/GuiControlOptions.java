package net.minecraft.client.gui;

import java.io.IOException;

import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;

/** Options > Controls: the control settings, with the key binds one page further in. */
public class GuiControlOptions extends GuiScreen
{
    private static final GameSettings.Options[] OPTIONS = new GameSettings.Options[] {GameSettings.Options.INVERT_MOUSE, GameSettings.Options.TOUCHSCREEN, GameSettings.Options.AUTO_JUMP};
    private static final int DONE = 200;
    private static final int BINDS = 201;
    private static final int OFFHAND_MODE = 202;

    private final GuiScreen parentScreen;
    private final GameSettings settings;

    public GuiControlOptions(GuiScreen parent, GameSettings settings)
    {
        this.parentScreen = parent;
        this.settings = settings;
    }

    public void initGui()
    {
        this.buttonList.clear();
        int top = this.height / 6 - 12;
        int i = 0;

        for (GameSettings.Options option : OPTIONS)
        {
            int x = this.width / 2 - 155 + i % 2 * 160;
            int y = top + 24 * (i >> 1);

            if (option.getEnumFloat())
            {
                this.buttonList.add(new GuiOptionSlider(option.returnEnumOrdinal(), x, y, option));
            }
            else
            {
                this.buttonList.add(new GuiOptionButton(option.returnEnumOrdinal(), x, y, option, this.settings.getKeyBinding(option)));
            }

            ++i;
        }

        this.buttonList.add(new GuiButton(OFFHAND_MODE, this.width / 2 + 5, top + 24, 150, 20, this.offhandLabel()));
        this.buttonList.add(new GuiButton(BINDS, this.width / 2 - 155, top + 72, 310, 20, "Key Binds..."));
        this.buttonList.add(new GuiButton(211, this.width / 2 - 155, top + 120, 310, 20, "Immersives: " + net.minecraft.client.vr.VR.quickHandsName()));
        this.buttonList.add(new GuiButton(210, this.width / 2 - 155, top + 96, 310, 20, "VR Settings..."));
        this.buttonList.add(new GuiButton(DONE, this.width / 2 - 100, this.height / 6 + 168, I18n.format("gui.done", new Object[0])));
    }

    private String offhandLabel()
    {
        return "Offhand: " + (this.settings.offhandDirect ? "Uses Offhand" : "Hold to Prioritize");
    }

    protected void actionPerformed(GuiButton button) throws IOException
    {
        if (button.id == DONE)
        {
            this.settings.saveOptions();
            this.mc.displayGuiScreen(this.parentScreen);
        }
        else if (button.id == BINDS)
        {
            this.settings.saveOptions();
            this.mc.displayGuiScreen(new GuiControls(this, this.settings));
        }
        else if (button.id == OFFHAND_MODE)
        {
            this.settings.offhandDirect = !this.settings.offhandDirect;
            this.settings.saveOptions();
            button.displayString = this.offhandLabel();
        }
        else if (button.id == 211)
        {
            net.minecraft.client.vr.VR.toggleImmersives();
            button.displayString = "Immersives: " + net.minecraft.client.vr.VR.quickHandsName();
        }
        else if (button.id == 210)
        {
            this.settings.saveOptions();
            this.mc.displayGuiScreen(new GuiVRSettings(this));
        }
        else if (button.id < 100 && button instanceof GuiOptionButton)
        {
            this.settings.setOptionValue(((GuiOptionButton)button).returnEnumOptions(), 1);
            button.displayString = this.settings.getKeyBinding(GameSettings.Options.getEnumOptions(button.id));
        }
    }

    protected void keyTyped(char typedChar, int keyCode) throws IOException
    {
        if (keyCode == 1)
        {
            this.settings.saveOptions();
        }

        super.keyTyped(typedChar, keyCode);
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        this.drawDefaultBackground();
        this.drawCenteredString(this.fontRendererObj, I18n.format("controls.title", new Object[0]), this.width / 2, 15, 16777215);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
