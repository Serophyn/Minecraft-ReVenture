package net.minecraft.client.gui;

import java.io.IOException;

import org.lwjgl.input.Mouse;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OrthoCamera;
import net.minecraft.util.ScreenShotHelper;

/** On-screen controls for the isometric camera. The HUD is hidden while this is open. */
public class GuiOrthoCamera extends GuiScreen
{
    private static final int BACK = 0;
    private static final int SHOT = 1;
    private static final int TURN_LEFT = 2;
    private static final int TURN_RIGHT = 3;
    private static final int MOVE_UP = 4;
    private static final int MOVE_DOWN = 5;
    private static final int MOVE_LEFT = 6;
    private static final int MOVE_RIGHT = 7;
    private static final float TURN_STEP = 45.0F;
    private static final int SHOT_HQ = 8;
    private static final int KEY_F9 = 67;

    /** The button being held down, so that holding it keeps the camera going */
    private GuiButton held;
    /** True while the world itself is being dragged with the mouse */
    private boolean dragging;
    private int lastMouseX;
    private int lastMouseY;
    private long lastFrame;

    public GuiOrthoCamera()
    {
        OrthoCamera.reset();
    }

    public void initGui()
    {
        OrthoCamera.enabled = true;
        this.held = null;
        this.dragging = false;
        this.lastFrame = System.nanoTime();
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(BACK, 4, 4, 20, 20, "X"));
        this.buttonList.add(new TiltSlider(this.width - 124, 4));

        int bottom = this.height - 24;
        this.buttonList.add(new GuiButton(TURN_LEFT, this.width / 2 - 103, bottom, 20, 20, "<"));
        this.buttonList.add(new GuiButton(SHOT, this.width / 2 - 81, bottom, 80, 20, "Screenshot"));
        this.buttonList.add(new GuiButton(SHOT_HQ, this.width / 2 + 1, bottom, 80, 20, "HQ Shot (F9)"));
        this.buttonList.add(new GuiButton(TURN_RIGHT, this.width / 2 + 83, bottom, 20, 20, ">"));

        // arrow pad for moving around, bottom right
        int x = this.width - 46;
        int y = this.height - 70;
        this.buttonList.add(new GuiButton(MOVE_UP, x, y, 20, 20, "\u2191"));
        this.buttonList.add(new GuiButton(MOVE_LEFT, x - 21, y + 21, 20, 20, "\u2190"));
        this.buttonList.add(new GuiButton(MOVE_RIGHT, x + 21, y + 21, 20, 20, "\u2192"));
        this.buttonList.add(new GuiButton(MOVE_DOWN, x, y + 42, 20, 20, "\u2193"));
    }

    protected void actionPerformed(GuiButton button) throws IOException
    {
        if (button.id == BACK)
        {
            this.mc.displayGuiScreen((GuiScreen)null);
        }
        else if (button.id == SHOT)
        {
            OrthoCamera.requestShot(1);
        }
        else if (button.id == SHOT_HQ)
        {
            OrthoCamera.requestShot(OrthoCamera.HIGH_QUALITY_SCALE);
        }
        else if (button.id == TURN_LEFT)
        {
            // eight fixed directions
            OrthoCamera.turn(TURN_STEP);
        }
        else if (button.id == TURN_RIGHT)
        {
            OrthoCamera.turn(-TURN_STEP);
        }
        else if (button.id >= MOVE_UP && button.id <= MOVE_RIGHT)
        {
            this.held = button;
            this.apply(button.id, 0.05F);
        }
    }

    private void apply(int id, float seconds)
    {
        switch (id)
        {
            case MOVE_UP:
                OrthoCamera.move(this.mc, 0, 1, seconds);
                break;
            case MOVE_DOWN:
                OrthoCamera.move(this.mc, 0, -1, seconds);
                break;
            case MOVE_LEFT:
                OrthoCamera.move(this.mc, -1, 0, seconds);
                break;
            case MOVE_RIGHT:
                OrthoCamera.move(this.mc, 1, 0, seconds);
                break;
            default:
                break;
        }
    }

    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException
    {
        // a left click that misses every button grabs the world
        if (mouseButton == 0 && !this.isOverButton(mouseX, mouseY))
        {
            this.dragging = true;
            this.lastMouseX = mouseX;
            this.lastMouseY = mouseY;
        }

        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private boolean isOverButton(int mouseX, int mouseY)
    {
        for (GuiButton button : this.buttonList)
        {
            if (mouseX >= button.xPosition && mouseY >= button.yPosition && mouseX < button.xPosition + button.getButtonWidth() && mouseY < button.yPosition + button.getButtonHeight())
            {
                return true;
            }
        }

        return false;
    }

    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick)
    {
        if (this.dragging && clickedMouseButton == 0)
        {
            OrthoCamera.drag(this.mc, mouseX - this.lastMouseX, mouseY - this.lastMouseY, this.height);
            this.lastMouseX = mouseX;
            this.lastMouseY = mouseY;
        }
    }

    protected void mouseReleased(int mouseX, int mouseY, int state)
    {
        if (state == 0)
        {
            this.dragging = false;
        }

        super.mouseReleased(mouseX, mouseY, state);
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        long now = System.nanoTime();
        float seconds = Math.min(0.1F, (float)(now - this.lastFrame) / 1.0E9F);
        this.lastFrame = now;

        if (this.held != null)
        {
            if (net.minecraft.client.controller.ControllerSupport.isButtonDown(0))
            {
                this.apply(this.held.id, seconds);
            }
            else
            {
                this.held = null;
            }
        }

        OrthoCamera.animate(seconds);
        super.drawScreen(mouseX, mouseY, partialTicks);

        // chat is hidden here, so show how the screenshot went
        if (ScreenShotHelper.statusText != null && System.currentTimeMillis() - ScreenShotHelper.statusTime < 3000L)
        {
            this.drawCenteredString(this.fontRendererObj, ScreenShotHelper.statusText, this.width / 2, this.height - 38, 16777215);
        }
    }

    public void handleMouseInput() throws IOException
    {
        super.handleMouseInput();
        int scroll = net.minecraft.client.controller.ControllerSupport.getEventDWheel();

        if (scroll != 0)
        {
            OrthoCamera.zoomBy(scroll);
        }
    }

    protected void keyTyped(char typedChar, int keyCode) throws IOException
    {
        if (keyCode == KEY_F9)
        {
            OrthoCamera.requestShot(OrthoCamera.HIGH_QUALITY_SCALE);
        }
        // Escape, or the same key that opened the camera, goes back
        else if (keyCode == 1 || keyCode == this.mc.gameSettings.keyBindOrtho.getKeyCode())
        {
            this.mc.displayGuiScreen((GuiScreen)null);
        }
    }

    public void onGuiClosed()
    {
        OrthoCamera.enabled = false;
        OrthoCamera.shotRequested = false;
        this.mc.renderGlobal.setDisplayListEntitiesDirty();
    }

    public boolean doesGuiPauseGame()
    {
        return false;
    }

    /** Looks like the sliders in the options menu. 0 is level with the ground, 90 is straight down. */
    private static class TiltSlider extends GuiButton implements net.minecraft.client.controller.ControllerSlider
    {
        private boolean dragging;

        TiltSlider(int x, int y)
        {
            super(100, x, y, 120, 20, "");
            this.updateLabel();
        }

        private void updateLabel()
        {
            this.displayString = OrthoCamera.pitch == OrthoCamera.DEFAULT_PITCH ? "Tilt: DEFAULT" : "Tilt: " + Math.round(OrthoCamera.pitch);
        }

        private void setFromMouse(int mouseX)
        {
            float position = (float)(mouseX - (this.xPosition + 4)) / (float)(this.width - 8);
            float pitch = Math.max(0.0F, Math.min(1.0F, position)) * 90.0F;
            // snap to the true isometric angle when close to it
            OrthoCamera.pitch = Math.abs(pitch - OrthoCamera.DEFAULT_PITCH) < 2.0F ? OrthoCamera.DEFAULT_PITCH : pitch;
            this.updateLabel();
        }

        public void controllerStep(Minecraft mc, int notches)
        {
            float pitch = Math.max(0.0F, Math.min(90.0F, Math.round(OrthoCamera.pitch) + notches));
            // stop on the true isometric angle on the way past
            OrthoCamera.pitch = Math.abs(pitch - OrthoCamera.DEFAULT_PITCH) < 0.5F ? OrthoCamera.DEFAULT_PITCH : pitch;
            this.updateLabel();
        }

        protected int getHoverState(boolean mouseOver)
        {
            return 0;
        }

        protected void mouseDragged(Minecraft mc, int mouseX, int mouseY)
        {
            if (this.visible)
            {
                if (this.dragging)
                {
                    this.setFromMouse(mouseX);
                }

                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                int knob = this.xPosition + (int)(OrthoCamera.pitch / 90.0F * (float)(this.width - 8));
                this.drawTexturedModalRect(knob, this.yPosition, 0, 66, 4, 20);
                this.drawTexturedModalRect(knob + 4, this.yPosition, 196, 66, 4, 20);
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

                this.dragging = true;
                this.setFromMouse(mouseX);
                return true;
            }

            return false;
        }

        public void mouseReleased(int mouseX, int mouseY)
        {
            this.dragging = false;
        }
    }
}
