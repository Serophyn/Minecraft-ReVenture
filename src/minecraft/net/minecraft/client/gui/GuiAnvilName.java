package net.minecraft.client.gui;

import io.netty.buffer.Unpooled;
import java.io.IOException;
import net.minecraft.client.resources.I18n;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.tileentity.TileEntityAnvil;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.input.Keyboard;

/** Just a name box, for renaming what's lying on an anvil without opening its menu. */
public class GuiAnvilName extends GuiScreen
{
    private final BlockPos pos;
    private final String start;
    private GuiTextField field;

    public GuiAnvilName(BlockPos pos, String start)
    {
        this.pos = pos;
        this.start = start;
    }

    public void initGui()
    {
        Keyboard.enableRepeatEvents(true);
        String typed = this.field == null ? this.start : this.field.getText();
        this.field = new GuiTextField(0, this.fontRendererObj, this.width / 2 - 100, 40, 200, 20);
        this.field.setMaxStringLength(30);
        this.field.setText(typed);
        this.field.setFocused(true);
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(1, this.width / 2 - 100, 66, I18n.format("gui.done", new Object[0])));
    }

    public void onGuiClosed()
    {
        Keyboard.enableRepeatEvents(false);
    }

    public boolean doesGuiPauseGame()
    {
        return false;
    }

    private void confirm()
    {
        PacketBuffer data = new PacketBuffer(Unpooled.buffer());
        data.writeBlockPos(this.pos);
        data.writeByte(3);
        data.writeString(this.field.getText());
        this.mc.getConnection().sendPacket(new CPacketCustomPayload(TileEntityAnvil.CHANNEL, data));
        this.mc.displayGuiScreen((GuiScreen)null);
    }

    protected void actionPerformed(GuiButton button) throws IOException
    {
        this.confirm();
    }

    protected void keyTyped(char typedChar, int keyCode) throws IOException
    {
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER)
        {
            this.confirm();
        }
        else if (!this.field.textboxKeyTyped(typedChar, keyCode))
        {
            super.keyTyped(typedChar, keyCode);
        }
    }

    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException
    {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        this.field.mouseClicked(mouseX, mouseY, mouseButton);
    }

    public void updateScreen()
    {
        this.field.updateCursorCounter();
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        this.drawDefaultBackground();
        this.drawCenteredString(this.fontRendererObj, "Name this item", this.width / 2, 24, 0xFFFFFF);
        this.field.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
