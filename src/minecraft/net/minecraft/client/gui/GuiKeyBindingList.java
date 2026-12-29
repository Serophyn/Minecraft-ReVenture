package net.minecraft.client.gui;

import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.text.TextFormatting;
import org.apache.commons.lang3.ArrayUtils;

public class GuiKeyBindingList extends GuiListExtended
{
    private final GuiControls controlsScreen;
    private final Minecraft mc;
    private final GuiListExtended.IGuiListEntry[] listEntries;
    private int maxListLabelWidth;

    public GuiKeyBindingList(GuiControls controls, Minecraft mcIn)
    {
        super(mcIn, controls.width + 45, controls.height, 28, controls.height - 32, 20);
        this.controlsScreen = controls;
        this.mc = mcIn;
        KeyBinding[] akeybinding = (KeyBinding[])ArrayUtils.clone(mcIn.gameSettings.keyBindings);
        this.listEntries = new GuiListExtended.IGuiListEntry[akeybinding.length + KeyBinding.getKeybinds().size()];
        Arrays.sort(akeybinding);
        int i = 0;
        String s = null;

        for (KeyBinding keybinding : akeybinding)
        {
            String s1 = keybinding.getKeyCategory();

            if (!s1.equals(s))
            {
                s = s1;
                this.listEntries[i++] = new GuiKeyBindingList.CategoryEntry(s1);
            }

            int j = mcIn.fontRendererObj.getStringWidth(I18n.format(keybinding.getKeyDescription(), new Object[0]));

            if (j > this.maxListLabelWidth)
            {
                this.maxListLabelWidth = j;
            }

            this.listEntries[i++] = new GuiKeyBindingList.KeyEntry(keybinding);
        }
    }

    protected int getSize()
    {
        return this.listEntries.length;
    }

    /**
     * Gets the IGuiListEntry object for the given index
     */
    public GuiListExtended.IGuiListEntry getListEntry(int index)
    {
        return this.listEntries[index];
    }

    protected int getScrollBarX()
    {
        return super.getScrollBarX() + 15;
    }

    /**
     * Gets the width of the list
     */
    public int getListWidth()
    {
        return super.getListWidth() + 32;
    }

    public class CategoryEntry implements GuiListExtended.IGuiListEntry
    {
        private final String labelText;
        private final int labelWidth;

        public CategoryEntry(String name)
        {
            this.labelText = I18n.format(name, new Object[0]);
            this.labelWidth = GuiKeyBindingList.this.mc.fontRendererObj.getStringWidth(this.labelText);
        }

        public void drawEntry(int slotIndex, int x, int y, int listWidth, int slotHeight, int mouseX, int mouseY, boolean isSelected)
        {
            GuiKeyBindingList.this.mc.fontRendererObj.drawString(this.labelText, GuiKeyBindingList.this.mc.currentScreen.width / 2 - this.labelWidth / 2, y + slotHeight - GuiKeyBindingList.this.mc.fontRendererObj.FONT_HEIGHT - 1, 16777215);
        }

        public boolean mousePressed(int slotIndex, int mouseX, int mouseY, int mouseEvent, int relativeX, int relativeY)
        {
            return false;
        }

        public void mouseReleased(int slotIndex, int x, int y, int mouseEvent, int relativeX, int relativeY)
        {
        }

        public void setSelected(int p_178011_1_, int p_178011_2_, int p_178011_3_)
        {
        }
    }

    public class KeyEntry implements GuiListExtended.IGuiListEntry
    {
        private final KeyBinding keybinding;
        private final String keyDesc;
        private final GuiButton btnChangeKeyBinding;
        private final GuiButton btnReset;

        private KeyEntry(KeyBinding name)
        {
            this.keybinding = name;
            this.keyDesc = I18n.format(name.getKeyDescription(), new Object[0]);
            this.btnChangeKeyBinding = new GuiButton(0, 0, 0, 75, 20, I18n.format(name.getKeyDescription(), new Object[0]));
            this.btnReset = new GuiButton(0, 0, 0, 50, 20, I18n.format("controls.reset", new Object[0]));
        }

        public void drawEntry(int slotIndex, int x, int y, int listWidth, int slotHeight, int mouseX, int mouseY, boolean isSelected)
        {
            boolean flag = GuiKeyBindingList.this.controlsScreen.buttonId == this.keybinding;
            GuiKeyBindingList.this.mc.fontRendererObj.drawString(this.keyDesc, x + 90 - GuiKeyBindingList.this.maxListLabelWidth, y + slotHeight / 2 - GuiKeyBindingList.this.mc.fontRendererObj.FONT_HEIGHT / 2, 16777215);
            this.btnReset.xPosition = x + 190;
            this.btnReset.yPosition = y;
            this.btnReset.enabled = this.keybinding.getKeyCode() != this.keybinding.getKeyCodeDefault();
            this.btnReset.drawButton(GuiKeyBindingList.this.mc, mouseX, mouseY);
            this.btnChangeKeyBinding.xPosition = x + 105;
            this.btnChangeKeyBinding.yPosition = y;
            this.btnChangeKeyBinding.displayString = GameSettings.getKeyDisplayString(this.keybinding.getKeyCode());
            boolean flag1 = false;

            if (this.keybinding.getKeyCode() != 0)
            {
                for (KeyBinding keybinding : GuiKeyBindingList.this.mc.gameSettings.keyBindings)
                {
                    if (keybinding != this.keybinding && keybinding.getKeyCode() == this.keybinding.getKeyCode())
                    {
                        flag1 = true;
                        break;
                    }
                }
            }

            if (GuiKeyBindingList.this.controlsScreen.vrMode)
            {
                this.drawVrEntry(mouseX, mouseY, flag);
                return;
            }

            if (GuiKeyBindingList.this.controlsScreen.controllerMode)
            {
                this.drawControllerEntry(x, y, mouseX, mouseY, flag);
                return;
            }

            if (flag)
            {
                this.btnChangeKeyBinding.displayString = TextFormatting.WHITE + "> " + TextFormatting.YELLOW + this.btnChangeKeyBinding.displayString + TextFormatting.WHITE + " <";
            }
            else if (flag1)
            {
                this.btnChangeKeyBinding.displayString = TextFormatting.RED + this.btnChangeKeyBinding.displayString;
            }

            this.btnChangeKeyBinding.drawButton(GuiKeyBindingList.this.mc, mouseX, mouseY);
        }

        private void drawVrEntry(int mouseX, int mouseY, boolean waiting)
        {
            String key = this.keybinding.getKeyDescription();
            int input = net.minecraft.client.vr.VR.bind(key);
            boolean walking = this.keybinding == GuiKeyBindingList.this.mc.gameSettings.keyBindForward || this.keybinding == GuiKeyBindingList.this.mc.gameSettings.keyBindBack || this.keybinding == GuiKeyBindingList.this.mc.gameSettings.keyBindLeft || this.keybinding == GuiKeyBindingList.this.mc.gameSettings.keyBindRight;
            boolean clash = false;

            for (KeyBinding other : GuiKeyBindingList.this.mc.gameSettings.keyBindings)
            {
                clash |= input >= 0 && other != this.keybinding && net.minecraft.client.vr.VR.bind(other.getKeyDescription()) == input;
            }

            this.btnReset.enabled = !net.minecraft.client.vr.VR.isDefaultBind(key);
            this.btnReset.drawButton(GuiKeyBindingList.this.mc, mouseX, mouseY);
            this.btnChangeKeyBinding.displayString = waiting ? TextFormatting.YELLOW + "Press..." : (input >= 0 ? (clash ? TextFormatting.RED : "") + net.minecraft.client.controller.ControllerSupport.VR_INPUTS[input].replace("Right ", "R ").replace("Left ", "L ").replace(" Click", "") : (walking ? "L Stick" : "NONE"));
            this.btnChangeKeyBinding.drawButton(GuiKeyBindingList.this.mc, mouseX, mouseY);
        }

        private void drawControllerEntry(int x, int y, int mouseX, int mouseY, boolean waiting)
        {
            int button = net.minecraft.client.controller.ControllerSupport.getButton(this.keybinding);
            boolean walking = this.keybinding == GuiKeyBindingList.this.mc.gameSettings.keyBindForward || this.keybinding == GuiKeyBindingList.this.mc.gameSettings.keyBindBack || this.keybinding == GuiKeyBindingList.this.mc.gameSettings.keyBindLeft || this.keybinding == GuiKeyBindingList.this.mc.gameSettings.keyBindRight;
            boolean clash = false;

            for (KeyBinding other : GuiKeyBindingList.this.mc.gameSettings.keyBindings)
            {
                clash |= button >= 0 && other != this.keybinding && net.minecraft.client.controller.ControllerSupport.getButton(other) == button;
            }

            this.btnReset.enabled = !net.minecraft.client.controller.ControllerSupport.isDefault(this.keybinding);
            this.btnReset.drawButton(GuiKeyBindingList.this.mc, mouseX, mouseY);
            this.btnChangeKeyBinding.displayString = waiting ? TextFormatting.YELLOW + "Press..." : (button < 0 && !walking ? "NONE" : "");
            this.btnChangeKeyBinding.drawButton(GuiKeyBindingList.this.mc, mouseX, mouseY);

            if (!waiting && button >= 0)
            {
                net.minecraft.client.controller.ControllerSupport.drawButtonIcon(button, x + 105 + 29, y + 1, 18);

                if (clash)
                {
                    GuiKeyBindingList.this.mc.fontRendererObj.drawStringWithShadow(TextFormatting.RED + "!", (float)(x + 105 + 64), (float)(y + 6), 16777215);
                }
            }
            else if (!waiting && walking)
            {
                net.minecraft.client.controller.ControllerSupport.drawStickIcon(x + 105 + 29, y + 1, 18);
            }
        }

        public boolean mousePressed(int slotIndex, int mouseX, int mouseY, int mouseEvent, int relativeX, int relativeY)
        {
            if (this.btnChangeKeyBinding.mousePressed(GuiKeyBindingList.this.mc, mouseX, mouseY))
            {
                GuiKeyBindingList.this.controlsScreen.buttonId = this.keybinding;
                return true;
            }
            else if (this.btnReset.mousePressed(GuiKeyBindingList.this.mc, mouseX, mouseY) && GuiKeyBindingList.this.controlsScreen.vrMode)
            {
                net.minecraft.client.vr.VR.resetBind(this.keybinding.getKeyDescription());
                return true;
            }
            else if (this.btnReset.mousePressed(GuiKeyBindingList.this.mc, mouseX, mouseY) && GuiKeyBindingList.this.controlsScreen.controllerMode)
            {
                net.minecraft.client.controller.ControllerSupport.resetButton(this.keybinding);
                return true;
            }
            else if (this.btnReset.mousePressed(GuiKeyBindingList.this.mc, mouseX, mouseY))
            {
                GuiKeyBindingList.this.mc.gameSettings.setOptionKeyBinding(this.keybinding, this.keybinding.getKeyCodeDefault());
                KeyBinding.resetKeyBindingArrayAndHash();
                return true;
            }
            else
            {
                return false;
            }
        }

        public void mouseReleased(int slotIndex, int x, int y, int mouseEvent, int relativeX, int relativeY)
        {
            this.btnChangeKeyBinding.mouseReleased(x, y);
            this.btnReset.mouseReleased(x, y);
        }

        public void setSelected(int p_178011_1_, int p_178011_2_, int p_178011_3_)
        {
        }
    }
    public int getControllerKeyEntryCount()
    {
        int count = 0;

        for (GuiListExtended.IGuiListEntry entry : this.listEntries)
        {
            if (entry instanceof GuiKeyBindingList.KeyEntry)
            {
                ++count;
            }
        }

        return count;
    }

    private int getControllerListIndex(int ordinal)
    {
        int count = 0;

        for (int i = 0; i < this.listEntries.length; ++i)
        {
            if (this.listEntries[i] instanceof GuiKeyBindingList.KeyEntry)
            {
                if (count == ordinal)
                {
                    return i;
                }

                ++count;
            }
        }

        return -1;
    }

    public void controllerEnsureVisible(int ordinal)
    {
        int index = this.getControllerListIndex(ordinal);

        if (index < 0)
        {
            return;
        }

        int rowTop = this.top + 4
                - (int)this.amountScrolled
                + index * this.slotHeight
                + this.headerPadding;

        if (rowTop < this.top + 4)
        {
            this.scrollBy(rowTop - (this.top + 4));
        }
        else if (rowTop + this.slotHeight - 4 > this.bottom - 4)
        {
            this.scrollBy(
                    rowTop + this.slotHeight - 4 - (this.bottom - 4));
        }
    }

    public GuiButton getControllerButton(int ordinal, int buttonIndex)
    {
        int index = this.getControllerListIndex(ordinal);

        if (index < 0 || !(this.listEntries[index] instanceof GuiKeyBindingList.KeyEntry))
        {
            return null;
        }

        GuiKeyBindingList.KeyEntry entry =
                (GuiKeyBindingList.KeyEntry)this.listEntries[index];

        return buttonIndex == 0
                ? entry.btnChangeKeyBinding
                : entry.btnReset;
    }

    public int getControllerButtonX(int buttonIndex)
    {
        int rowX = this.left + this.width / 2
                - this.getListWidth() / 2 + 2;

        return buttonIndex == 0
                ? rowX + 105 + 37
                : rowX + 190 + 25;
    }

    public int getControllerButtonY(int ordinal)
    {
        int index = this.getControllerListIndex(ordinal);

        if (index < 0)
        {
            return this.top + 10;
        }

        return this.top + 4
                - (int)this.amountScrolled
                + index * this.slotHeight
                + this.headerPadding + 10;
    }
}
