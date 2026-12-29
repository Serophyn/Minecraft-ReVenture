package net.minecraft.client.gui;

import java.io.IOException;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.voice.VoiceClient;

public class GuiScreenOptionsSounds extends GuiScreen
{
    private final GuiScreen parent;

    /** Reference to the GameSettings object. */
    private final GameSettings game_settings_4;
    protected String title = "Options";
    private String offDisplayString;

    public GuiScreenOptionsSounds(GuiScreen parentIn, GameSettings settingsIn)
    {
        this.parent = parentIn;
        this.game_settings_4 = settingsIn;
    }

    /**
     * Adds the buttons (and other controls) to the screen in question. Called when the GUI is displayed and when the
     * window resizes, the buttonList is cleared beforehand.
     */
    public void initGui()
    {
        this.title = I18n.format("options.sounds.title", new Object[0]);
        this.offDisplayString = I18n.format("options.off", new Object[0]);
        int i = 0;
        this.buttonList.add(new GuiScreenOptionsSounds.Button(SoundCategory.MASTER.ordinal(), this.width / 2 - 155 + i % 2 * 160, this.height / 6 - 12 + 24 * (i >> 1), SoundCategory.MASTER, true));
        i = i + 2;

        for (SoundCategory soundcategory : SoundCategory.values())
        {
            if (soundcategory != SoundCategory.MASTER)
            {
                this.buttonList.add(new GuiScreenOptionsSounds.Button(soundcategory.ordinal(), this.width / 2 - 155 + i % 2 * 160, this.height / 6 - 12 + 24 * (i >> 1), soundcategory, false));
                ++i;
            }
        }

        // Subtitles takes the next free slot in the grid (the empty spot beside Voice/Speech)
        int j = this.width / 2 - 155 + i % 2 * 160;
        int k = this.height / 6 - 12;
        this.buttonList.add(new GuiOptionButton(201, j, k + 24 * (i >> 1), GameSettings.Options.SHOW_SUBTITLES, this.game_settings_4.getKeyBinding(GameSettings.Options.SHOW_SUBTITLES)));
        this.buttonList.add(new GuiButton(300, this.width / 2 - 155, this.height / 6 + 132, 150, 20, "Voice Chat: " + (this.mc.gameSettings.voiceEnabled ? "ON" : "OFF")));
        this.buttonList.add(new GuiButton(301, this.width / 2 + 5, this.height / 6 + 132, 150, 20, "Mic: " + VoiceClient.deviceLabel(this.mc.gameSettings.voiceDevice)));
        this.buttonList.add(new ThresholdSlider(303, this.width / 2 + 5, this.height / 6 + 156));
        this.buttonList.add(new GuiButton(302, this.width / 2 - 155, this.height / 6 + 156, 150, 20, "Mic Mode: " + (this.mc.gameSettings.voiceOpenMic ? "Open Mic" : "Push to Talk")));
        this.buttonList.add(new GuiButton(200, this.width / 2 - 100, this.height / 6 + 180, I18n.format("gui.done", new Object[0])));
    }

    /**
     * Called by the controls from the buttonList when activated. (Mouse pressed for buttons)
     */
    protected void actionPerformed(GuiButton button) throws IOException
    {
        if (button.enabled)
        {
            if (button.id == 200)
            {
                this.mc.gameSettings.saveOptions();
                this.mc.displayGuiScreen(this.parent);
            }
            else if (button.id == 201)
            {
                this.mc.gameSettings.setOptionValue(GameSettings.Options.SHOW_SUBTITLES, 1);
                button.displayString = this.mc.gameSettings.getKeyBinding(GameSettings.Options.SHOW_SUBTITLES);
                this.mc.gameSettings.saveOptions();
            }
            else if (button.id == 300)
            {
                this.mc.gameSettings.voiceEnabled = !this.mc.gameSettings.voiceEnabled;
                button.displayString = "Voice Chat: " + (this.mc.gameSettings.voiceEnabled ? "ON" : "OFF");
                this.mc.gameSettings.saveOptions();
            }
            else if (button.id == 302)
            {
                this.mc.gameSettings.voiceOpenMic = !this.mc.gameSettings.voiceOpenMic;
                button.displayString = "Mic Mode: " + (this.mc.gameSettings.voiceOpenMic ? "Open Mic" : "Push to Talk");
                this.mc.gameSettings.saveOptions();
            }
            else if (button.id == 301)
            {
                // Each click moves to the next microphone, then back to Default.
                this.mc.gameSettings.voiceDevice = VoiceClient.nextDevice(this.mc.gameSettings.voiceDevice);
                button.displayString = "Mic: " + VoiceClient.deviceLabel(this.mc.gameSettings.voiceDevice);
                this.mc.gameSettings.saveOptions();
            }
        }
    }

    /**
     * Draws the screen and all the components in it.
     */
    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        this.drawDefaultBackground();
        this.drawCenteredString(this.fontRendererObj, this.title, this.width / 2, 15, 16777215);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    protected String getDisplayString(SoundCategory category)
    {
        float f = this.game_settings_4.getSoundLevel(category);
        return f == 0.0F ? this.offDisplayString : (int)(f * 100.0F) + "%";
    }

    /* How loud you have to be before an open mic sends */
    class ThresholdSlider extends GuiButton implements net.minecraft.client.controller.ControllerSlider
    {
        private boolean held;

        ThresholdSlider(int id, int x, int y)
        {
            super(id, x, y, 150, 20, "");
            this.set(GuiScreenOptionsSounds.this.game_settings_4.voiceThreshold);
        }

        private void set(float value)
        {
            GameSettings settings = GuiScreenOptionsSounds.this.game_settings_4;
            settings.voiceThreshold = MathHelper.clamp_float(value, 0.0F, 1.0F);
            this.displayString = "Voice Detection: " + Math.round(settings.voiceThreshold * 100.0F) + "%";
        }

        private void setFromMouse(int mouseX)
        {
            this.set((float)(mouseX - (this.xPosition + 4)) / (float)(this.width - 8));
        }

        protected int getHoverState(boolean mouseOver)
        {
            return 0;
        }

        protected void mouseDragged(Minecraft mc, int mouseX, int mouseY)
        {
            if (this.visible)
            {
                if (this.held)
                {
                    this.setFromMouse(mouseX);
                }

                int knob = this.xPosition + (int)(GuiScreenOptionsSounds.this.game_settings_4.voiceThreshold * (float)(this.width - 8));
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                this.drawTexturedModalRect(knob, this.yPosition, 0, 66, 4, 20);
                this.drawTexturedModalRect(knob + 4, this.yPosition, 196, 66, 4, 20);
            }
        }

        public boolean mousePressed(Minecraft mc, int mouseX, int mouseY)
        {
            if (!super.mousePressed(mc, mouseX, mouseY))
            {
                return false;
            }

            if (!net.minecraft.client.controller.ControllerSupport.grabSlider(this))
            {
                this.setFromMouse(mouseX);
                this.held = true;
            }

            return true;
        }

        public void controllerStep(Minecraft mc, int notches)
        {
            this.set((Math.round(GuiScreenOptionsSounds.this.game_settings_4.voiceThreshold * 20.0F) + notches) / 20.0F);
            mc.gameSettings.saveOptions();
        }

        public void mouseReleased(int mouseX, int mouseY)
        {
            if (this.held)
            {
                GuiScreenOptionsSounds.this.mc.gameSettings.saveOptions();
            }

            this.held = false;
        }
    }

    class Button extends GuiButton implements net.minecraft.client.controller.ControllerSlider
    {
        private final SoundCategory category;
        private final String categoryName;
        public float volume = 1.0F;
        public boolean pressed;

        public Button(int p_i46744_2_, int x, int y, SoundCategory categoryIn, boolean master)
        {
            super(p_i46744_2_, x, y, master ? 310 : 150, 20, "");
            this.category = categoryIn;
            this.categoryName = I18n.format("soundCategory." + categoryIn.getName(), new Object[0]);
            this.displayString = this.categoryName + ": " + GuiScreenOptionsSounds.this.getDisplayString(categoryIn);
            this.volume = GuiScreenOptionsSounds.this.game_settings_4.getSoundLevel(categoryIn);
        }

        protected int getHoverState(boolean mouseOver)
        {
            return 0;
        }

        protected void mouseDragged(Minecraft mc, int mouseX, int mouseY)
        {
            if (this.visible)
            {
                if (this.pressed)
                {
                    this.volume = (float)(mouseX - (this.xPosition + 4)) / (float)(this.width - 8);
                    this.volume = MathHelper.clamp_float(this.volume, 0.0F, 1.0F);
                    mc.gameSettings.setSoundLevel(this.category, this.volume);
                    mc.gameSettings.saveOptions();
                    this.displayString = this.categoryName + ": " + GuiScreenOptionsSounds.this.getDisplayString(this.category);
                }

                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                this.drawTexturedModalRect(this.xPosition + (int)(this.volume * (float)(this.width - 8)), this.yPosition, 0, 66, 4, 20);
                this.drawTexturedModalRect(this.xPosition + (int)(this.volume * (float)(this.width - 8)) + 4, this.yPosition, 196, 66, 4, 20);
            }
        }

        public boolean mousePressed(Minecraft mc, int mouseX, int mouseY)
        {
            if (super.mousePressed(mc, mouseX, mouseY))
            {
                if (net.minecraft.client.controller.ControllerSupport.grabSlider(this))
                {
                    return true;
                }

                this.volume = (float)(mouseX - (this.xPosition + 4)) / (float)(this.width - 8);
                this.volume = MathHelper.clamp_float(this.volume, 0.0F, 1.0F);
                mc.gameSettings.setSoundLevel(this.category, this.volume);
                mc.gameSettings.saveOptions();
                this.displayString = this.categoryName + ": " + GuiScreenOptionsSounds.this.getDisplayString(this.category);
                this.pressed = true;
                return true;
            }
            else
            {
                return false;
            }
        }

        public void controllerStep(Minecraft mc, int notches)
        {
            // 5% at a time
            this.volume = MathHelper.clamp_float((Math.round(this.volume * 20.0F) + notches) / 20.0F, 0.0F, 1.0F);
            mc.gameSettings.setSoundLevel(this.category, this.volume);
            mc.gameSettings.saveOptions();
            this.displayString = this.categoryName + ": " + GuiScreenOptionsSounds.this.getDisplayString(this.category);
        }

        public void playPressSound(SoundHandler soundHandlerIn)
        {
        }

        public void mouseReleased(int mouseX, int mouseY)
        {
            if (this.pressed)
            {
                GuiScreenOptionsSounds.this.mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }

            this.pressed = false;
        }
    }
}
