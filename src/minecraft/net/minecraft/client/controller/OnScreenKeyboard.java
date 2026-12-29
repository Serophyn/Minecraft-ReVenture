package net.minecraft.client.controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenBook;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiEditSign;
import org.lwjgl.input.Keyboard;

/**
 * A keyboard drawn on top of whatever screen is open. It types into that screen
 * the same way a real keyboard would.
 */
public class OnScreenKeyboard
{
    private static final String SECTION = "\u00a7";

    private static final String[] LETTERS = {"1234567890", "qwertyuiop", "asdfghjkl'", "zxcvbnm,./"};
    private static final String[] SYMBOLS = {"1234567890", "!@#$%^&*()", "-_=+[]{}\\|", ";:\"<>?~`'" + SECTION};

    private static final int SHIFT = 1, PAGE = 2, SPACE = 3, BACKSPACE = 4, ENTER = 5;
    private static final int KEY_WIDTH = 22, KEY_HEIGHT = 20, GAP = 2;
    public static final int WIDTH = KEY_WIDTH * 10 + GAP * 9, HEIGHT = KEY_HEIGHT * 5 + GAP * 4;

    private static boolean open, shift, symbols;
    private static int row = 1, column;
    /** Bottom edge of the text box being typed in, so the keyboard can stay clear of it. */
    private static int fieldBottom;
    private static int heldDirection;
    private static long repeatAt;

    public static boolean isOpen()
    {
        return open;
    }

    static void open(int textBoxBottom)
    {
        if (!open)
        {
            open = true;
            shift = false;
            symbols = false;
            row = 1;
            column = 0;
            heldDirection = 0;
        }

        fieldBottom = textBoxBottom;
    }

    static void close()
    {
        open = false;
    }

    // ---------------------------------------------------------------- layout

    private static int top(GuiScreen screen, int screenHeight)
    {
        if (screen instanceof GuiChat)
        {
            // just above the line being typed
            return screenHeight - 18 - HEIGHT;
        }

        int bottomPlace = screenHeight - 6 - HEIGHT;
        return fieldBottom > bottomPlace ? 6 : bottomPlace;
    }

    private static List<List<GuiButton>> keys(GuiScreen screen, int screenWidth, int screenHeight)
    {
        List<List<GuiButton>> rows = new ArrayList<List<GuiButton>>();
        String[] page = symbols ? SYMBOLS : LETTERS;
        int left = (screenWidth - WIDTH) / 2;
        int y = top(screen, screenHeight);

        for (String line : page)
        {
            List<GuiButton> buttons = new ArrayList<GuiButton>();

            for (int i = 0; i < line.length(); ++i)
            {
                String text = line.substring(i, i + 1);

                if (shift && !symbols)
                {
                    text = text.toUpperCase(java.util.Locale.ROOT);
                }

                GuiButton key = new GuiButton(0, left + i * (KEY_WIDTH + GAP), y, KEY_WIDTH, KEY_HEIGHT, text);
                buttons.add(key);
            }

            rows.add(buttons);
            y += KEY_HEIGHT + GAP;
        }

        int[] ids = {SHIFT, PAGE, SPACE, BACKSPACE, ENTER};
        int[] widths = {46, 40, 70, 38, 36};
        String[] labels = {shift ? "SHIFT" : "Shift", symbols ? "ABC" : "?123", "Space", "Del", screen instanceof GuiChat ? "Send" : "Enter"};
        List<GuiButton> buttons = new ArrayList<GuiButton>();
        int x = left;

        for (int i = 0; i < ids.length; ++i)
        {
            buttons.add(new GuiButton(ids[i], x, y, widths[i], KEY_HEIGHT, labels[i]));
            x += widths[i] + GAP;
        }

        rows.add(buttons);
        return rows;
    }

    // ---------------------------------------------------------------- input

    /** The keys with the top left one at 0, 0, for drawing somewhere other than the screen. */
    public static List<List<GuiButton>> layout(GuiScreen screen)
    {
        List<List<GuiButton>> rows = keys(screen, WIDTH, HEIGHT + 100);
        int top = rows.get(0).get(0).yPosition;

        for (List<GuiButton> line : rows)
        {
            for (GuiButton key : line)
            {
                key.yPosition -= top;
            }
        }

        return rows;
    }

    public static void tap(GuiScreen screen, GuiButton key) throws IOException
    {
        press(screen, key);
    }

    static void update(Minecraft mc, GuiScreen screen) throws IOException
    {
        ScaledResolution res = new ScaledResolution(mc);
        List<List<GuiButton>> rows = keys(screen, res.getScaledWidth(), res.getScaledHeight());
        move(rows);
        column = Math.min(column, rows.get(row).size() - 1);

        if (ControllerSupport.pressedNow(ControllerSupport.DOWN))
        {
            GuiButton key = rows.get(row).get(column);

            if (key.enabled)
            {
                key.playPressSound(mc.getSoundHandler());
                press(screen, key);
            }
        }
        else if (ControllerSupport.pressedNow(ControllerSupport.UP))
        {
            type(screen, ' ', Keyboard.KEY_SPACE);
        }
        else if (ControllerSupport.pressedNow(ControllerSupport.LEFT))
        {
            type(screen, '\b', Keyboard.KEY_BACK);
        }
        else if (ControllerSupport.pressedNow(ControllerSupport.LT))
        {
            shift = !shift;
        }
        else if (ControllerSupport.pressedNow(ControllerSupport.LB))
        {
            symbols = !symbols;
        }
        else if (ControllerSupport.pressedNow(ControllerSupport.START))
        {
            enter(screen);
        }
        else if (ControllerSupport.pressedNow(ControllerSupport.RIGHT) || ControllerSupport.pressedNow(ControllerSupport.BACK))
        {
            close();
        }
    }

    private static void press(GuiScreen screen, GuiButton key) throws IOException
    {
        if (key.id == SHIFT)
        {
            shift = !shift;
        }
        else if (key.id == PAGE)
        {
            symbols = !symbols;
        }
        else if (key.id == SPACE)
        {
            type(screen, ' ', Keyboard.KEY_SPACE);
        }
        else if (key.id == BACKSPACE)
        {
            type(screen, '\b', Keyboard.KEY_BACK);
        }
        else if (key.id == ENTER)
        {
            enter(screen);
        }
        else
        {
            type(screen, key.displayString.charAt(0), 0);
        }
    }

    private static void type(GuiScreen screen, char character, int keyCode) throws IOException
    {
        screen.controllerKeyTyped(character, keyCode);
    }

    private static void enter(GuiScreen screen) throws IOException
    {
        // signs and books use Enter to start a new line, so the keyboard stays
        if (!(screen instanceof GuiEditSign) && !(screen instanceof GuiScreenBook))
        {
            close();
        }

        type(screen, '\r', Keyboard.KEY_RETURN);
    }

    /** D-pad or left stick, repeating while held. */
    private static void move(List<List<GuiButton>> rows)
    {
        float x = ControllerSupport.getLeftStickX();
        float y = ControllerSupport.getLeftStickY();
        boolean sideways = Math.abs(x) > Math.abs(y);
        int direction = 0;

        if (ControllerSupport.isControllerButtonDown(ControllerSupport.DPAD_LEFT) || sideways && x < -0.5F) direction = 1;
        else if (ControllerSupport.isControllerButtonDown(ControllerSupport.DPAD_RIGHT) || sideways && x > 0.5F) direction = 2;
        else if (ControllerSupport.isControllerButtonDown(ControllerSupport.DPAD_UP) || !sideways && y < -0.5F) direction = 3;
        else if (ControllerSupport.isControllerButtonDown(ControllerSupport.DPAD_DOWN) || !sideways && y > 0.5F) direction = 4;

        long time = Minecraft.getSystemTime();

        if (direction == 0 || direction == heldDirection && time < repeatAt)
        {
            heldDirection = direction;
            return;
        }

        repeatAt = time + (direction == heldDirection ? 110L : 350L);
        heldDirection = direction;
        column = Math.min(column, rows.get(row).size() - 1);

        if (direction <= 2)
        {
            int count = rows.get(row).size();
            column = (column + (direction == 1 ? count - 1 : 1)) % count;
        }
        else
        {
            // go to whichever key in the next row is closest to straight up or down
            GuiButton from = rows.get(row).get(column);
            int middle = from.xPosition + from.getButtonWidth() / 2;
            row = (row + (direction == 3 ? rows.size() - 1 : 1)) % rows.size();
            int best = Integer.MAX_VALUE;

            for (int i = 0; i < rows.get(row).size(); ++i)
            {
                GuiButton key = rows.get(row).get(i);
                int distance = Math.abs(key.xPosition + key.getButtonWidth() / 2 - middle);

                if (distance < best)
                {
                    best = distance;
                    column = i;
                }
            }
        }
    }

    // ---------------------------------------------------------------- drawing

    static void draw(Minecraft mc, GuiScreen screen, ScaledResolution res)
    {
        List<List<GuiButton>> rows = keys(screen, res.getScaledWidth(), res.getScaledHeight());
        int left = (res.getScaledWidth() - WIDTH) / 2;
        int top = top(screen, res.getScaledHeight());
        Gui.drawRect(left - 4, top - 4, left + WIDTH + 4, top + HEIGHT + 4, -1073741824);

        for (int r = 0; r < rows.size(); ++r)
        {
            for (int c = 0; c < rows.get(r).size(); ++c)
            {
                GuiButton key = rows.get(r).get(c);
                boolean selected = r == row && c == Math.min(column, rows.get(r).size() - 1);
                // pretending the mouse is over a key gives it the usual highlight
                key.drawButton(mc, selected ? key.xPosition + 1 : -1000, selected ? key.yPosition + 1 : -1000);

                int shortcut = key.id == SHIFT ? ControllerSupport.LT : key.id == PAGE ? ControllerSupport.LB : key.id == SPACE ? ControllerSupport.UP : key.id == BACKSPACE ? ControllerSupport.LEFT : key.id == ENTER ? ControllerSupport.START : -1;

                if (shortcut >= 0)
                {
                    ControllerSupport.drawButtonIcon(shortcut, key.xPosition - 1, key.yPosition - 2, 9);
                }
            }
        }
    }
}
