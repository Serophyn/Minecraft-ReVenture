package net.minecraft.client.gui;

import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

public class GuiControls extends GuiScreen
{
    /**
     * A reference to the screen object that created this. Used for navigating between screens.
     */
    private final GuiScreen parentScreen;
    protected String screenTitle = "Controls";

    /** Reference to the GameSettings object. */
    private final GameSettings options;

    /** The ID of the button that has been pressed. */
    public KeyBinding buttonId;
    public long time;
    private GuiKeyBindingList keyBindingList;
    private GuiButton buttonReset;
    private GuiButton buttonMode;
    private GuiButton buttonIcons;
    private GuiButton buttonLook;
    /** True while the list shows controller buttons instead of keys. */
    public boolean controllerMode;
    /** With controllerMode, shows the VR buttons rather than the gamepad's. */
    public boolean vrMode;
    private boolean modeChosen;

    public GuiControls(GuiScreen screen, GameSettings settings)
    {
        this.parentScreen = screen;
        this.options = settings;
    }

    /**
     * Adds the buttons (and other controls) to the screen in question. Called when the GUI is displayed and when the
     * window resizes, the buttonList is cleared beforehand.
     */
    public void initGui()
    {
        this.keyBindingList = new GuiKeyBindingList(this, this.mc);
        this.buttonList.add(new GuiButton(200, this.width / 2 - 155, this.height - 29, 150, 20, I18n.format("gui.done", new Object[0])));
        this.buttonReset = this.func_189646_b(new GuiButton(201, this.width / 2 - 155 + 160, this.height - 29, 150, 20, I18n.format("controls.resetAll", new Object[0])));
        this.screenTitle = "Key Binds";

        if (!this.modeChosen)
        {
            this.vrMode = net.minecraft.client.vr.VR.isActive();
            this.controllerMode = this.vrMode || net.minecraft.client.controller.ControllerSupport.isUsingController();
            this.modeChosen = true;
        }

        this.buttonIcons = this.func_189646_b(new GuiButton(203, this.width / 2 - 155, 4, 102, 20, ""));
        this.buttonLook = this.func_189646_b(new GuiButton(204, this.width / 2 - 50, 4, 100, 20, ""));
        this.buttonMode = this.func_189646_b(new GuiButton(202, this.width / 2 + 53, 4, 102, 20, ""));
        this.updateControllerButtons();
    }

    private void updateControllerButtons()
    {
        this.buttonMode.displayString = this.vrMode ? "Show: VR" : (this.controllerMode ? "Show: Controller" : "Show: Keyboard");
        this.buttonIcons.displayString = "Icons: " + net.minecraft.client.controller.ControllerSupport.getStyleName();
        this.buttonLook.displayString = "Look: " + net.minecraft.client.controller.ControllerSupport.getLookSpeedName();
        this.buttonIcons.visible = this.controllerMode && !this.vrMode;
        this.buttonLook.visible = this.controllerMode && !this.vrMode;
    }

    public boolean isWaitingForController()
    {
        return this.controllerMode && this.buttonId != null;
    }

    public void vrBind(int input)
    {
        net.minecraft.client.vr.VR.setBind(this.buttonId.getKeyDescription(), input);
        this.buttonId = null;
    }

    public void controllerBind(int button)
    {
        // Start cancels, leaving the action with no button
        net.minecraft.client.controller.ControllerSupport.setButton(this.buttonId, button == net.minecraft.client.controller.ControllerSupport.START ? -1 : button);
        this.buttonId = null;
    }

    /**
     * Handles mouse input.
     */
    public void handleMouseInput() throws IOException
    {
        super.handleMouseInput();
        this.keyBindingList.handleMouseInput();
    }

    /**
     * Called by the controls from the buttonList when activated. (Mouse pressed for buttons)
     */
    protected void actionPerformed(GuiButton button) throws IOException
    {
        if (button.id == 200)
        {
            this.mc.displayGuiScreen(this.parentScreen);
        }
        else if (button.id == 202)
        {
            /* Keyboard, then Controller, then VR */
            this.vrMode = this.controllerMode && !this.vrMode;
            this.controllerMode = this.vrMode || !this.controllerMode;
            this.buttonId = null;
            this.updateControllerButtons();
        }
        else if (button.id == 203)
        {
            net.minecraft.client.controller.ControllerSupport.cycleStyle();
            this.updateControllerButtons();
        }
        else if (button.id == 204)
        {
            net.minecraft.client.controller.ControllerSupport.cycleLookSpeed();
            this.updateControllerButtons();
        }
        else if (button.id == 201 && this.vrMode)
        {
            for (KeyBinding keybinding : this.mc.gameSettings.keyBindings)
            {
                net.minecraft.client.vr.VR.resetBind(keybinding.getKeyDescription());
            }
        }
        else if (button.id == 201 && this.controllerMode)
        {
            net.minecraft.client.controller.ControllerSupport.resetAll();
        }
        else if (button.id == 201)
        {
            for (KeyBinding keybinding : this.mc.gameSettings.keyBindings)
            {
                keybinding.setKeyCode(keybinding.getKeyCodeDefault());
            }

            KeyBinding.resetKeyBindingArrayAndHash();
        }
    }

    /**
     * Called when the mouse is clicked. Args : mouseX, mouseY, clickedButton
     */
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException
    {
        if (this.isWaitingForController())
        {
            this.buttonId = null;
        }
        else if (this.buttonId != null)
        {
            this.options.setOptionKeyBinding(this.buttonId, -100 + mouseButton);
            this.buttonId = null;
            KeyBinding.resetKeyBindingArrayAndHash();
        }
        else if (mouseButton != 0 || !this.keyBindingList.mouseClicked(mouseX, mouseY, mouseButton))
        {
            super.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    /**
     * Called when a mouse button is released.
     */
    protected void mouseReleased(int mouseX, int mouseY, int state)
    {
        if (state != 0 || !this.keyBindingList.mouseReleased(mouseX, mouseY, state))
        {
            super.mouseReleased(mouseX, mouseY, state);
        }
    }

    /**
     * Fired when a key is typed (except F11 which toggles full screen). This is the equivalent of
     * KeyListener.keyTyped(KeyEvent e). Args : character (character on the key), keyCode (lwjgl Keyboard key code)
     */
    protected void keyTyped(char typedChar, int keyCode) throws IOException
    {
        if (this.isWaitingForController())
        {
            if (keyCode == 1)
            {
                net.minecraft.client.controller.ControllerSupport.setButton(this.buttonId, -1);
                this.buttonId = null;
            }
        }
        else if (this.buttonId != null)
        {
            if (keyCode == 1)
            {
                this.options.setOptionKeyBinding(this.buttonId, 0);
            }
            else if (keyCode != 0)
            {
                this.options.setOptionKeyBinding(this.buttonId, keyCode);
            }
            else if (typedChar > 0)
            {
                this.options.setOptionKeyBinding(this.buttonId, typedChar + 256);
            }

            this.buttonId = null;
            this.time = Minecraft.getSystemTime();
            KeyBinding.resetKeyBindingArrayAndHash();
        }
        else
        {
            super.keyTyped(typedChar, keyCode);
        }
    }

    /**
     * Draws the screen and all the components in it.
     */
    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        this.drawDefaultBackground();
        this.keyBindingList.drawScreen(mouseX, mouseY, partialTicks);
        if (!this.controllerMode)
        {
            this.drawCenteredString(this.fontRendererObj, this.screenTitle, this.width / 2 - 40, 10, 16777215);
        }
        boolean flag = false;

        for (KeyBinding keybinding : this.options.keyBindings)
        {
            if (!this.vrMode && keybinding.getKeyCode() != keybinding.getKeyCodeDefault())
            {
                flag = true;
                break;
            }
        }

        for (KeyBinding keybinding : this.options.keyBindings)
        {
            if (this.vrMode)
            {
                flag |= !net.minecraft.client.vr.VR.isDefaultBind(keybinding.getKeyDescription());
            }
        }

        this.buttonReset.enabled = this.controllerMode && !this.vrMode ? !net.minecraft.client.controller.ControllerSupport.allDefault() : flag;
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
    public GuiKeyBindingList getKeyBindingList()
    {
        return this.keyBindingList;
    }
}
