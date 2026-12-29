package net.minecraft.client.gui;

import java.io.IOException;
import java.util.List;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.google.common.collect.Lists;

import net.minecraft.network.play.client.CPacketTabComplete;
import net.minecraft.util.ITabCompleter;
import net.minecraft.util.TabCompleter;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.ITextComponent;

public class GuiChat extends GuiScreen implements ITabCompleter
{
    private static final Logger LOGGER = LogManager.getLogger();
    private String historyBuffer = "";

    /**
     * keeps position of which chat message you will select when you press up, (does not increase for duplicated
     * messages sent immediately after each other)
     */
    private int sentHistoryCursor = -1;
    private TabCompleter tabCompleter;
    private final List<String> suggestions = Lists.<String>newArrayList();
    private int suggestionIndex = 0;
    private int suggestionScroll = 0;
    private boolean controllerKeyboardOpened = false;

    /** Chat entry field */
    protected GuiTextField inputField;

    /**
     * is the text that appears when you press the chat key and the input box appears pre-filled
     */
    private String defaultInputFieldText = "";

    public GuiChat()
    {
    }

    public GuiChat(String defaultText)
    {
        this.defaultInputFieldText = defaultText;
    }

    /**
     * Receives text from the controller keyboard.
     */
    public void setControllerText(String text)
    {
        if (this.inputField != null)
        {
            this.inputField.setText(text);
            this.updateSuggestions();
        }
    }

    /**
     * Adds the buttons (and other controls) to the screen in question. Called when the GUI is displayed and when the
     * window resizes, the buttonList is cleared beforehand.
     */
    public void initGui()
    {
        Keyboard.enableRepeatEvents(true);
        this.sentHistoryCursor = this.mc.ingameGUI.getChatGUI().getSentMessages().size();
        this.inputField = new GuiTextField(0, this.fontRendererObj, 4, this.height - 12, this.width - 4, 12);
        this.inputField.setMaxStringLength(100);
        this.inputField.setEnableBackgroundDrawing(false);
        this.inputField.setFocused(true);
        this.inputField.setText(this.defaultInputFieldText);
        this.inputField.setCanLoseFocus(false);

        this.tabCompleter = new TabCompleter(this.inputField, false)
        {
            @Nullable
            public net.minecraft.util.math.BlockPos getTargetBlockPos()
            {
                // Returns null for standard chat (no specific target block like a command block)
                return null;
            }
        };

        this.updateSuggestions();
    }

    /**
     * Called when the screen is unloaded. Used to disable keyboard repeat events
     */
    public void onGuiClosed()
    {
        Keyboard.enableRepeatEvents(false);
        this.mc.ingameGUI.getChatGUI().resetScroll();
    }

    /**
     * Called from the main game loop to update the screen.
     */
    public void updateScreen()
    {
        this.inputField.updateCursorCounter();
    }

    /**
     * Fired when a key is typed (except F11 which toggles full screen). This is the equivalent of
     * KeyListener.keyTyped(KeyEvent e). Args : character (character on the key), keyCode (lwjgl Keyboard key code)
     */
    protected void keyTyped(char typedChar, int keyCode) throws IOException
    {
        if (this.inputField.getText().startsWith("/"))
        {
            if (keyCode == 15) // Tab: accept the highlighted suggestion
            {
                if (!this.suggestions.isEmpty())
                {
                    this.applySuggestion();
                    this.updateSuggestions();
                }

                return;
            }

            if (!this.suggestions.isEmpty() && (keyCode == 200 || keyCode == 208)) // Up / Down: move the highlight
            {
                int size = this.suggestions.size();
                this.suggestionIndex = (this.suggestionIndex + (keyCode == 200 ? size - 1 : 1)) % size;
                return;
            }
        }

        this.tabCompleter.resetRequested();

        if (keyCode == 15)
        {
            this.tabCompleter.complete();
        }
        else
        {
            this.tabCompleter.resetDidComplete();
        }

        if (keyCode == 1)
        {
            this.mc.displayGuiScreen((GuiScreen)null);
        }
        else if (keyCode != 28 && keyCode != 156)
        {
            if (keyCode == 200)
            {
                this.getSentHistory(-1);
            }
            else if (keyCode == 208)
            {
                this.getSentHistory(1);
            }
            else if (keyCode == 201)
            {
                this.mc.ingameGUI.getChatGUI().scroll(this.mc.ingameGUI.getChatGUI().getLineCount() - 1);
            }
            else if (keyCode == 209)
            {
                this.mc.ingameGUI.getChatGUI().scroll(-this.mc.ingameGUI.getChatGUI().getLineCount() + 1);
            }
            else
            {
                this.inputField.textboxKeyTyped(typedChar, keyCode);
                this.updateSuggestions();
            }
        }
        else
        {
            String s = this.inputField.getText().trim();

            if (!s.isEmpty())
            {
                this.sendChatMessage(s);
            }

            this.mc.displayGuiScreen((GuiScreen)null);
        }
    }

    /**
     * Handles mouse input.
     */
    public void handleMouseInput() throws IOException
    {
        super.handleMouseInput();
        int i = net.minecraft.client.controller.ControllerSupport.getEventDWheel();

        if (i != 0)
        {
            if (i > 1)
            {
                i = 1;
            }

            if (i < -1)
            {
                i = -1;
            }

            if (!isShiftKeyDown())
            {
                i *= 7;
            }

            this.mc.ingameGUI.getChatGUI().scroll(i);
        }
    }

    /**
     * Called when the mouse is clicked. Args : mouseX, mouseY, clickedButton
     */
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException
    {
        if (mouseButton == 0)
        {
            ITextComponent itextcomponent = this.mc.ingameGUI.getChatGUI().getChatComponent(net.minecraft.client.controller.ControllerSupport.getX(), net.minecraft.client.controller.ControllerSupport.getY());

            if (itextcomponent != null && this.handleComponentClick(itextcomponent))
            {
                return;
            }
        }

        this.inputField.mouseClicked(mouseX, mouseY, mouseButton);
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    /**
     * Sets the text of the chat
     */
    protected void setText(String newChatText, boolean shouldOverwrite)
    {
        if (shouldOverwrite)
        {
            this.inputField.setText(newChatText);
        }
        else
        {
            this.inputField.writeText(newChatText);
        }
    }

    /**
     * input is relative and is applied directly to the sentHistoryCursor so -1 is the previous message, 1 is the next
     * message from the current cursor position
     */
    public void getSentHistory(int msgPos)
    {
        int i = this.sentHistoryCursor + msgPos;
        int j = this.mc.ingameGUI.getChatGUI().getSentMessages().size();
        i = MathHelper.clamp_int(i, 0, j);

        if (i != this.sentHistoryCursor)
        {
            if (i == j)
            {
                this.sentHistoryCursor = j;
                this.inputField.setText(this.historyBuffer);
            }
            else
            {
                if (this.sentHistoryCursor == j)
                {
                    this.historyBuffer = this.inputField.getText();
                }

                this.inputField.setText((String)this.mc.ingameGUI.getChatGUI().getSentMessages().get(i));
                this.sentHistoryCursor = i;
            }
        }
    }

    /**
     * Draws the screen and all the components in it.
     */
    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        drawRect(2, this.height - 14, this.width - 2, this.height - 2, Integer.MIN_VALUE);
        this.inputField.drawTextBox();
        this.drawSuggestions();
        ITextComponent itextcomponent = this.mc.ingameGUI.getChatGUI().getChatComponent(net.minecraft.client.controller.ControllerSupport.getX(), net.minecraft.client.controller.ControllerSupport.getY());

        if (itextcomponent != null && itextcomponent.getStyle().getHoverEvent() != null)
        {
            this.handleComponentHover(itextcomponent, mouseX, mouseY);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /**
     * Returns true if this GUI should pause the game when it is displayed in single-player
     */
    public boolean doesGuiPauseGame()
    {
        return false;
    }

    /**
     * Sets the list of tab completions. For command text, the live suggestion box shows whatever the server sends.
     */
    public void setCompletions(String... newCompletions)
    {
        if (this.inputField.getText().startsWith("/"))
        {
            this.receiveSuggestions(newCompletions);
            return;
        }

        this.tabCompleter.setCompletions(newCompletions);
    }

    /** Ask the server what could come next. Only for commands (text starting with a slash). */
    private void updateSuggestions()
    {
        String text = this.inputField.getText();
        String prefix = text.substring(0, Math.min(this.inputField.getCursorPosition(), text.length()));

        if (prefix.startsWith("/") && this.mc.thePlayer != null)
        {
            this.mc.thePlayer.connection.sendPacket(new CPacketTabComplete(prefix, this.tabCompleter.getTargetBlockPos(), false));
        }
        else
        {
            this.suggestions.clear();
        }
    }

    private void receiveSuggestions(String[] matches)
    {
        this.suggestions.clear();
        this.suggestionIndex = 0;
        this.suggestionScroll = 0;

        for (String match : matches)
        {
            if (!match.isEmpty())
            {
                this.suggestions.add(match);
            }
        }
    }

    
    /** Replaces the word being typed with the highlighted suggestion, then adds a space ready for the next argument. */
    private void applySuggestion()
    {
        String choice = this.suggestions.get(this.suggestionIndex);
        int wordStart = this.inputField.getNthWordFromPosWS(-1, this.inputField.getCursorPosition(), false);
        this.inputField.deleteFromCursor(wordStart - this.inputField.getCursorPosition());
        this.inputField.writeText(choice);
        this.inputField.writeText(" ");
        this.suggestions.clear();
    }

    /** The box above the input bar. Highlighted entry is yellow. */
    private void drawSuggestions()
    {
        if (this.suggestions.isEmpty())
        {
            return;
        }

        int shown = Math.min(this.suggestions.size(), 10);

        if (this.suggestionIndex < this.suggestionScroll)
        {
            this.suggestionScroll = this.suggestionIndex;
        }
        else if (this.suggestionIndex >= this.suggestionScroll + shown)
        {
            this.suggestionScroll = this.suggestionIndex - shown + 1;
        }

        int textWidth = 0;

        for (String suggestion : this.suggestions)
        {
            textWidth = Math.max(textWidth, this.fontRendererObj.getStringWidth(suggestion));
        }

        String text = this.inputField.getText();
        int wordStart = Math.min(this.inputField.getNthWordFromPosWS(-1, this.inputField.getCursorPosition(), false), text.length());
        int x = Math.max(4, Math.min(4 + this.fontRendererObj.getStringWidth(text.substring(0, wordStart)), this.width - textWidth - 8));
        int bottom = this.height - 14;
        int top = bottom - shown * 12 - 2;

        drawRect(x - 2, top, x + textWidth + 3, bottom, Integer.MIN_VALUE);

        for (int i = 0; i < shown; ++i)
        {
            int index = this.suggestionScroll + i;
            int color = index == this.suggestionIndex ? 16777045 : 11184810; // yellow / light gray
            this.fontRendererObj.drawStringWithShadow(this.suggestions.get(index), (float)x, (float)(top + 2 + i * 12), color);
        }
    }
}