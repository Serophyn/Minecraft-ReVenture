package net.minecraft.client.gui;

import java.io.IOException;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.vr.VR;

public class GuiVRSettings extends GuiScreen
{
    private final GuiScreen parent;
    private static final String[] PAGES = {"VR Settings", "Display", "Movement", "Hands", "Immersives Settings"};
    private int page;

    public GuiVRSettings(GuiScreen parent)
    {
        this.parent = parent;
    }

    /* Which profile the Hands and Immersives pages show. Starts on the way you're playing */
    private boolean forVr = VR.isActive();
    /* The buttons need rebuilding, once the click that changed them is over */
    private boolean stale;

    public void initGui()
    {
        VR.editing = Boolean.valueOf(this.forVr);
        this.buttonList.clear();
        int top = 40;
        this.buttonList.add(new GuiButton(4, this.width / 2 - 100, this.height - 26, I18n.format("gui.done", new Object[0])));

        if (this.page == 0)
        {
            boolean wanted = VR.isEnabled();
            this.add(0, 0, top, "VR: " + onOff(wanted) + (wanted == VR.isActive() ? "" : " (restart)"));
            this.add(1, 1, top, "Recenter View");

            for (int i = 1; i < PAGES.length; ++i)
            {
                this.buttonList.add(new GuiButton(100 + i, this.width / 2 - 100, top + 8 + i * 24, PAGES[i]));
            }
        }
        else if (this.page == 1)
        {
            this.grid(top, new int[] {2, 3, 26, 27, 10, 28, 11, 25, 34, 35}, new String[] {"Screen Size: " + VR.sizeName(), "Screen Distance: " + VR.distanceName(),
                "HUD Opacity: " + VR.opacityName(), "Motion Comfort: " + VR.vignetteName(), "Crosshair: " + onOff(VR.showCrosshair()),
                "Crosshair Size: " + VR.crosshairSizeName(), "Pointer Line: " + onOff(VR.showPointer()), "Block Outline: " + onOff(VR.showOutline()),
                "HUD Height: " + VR.hudHeightName(), "HUD Follows: " + (VR.hudFollowsHead() ? "Head" : "Body")});

            if (VR.canChangeResolution())
            {
                this.addResolutionSlider(top + 5 * 24);
            }
        }
        else if (this.page == 2)
        {
            this.grid(top, new int[] {5, 6, 9, 7, 22, 23, 36, 37}, new String[] {"Movement: " + (VR.teleporting() ? "Teleport" : "Walk"), "Walk Toward: " + VR.walkDirectionName(),
                "Walk Speed: " + VR.walkSpeedName(), "Turning: " + VR.turningName(), "Duck to Sneak: " + VR.duckName(), "Hop to Jump: " + VR.hopName(),
                "Your Size: " + VR.scaleName(), "Play Style: " + (VR.seated() ? "Seated" : "Standing")});
        }
        else if (this.page == 3)
        {
            this.grid(top, new int[] {8, 42, 20, 24, 29, 38, 39, 40, 41, 43}, new String[] {"Motion Controls: " + onOff(VR.gestures()), "Hold to Interact: " + onOff(VR.holdToInteract()),
                "Mining Strength: " + VR.miningName(), "Hand Climbing: " + onOff(VR.handClimbing()), "Wrist Inventory: " + onOff(VR.wristInventory()),
                "Aim Angle: " + VR.aimAngleName(), "VR Players: " + VR.bodyStyleName(false), "Your Body: " + VR.bodyStyleName(true), "Spyglass Angle: " + VR.spyglassAngleName(), "First Person Body: " + onOff(VR.firstPersonBody())});
        }
        else
        {
            String[] names = {"Click Blocks", "Crafting", "Furnace", "Brewing", "Chests", "Hoppers etc", "Anvil", "Enchanting", "Beacon",
                "Doors+Buttons", "Levers", "Petting", "Floating", "Highlight", "Hand Touch", "Open Menus"};
            boolean[] values = {VR.enabled("blockClicks"), VR.enabled("im_craft"), VR.enabled("im_furnace"), VR.enabled("im_brew"),
                VR.enabled("im_chest"), VR.enabled("im_storage"), VR.enabled("im_anvil"), VR.enabled("im_enchant"), VR.enabled("im_beacon"), VR.enabled("im_doors"),
                VR.enabled("im_levers"), VR.enabled("im_pet"), VR.floatingItems(), VR.squareHighlight(), VR.handTouch(), VR.enabled("im_menus")};
            int[] ids = {50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 32, 33, 31, 62};

            for (int i = 0; i < ids.length; ++i)
            {
                this.third(ids[i], i + 1, top, names[i] + ": " + onOff(values[i]));
            }

            this.third(21, 0, top, "Use: " + VR.quickHandsName());
            this.third(30, ids.length + 1, top, "Place: " + VR.quickAmountName());
        }

        if (this.page >= 3)
        {
            this.buttonList.add(new GuiButton(90, this.width / 2 - 155, this.height - 50, 310, 20, "Settings for: " + (this.forVr ? "VR" : "Flat Screen")
                    + (this.forVr == VR.isActive() ? " (playing now)" : "")));
        }

        VR.editing = null;
    }

    private void addResolutionSlider(int y)
    {
        GuiSlider slider = new GuiSlider(new GuiPageButtonList.GuiResponder()
        {
            public void setEntryValue(int id, boolean value)
            {
            }

            public void setEntryValue(int id, float value)
            {
                VR.setResolution(Math.round(value / 5.0F) * 5);
            }

            public void setEntryValue(int id, String value)
            {
            }
        }, 44, this.width / 2 - 155, y, "VR Resolution", 25.0F, (float)VR.maxResolution(), (float)VR.resolution(), new GuiSlider.FormatHelper()
        {
            public String getText(int id, String name, float value)
            {
                return name + ": " + VR.resolutionText(Math.round(value / 5.0F) * 5);
            }
        });
        slider.width = 310;
        this.buttonList.add(slider);
    }

    private static String onOff(boolean on)
    {
        return on ? "\u00a7aON" : "\u00a7cOFF";
    }

    /** A button in the left (even) or right (odd) column, two to a row. */
    private void add(int id, int place, int top, String label)
    {
        this.buttonList.add(new GuiButton(id, this.width / 2 + (place % 2 == 0 ? -155 : 5), top + place / 2 * 24, 150, 20, label));
    }

    private void third(int id, int place, int top, String label)
    {
        this.buttonList.add(new GuiButton(id, this.width / 2 - 155 + place % 3 * 105, top + place / 3 * 21, 100, 20, label));
    }

    private void grid(int top, int[] ids, String[] labels)
    {
        for (int i = 0; i < ids.length; ++i)
        {
            this.add(ids[i], i, top, labels[i]);
        }
    }

    protected void actionPerformed(GuiButton button) throws IOException
    {
        if (button instanceof GuiSlider)
        {
            /* Rebuilding the buttons now would drop the drag */
            return;
        }

        VR.editing = Boolean.valueOf(this.forVr);
        String[] types = {"blockClicks", "im_craft", "im_furnace", "im_brew", "im_chest", "im_storage", "im_anvil", "im_enchant", "im_beacon", "im_doors", "im_levers", "im_pet", "im_menus"};

        if (button.id >= 50 && button.id < 50 + types.length)
        {
            VR.toggle(types[button.id - 50]);
        }
        else if (button.id == 90)
        {
            this.forVr = !this.forVr;
        }
        else if (button.id == 21)
        {
            VR.toggleImmersives();
        }
        else
        {
            this.change(button);

            if (this.mc.currentScreen != this)
            {
                VR.editing = null;
                return;
            }
        }

        VR.editing = null;
        this.stale = true;
    }

    private void change(GuiButton button)
    {
        if (button.id == 0)
        {
            VR.toggleEnabled();
        }
        else if (button.id == 1)
        {
            VR.recenter();
        }
        else if (button.id == 2)
        {
            VR.cycleSize();
        }
        else if (button.id == 3)
        {
            VR.cycleDistance();
        }
        else if (button.id == 5)
        {
            VR.toggleTeleport();
        }
        else if (button.id == 6)
        {
            VR.toggleWalkDirection();
        }
        else if (button.id == 7)
        {
            VR.cycleTurning();
        }
        else if (button.id == 8)
        {
            VR.toggleGestures();
        }
        else if (button.id == 9)
        {
            VR.cycleWalkSpeed();
        }
        else if (button.id == 10)
        {
            VR.toggleCrosshair();
        }
        else if (button.id == 11)
        {
            VR.togglePointer();
        }
        else if (button.id == 4)
        {
            if (this.page == 0)
            {
                this.mc.displayGuiScreen(this.parent);
                return;
            }

            this.page = 0;
        }
        else if (button.id > 100)
        {
            this.page = button.id - 100;
        }
        else if (button.id == 32)
        {
            VR.toggle("floating");
        }
        else if (button.id == 33)
        {
            VR.toggle("highlight");
        }
        else if (button.id == 42)
        {
            VR.toggle("holdInteract");
        }
        else if (button.id == 43)
        {
            VR.toggleFirstPersonBody();
        }
        else if (button.id == 41)
        {
            VR.cycle("spyAngle", 0);
        }
        else if (button.id == 39 || button.id == 40)
        {
            VR.cycleBodyStyle(button.id == 40);
        }
        else if (button.id == 38)
        {
            VR.cycleAimAngle();
        }
        else if (button.id == 20)
        {
            VR.cycle("mining", 1);
        }
        else if (button.id == 22)
        {
            VR.cycle("duck", 2);
        }
        else if (button.id == 23)
        {
            VR.cycle("hop", 2);
        }
        else if (button.id == 24)
        {
            VR.toggle("climb");
        }
        else if (button.id == 25)
        {
            VR.toggle("outline");
        }
        else if (button.id == 26)
        {
            VR.cycle("hudOpacity", 0);
        }
        else if (button.id == 27)
        {
            VR.cycle("vignette", 0);
        }
        else if (button.id == 28)
        {
            VR.cycle("crosshairSize", 1);
        }
        else if (button.id == 30)
        {
            VR.cycle("quickAmount", 0);
        }
        else if (button.id == 31)
        {
            VR.toggle("touch");
        }
        else if (button.id == 34)
        {
            VR.cycle("hudHeight", 0);
        }
        else if (button.id == 35)
        {
            VR.toggle("hudHead");
        }
        else if (button.id == 36)
        {
            VR.cycle("scale", 1);
            VR.recenter();
        }
        else if (button.id == 37)
        {
            VR.toggle("standing");
            VR.recenter();
        }
        else if (button.id == 29)
        {
            VR.toggle("wrist");
        }
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        if (this.stale)
        {
            this.stale = false;
            this.initGui();
        }

        this.drawDefaultBackground();
        drawRect(this.width / 2 - 165, 6, this.width / 2 + 165, this.height - 2, 0x70000000);
        this.drawCenteredString(this.fontRendererObj, PAGES[this.page], this.width / 2, 12, 0xFFFF55);
        this.drawCenteredString(this.fontRendererObj, this.page >= 3 ? "VR and flat screen keep separate choices" : "ReVenture", this.width / 2, 25, 0x999999);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
