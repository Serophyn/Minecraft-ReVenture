
package net.minecraft.client.controller;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.lwjgl.input.Controller;
import org.lwjgl.input.Controllers;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

import net.minecraft.client.Freecam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiControls;
import net.minecraft.client.gui.GuiKeyBindingList;
import net.minecraft.client.gui.GuiListWorldSelection;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptionsRowList;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraft.client.gui.GuiWorldSelection;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.gui.inventory.GuiEditSign;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemSpyglass;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;

/**
 * Gamepad support. Uses the controller API that ships with LWJGL 2.
 *
 * In game: left stick moves, right stick looks, buttons press whatever they are bound to
 * in the Key Binds menu. In menus: left stick moves the mouse cursor.
 */
public class ControllerSupport
{
    public static final int DOWN = 0, RIGHT = 1, LEFT = 2, UP = 3,
            LB = 4, RB = 5, LT = 6, RT = 7, BACK = 8, START = 9;
    public static final int LS = 10, RS = 11, DPAD_UP = 12, DPAD_DOWN = 13,
            DPAD_LEFT = 14, DPAD_RIGHT = 15, GUIDE = 16, TOUCHPAD = 17;

    private static final int COUNT = 18;

    private static final String[] ICON_NAMES =
    {
        "down_button", "right_button", "left_button", "up_button",
        "left_bumper", "right_bumper", "left_trigger", "right_trigger",
        "back_button", "start_button", "left_stick_button", "right_stick_button",
        "dpad_up", "dpad_down", "dpad_left", "dpad_right",
        "guide_button", "touchpad"
    };

    private static final String[] STYLES =
    {
        "auto", "x360", "xone", "ps3", "ps4", "ps5",
        "psvita", "switch", "wii_u", "wii_u_edition", "stadia", "steam"
    };

    private static final String[] STYLE_NAMES =
    {
        "Auto", "Xbox 360", "Xbox One", "PS3", "PS4", "PS5",
        "PS Vita", "Switch", "Wii U", "Wii U Ed.", "Stadia", "Steam"
    };

    private static final float[] LOOK_SPEEDS =
    {
        90.0F, 140.0F, 200.0F, 270.0F, 360.0F
    };

    private static final String[] LOOK_NAMES =
    {
        "Very slow", "Slow", "Normal", "Fast", "Very fast"
    };

    private static final int XINPUT = 0, SONY = 1, SWITCH = 2;

    private static final int[][] LAYOUTS =
    {
        {DOWN, RIGHT, LEFT, UP, LB, RB, BACK, START, LS, RS, GUIDE},
        {LEFT, DOWN, RIGHT, UP, LB, RB, LT, RT, BACK, START, LS, RS, GUIDE, TOUCHPAD},
        {DOWN, RIGHT, LEFT, UP, LB, RB, LT, RT, BACK, START, LS, RS, GUIDE}
    };

    private static boolean initDone;
    private static boolean available;
    private static Controller pad;
    private static int padType = XINPUT;
    private static String padStyle = "x360";

    private static int styleChoice = 0;
    private static int lookChoice = 2;

    private static final Map<String, Integer> CUSTOM = new HashMap<String, Integer>();

    private static final boolean[] now = new boolean[COUNT];
    private static final boolean[] last = new boolean[COUNT];
    private static final boolean[] ignored = new boolean[COUNT];

    private static float leftX, leftY, rightX, rightY;

    private static boolean usingPad;
    private static boolean sneakToggle;
    private static boolean sprintLatch;

    private static long lastFrame;
    private static long noticeUntil;
    private static long nextScroll;

    private static GuiScreen lastScreen;
    private static int selectedGuiButton = -1;
    private static int controllerWorldIndex = -1;
    /** The server row the d-pad is on, or -1 when it is not in the server list. */
    private static int controllerServerIndex = -1;
    /** The slider being adjusted with left and right, if any. */
    private static GuiButton grabbedSlider;
    private static int sliderDirection, sliderRepeats;
    private static long sliderRepeatAt;
    private static int controllerKeyEntry = -1;
    private static int controllerKeyButton = 0;

    private static float cursorX, cursorY;
    private static int seenX, seenY;

    private static boolean synthetic, shiftHeld;
    private static int eventX, eventY, eventButton = -1, eventWheel;
    private static boolean eventState;

    private static final boolean[] virtualHeld = new boolean[2];

    // ---------------------------------------------------------------- setup

    private static void init(Minecraft mc)
    {
        initDone = true;
        load(mc);

        java.io.PrintStream oldErr = System.err;

        try
        {
            System.setErr(new java.io.PrintStream(new java.io.OutputStream()
            {
                public void write(int b)
                {
                }
            }));

            Controllers.create();
            available = true;
        }
        catch (Throwable t)
        {
            System.out.println("Controller support unavailable: " + t);
        }
        finally
        {
            System.setErr(oldErr);
        }
    }

    private static File file(Minecraft mc)
    {
        return new File(mc.mcDataDir, "controller.txt");
    }

    private static void load(Minecraft mc)
    {
        if (!file(mc).isFile())
        {
            return;
        }

        try
        {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file(mc)), "UTF-8"));

            try
            {
                String line;

                while ((line = in.readLine()) != null)
                {
                    String[] parts = line.split(":");

                    try
                    {
                        if (parts.length == 2 && parts[0].equals("icons"))
                        {
                            for (int i = 0; i < STYLES.length; ++i)
                            {
                                if (STYLES[i].equals(parts[1]))
                                {
                                    styleChoice = i;
                                }
                            }
                        }
                        else if (parts.length == 2 && parts[0].equals("look"))
                        {
                            lookChoice = Math.max(0,
                                    Math.min(LOOK_SPEEDS.length - 1,
                                            Integer.parseInt(parts[1])));
                        }
                        else if (parts.length == 3 && parts[0].equals("bind"))
                        {
                            CUSTOM.put(parts[1], Integer.valueOf(parts[2]));
                        }
                    }
                    catch (NumberFormatException e)
                    {
                    }
                }
            }
            finally
            {
                in.close();
            }
        }
        catch (Exception e)
        {
            System.out.println("Could not read controller.txt: " + e);
        }
    }

    private static void save()
    {
        try
        {
            PrintWriter out = new PrintWriter(
                    new OutputStreamWriter(
                            new FileOutputStream(file(Minecraft.getMinecraft())),
                            "UTF-8"));

            out.println("icons:" + STYLES[styleChoice]);
            out.println("look:" + lookChoice);

            for (Map.Entry<String, Integer> entry : CUSTOM.entrySet())
            {
                out.println("bind:" + entry.getKey() + ":" + entry.getValue());
            }

            out.close();
        }
        catch (Exception e)
        {
            System.out.println("Could not save controller.txt: " + e);
        }
    }

    // ---------------------------------------------------------------- bindings and options

    private static int defaultButton(String key)
    {
        if (key.equals("key.jump")) return DOWN;
        if (key.equals("key.drop")) return RIGHT;
        if (key.equals("key.swapHands")) return LEFT;
        if (key.equals("key.inventory")) return UP;
        if (key.equals("key.attack")) return RT;
        if (key.equals("key.use")) return LT;
        if (key.equals("key.sprint")) return LS;
        if (key.equals("key.sneak")) return RS;
        if (key.equals("key.togglePerspective")) return DPAD_UP;
        if (key.equals("key.voice")) return DPAD_DOWN;
        if (key.equals("key.pickItem")) return DPAD_LEFT;
        if (key.equals("key.chat")) return DPAD_RIGHT;
        if (key.equals("key.playerlist")) return BACK;

        return -1;
    }

    public static int getButton(KeyBinding binding)
    {
        Integer custom = CUSTOM.get(binding.getKeyDescription());
        return custom != null ? custom.intValue() : defaultButton(binding.getKeyDescription());
    }

    public static void setButton(KeyBinding binding, int button)
    {
        if (button == defaultButton(binding.getKeyDescription()))
        {
            CUSTOM.remove(binding.getKeyDescription());
        }
        else
        {
            CUSTOM.put(binding.getKeyDescription(), Integer.valueOf(button));
        }

        save();
    }

    public static boolean isDefault(KeyBinding binding)
    {
        return getButton(binding) == defaultButton(binding.getKeyDescription());
    }

    public static void resetButton(KeyBinding binding)
    {
        setButton(binding, defaultButton(binding.getKeyDescription()));
    }

    public static void resetAll()
    {
        CUSTOM.clear();
        save();
    }

    public static boolean allDefault()
    {
        return CUSTOM.isEmpty();
    }

    public static void cycleStyle()
    {
        styleChoice = (styleChoice + 1) % STYLES.length;
        save();
    }

    public static String getStyleName()
    {
        return STYLE_NAMES[styleChoice];
    }

    public static void cycleLookSpeed()
    {
        lookChoice = (lookChoice + 1) % LOOK_SPEEDS.length;
        save();
    }

    public static String getLookSpeedName()
    {
        return LOOK_NAMES[lookChoice];
    }

    public static boolean isUsingController()
    {
        return usingPad;
    }

    public static String getControllerName()
    {
        return pad == null ? null : pad.getName();
    }

    // ---------------------------------------------------------------- icons

    private static String style()
    {
        return styleChoice == 0 ? padStyle : STYLES[styleChoice];
    }

    private static void drawTexture(String name, int x, int y, int size)
    {
        Minecraft.getMinecraft().getTextureManager().bindTexture(
                new ResourceLocation("textures/gui/controller/" + style() + "/" + name + ".png"));

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.enableAlpha();

        Gui.drawModalRectWithCustomSizedTexture(
                x, y, 0.0F, 0.0F, size, size, (float)size, (float)size);
    }

    public static void drawButtonIcon(int button, int x, int y, int size)
    {
        if (button >= 0 && button < COUNT)
        {
            String name = ICON_NAMES[button];

            if (button == TOUCHPAD && !style().equals("ps4") && !style().equals("ps5"))
            {
                name = "unknown";
            }
            else if (now[button] && button != GUIDE)
            {
                name = name + "_pressed";
            }

            drawTexture(name, x, y, size);
        }
    }

    public static void drawStickIcon(int x, int y, int size)
    {
        drawTexture("left_stick", x, y, size);
    }

    public static void drawOverlay(Minecraft mc)
    {
        if (pad == null && !net.minecraft.client.vr.VR.isActive())
        {
            return;
        }

        boolean notice = Minecraft.getSystemTime() < noticeUntil;
        boolean keyboard = mc.currentScreen != null && OnScreenKeyboard.isOpen();

        boolean hints = usingPad && !net.minecraft.client.vr.VR.isActive() && (mc.currentScreen != null
                || mc.thePlayer != null && !mc.gameSettings.hideGUI
                && !mc.gameSettings.showDebugInfo);

        if (!notice && !hints && !keyboard)
        {
            return;
        }

        mc.entityRenderer.setupOverlayRendering();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();

        ScaledResolution res = new ScaledResolution(mc);

        if (notice)
        {
            String text = "Controller: " + (pad == null ? "VR" : pad.getName());
            int width = mc.fontRendererObj.getStringWidth(text) + 28;

            Gui.drawRect(4, 4, 4 + width, 26, -1610612736);
            drawTexture("guide_button", 7, 7, 16);

            mc.fontRendererObj.drawStringWithShadow(text, 27.0F, 11.0F, 16777215);
        }

        if (keyboard && !net.minecraft.client.vr.VR.isActive())
        {
            OnScreenKeyboard.draw(mc, mc.currentScreen, res);
        }
        else if (grabbedSlider != null && mc.currentScreen != null)
        {
            int x = grabbedSlider.xPosition;
            int y = grabbedSlider.yPosition;
            int right = x + grabbedSlider.getButtonWidth();
            int bottom = y + grabbedSlider.getButtonHeight();

            // yellow outline round the slider being changed
            Gui.drawRect(x - 1, y - 1, right + 1, y, -171);
            Gui.drawRect(x - 1, bottom, right + 1, bottom + 1, -171);
            Gui.drawRect(x - 1, y, x, bottom, -171);
            Gui.drawRect(right, y, right + 1, bottom, -171);

            String help = "Left / Right to adjust, A when done";
            int width = mc.fontRendererObj.getStringWidth(help);
            int helpX = (res.getScaledWidth() - width) / 2;
            int helpY = res.getScaledHeight() - 12;
            Gui.drawRect(helpX - 3, helpY - 2, helpX + width + 3, helpY + 10, -1073741824);
            mc.fontRendererObj.drawStringWithShadow(help, (float)helpX, (float)helpY, 16777045);
        }
        else if (hints && mc.currentScreen == null)
        {
            KeyBinding[] bindings =
            {
                mc.gameSettings.keyBindAttack,
                mc.gameSettings.keyBindUseItem,
                mc.gameSettings.keyBindJump,
                mc.gameSettings.keyBindSneak,
                mc.gameSettings.keyBindInventory,
                mc.gameSettings.keyBindDrop
            };

            String[] actions =
            {
                "Attack / Mine", "Use / Place", "Jump",
                "Sneak", "Inventory", "Drop"
            };

            for (int side = 0; side < 2; ++side)
            {
                int widest = 0;

                for (int i = side * 3; i < side * 3 + 3; ++i)
                {
                    widest = Math.max(widest,
                            mc.fontRendererObj.getStringWidth(actions[i]));
                }

                int left = side == 0 ? 4
                        : res.getScaledWidth() - widest - 20;

                int row = res.getScaledHeight() - 14;

                for (int i = side * 3 + 2; i >= side * 3; --i)
                {
                    int button = getButton(bindings[i]);

                    if (button >= 0)
                    {
                        drawTexture(ICON_NAMES[button], left, row, 12);

                        mc.fontRendererObj.drawStringWithShadow(
                                actions[i], (float)(left + 14),
                                (float)(row + 2), 16777215);

                        row -= 14;
                    }
                }
            }
        }
        else if (hints)
        {
            int[] buttons = {DOWN, RIGHT, LEFT, UP};
            String[] labels = {"Click", "Back", "Right click", "Quick move"};

            int y = res.getScaledHeight()
                    - (mc.currentScreen instanceof net.minecraft.client.gui.GuiMainMenu ? 28 : 14);

            int slot = 0;

            for (String label : labels)
            {
                slot = Math.max(slot,
                        mc.fontRendererObj.getStringWidth(label) + 22);
            }

            for (int i = 0; i < buttons.length; ++i)
            {
                int x = i < 2 ? 4 + i * slot
                        : res.getScaledWidth() - (buttons.length - i) * slot;

                drawTexture(ICON_NAMES[buttons[i]], x, y, 12);

                mc.fontRendererObj.drawStringWithShadow(
                        labels[i], (float)(x + 14), (float)(y + 2), 16777215);
            }
        }

        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // ---------------------------------------------------------------- reading the pad

    private static void choosePad()
    {
        for (int i = 0; i < Controllers.getControllerCount(); ++i)
        {
            Controller candidate = Controllers.getController(i);

            if (candidate == pad
                    || candidate.getButtonCount() < 8
                    || candidate.getAxisCount() < 2)
            {
                continue;
            }

            boolean pressed = false;

            for (int b = 0; b < candidate.getButtonCount() && b < 10; ++b)
            {
                pressed |= candidate.isButtonPressed(b);
            }

            if (pad == null || pressed)
            {
                usePad(candidate);
            }
        }
    }

    private static void usePad(Controller controller)
    {
        pad = controller;

        String name = controller.getName().toLowerCase(Locale.ROOT);

        padType = XINPUT;
        padStyle = "x360";

        if (name.contains("xbox") || name.contains("xinput") || name.contains("x-box"))
        {
            padStyle = name.contains("360") ? "x360" : "xone";
        }
        else if (name.contains("dualsense"))
        {
            padType = SONY;
            padStyle = "ps5";
        }
        else if (name.contains("vita"))
        {
            padType = SONY;
            padStyle = "psvita";
        }
        else if (name.contains("playstation(r)3") || name.contains("ps3"))
        {
            padType = SONY;
            padStyle = "ps3";
        }
        else if (name.contains("wii u"))
        {
            padType = SWITCH;
            padStyle = "wii_u";
        }
        else if (name.contains("pro controller") || name.contains("nintendo")
                || name.contains("switch") || name.contains("joy-con")
                || name.equals("wireless gamepad"))
        {
            padType = SWITCH;
            padStyle = "switch";
        }
        else if (name.contains("stadia"))
        {
            padStyle = "stadia";
        }
        else if (name.contains("steam"))
        {
            padStyle = "steam";
        }
        else if (name.contains("wireless controller") || name.contains("dualshock"))
        {
            padType = SONY;
            padStyle = "ps4";
        }

        noticeUntil = Minecraft.getSystemTime() + 5000L;
    }

    private static float deadzone(float value)
    {
        float size = Math.abs(value);

        return size < 0.2F ? 0.0F
                : Math.signum(value) * Math.min(1.0F, (size - 0.2F) / 0.8F);
    }

    /** VR sticks get a wider dead zone, so a drifting one stays still. */
    private static float drift(float value)
    {
        return Math.abs(value) < 0.3F ? 0.0F : value;
    }

    private static void read()
    {
        for (int i = 0; i < COUNT; ++i)
        {
            now[i] = false;
        }

        int[] layout = LAYOUTS[padType];

        for (int b = 0; b < pad.getButtonCount() && b < layout.length; ++b)
        {
            if (pad.isButtonPressed(b))
            {
                now[layout[b]] = true;
            }
        }

        if (padType == XINPUT)
        {
            float z = pad.getZAxisValue();

            now[LT] |= z > 0.4F;
            now[RT] |= z < -0.4F;
        }

        now[DPAD_LEFT] |= pad.getPovX() < -0.5F;
        now[DPAD_RIGHT] |= pad.getPovX() > 0.5F;
        now[DPAD_UP] |= pad.getPovY() < -0.5F;
        now[DPAD_DOWN] |= pad.getPovY() > 0.5F;

        leftX = deadzone(pad.getXAxisValue());
        leftY = deadzone(pad.getYAxisValue());

        rightX = deadzone(padType == SONY
                ? pad.getZAxisValue() : pad.getRXAxisValue());

        rightY = deadzone(padType == SONY
                ? pad.getRZAxisValue() : pad.getRYAxisValue());

        if (pad.getXAxisValue() == -1.0F && pad.getYAxisValue() == -1.0F)
        {
            leftX = leftY = rightX = rightY = 0.0F;

            for (int i = 0; i < COUNT; ++i)
            {
                now[i] = false;
            }
        }
    }

    public static final String[] VR_INPUTS = {"Right Trigger", "Left Trigger", "Right Grip", "Left Grip", "A", "B", "X", "Left Stick Click", "Right Stick Click"};
    private static final boolean[] vrNow = new boolean[9], vrLast = new boolean[9], vrIgnored = new boolean[9];

    /** Whether a VR button is down, or has only just gone down. */
    private static boolean vrDown(int input, boolean tapped)
    {
        return input >= 0 && vrNow[input] && !vrIgnored[input] && !(tapped && vrLast[input]);
    }

    /** True while the VR controllers are the ones being read. */
    private static boolean usingHands;

    private static boolean vrFree(int input, Minecraft mc)
    {
        for (KeyBinding binding : mc.gameSettings.keyBindings)
        {
            if (net.minecraft.client.vr.VR.bind(binding.getKeyDescription()) == input)
            {
                return false;
            }
        }

        return true;
    }

    private static boolean wasHurt;

    private static void readHands(Minecraft mc)
    {
        boolean[][] held = net.minecraft.client.vr.VR.buttons;
        float[][] stick = net.minecraft.client.vr.VR.stick;
        float[] trigger = net.minecraft.client.vr.VR.trigger;
        boolean menu = mc.currentScreen != null;

        for (int i = 0; i < COUNT; ++i)
        {
            now[i] = false;
        }

        padType = XINPUT;
        boolean right = trigger[1] > 0.5F || held[1][4];
        boolean left = trigger[0] > 0.5F || held[0][4];
        /* A trigger pulling a bowstring does nothing else */
        right &= !net.minecraft.client.vr.VRGestures.claims(1);
        left &= !net.minecraft.client.vr.VRGestures.claims(0);
        right &= !net.minecraft.client.vr.VRGestures.onLadder(1);
        left &= !net.minecraft.client.vr.VRGestures.onLadder(0);
        right &= !net.minecraft.client.vr.Spyglass.claims(1);
        left &= !net.minecraft.client.vr.Spyglass.claims(0);
        /* A grip holding on to a ladder does nothing else */
        boolean rightGrip = held[1][1] && !net.minecraft.client.vr.Spyglass.claims(1) && !net.minecraft.client.vr.VRGestures.claimsGrip(1);
        boolean leftGrip = held[0][1] && !net.minecraft.client.vr.Spyglass.claims(0) && !net.minecraft.client.vr.VRGestures.claimsGrip(0);
        /* In the order of VR_INPUTS */
        boolean[] inputs = {right, left, rightGrip, leftGrip, held[1][2], held[1][0], held[0][2], held[0][3], held[1][3]};
        System.arraycopy(inputs, 0, vrNow, 0, inputs.length);
        /* In menus the right trigger clicks; in the world it attacks */
        now[menu ? DOWN : RT] = right;
        now[LT] = left;
        now[menu ? RIGHT : DOWN] |= held[1][2];
        now[menu ? RIGHT : UP] |= held[1][0];
        now[LEFT] = held[0][2];
        now[START] = held[0][0];
        now[RB] = rightGrip;
        now[LB] = leftGrip;
        now[LS] = held[0][3];

        /* Both controllers buzz when you get hurt */
        boolean hurt = mc.thePlayer != null && mc.thePlayer.hurtTime > 0;

        if (hurt && !wasHurt)
        {
            net.minecraft.client.vr.VR.buzz(0, 3000);
            net.minecraft.client.vr.VR.buzz(1, 3000);
        }

        wasHurt = hurt;
        now[RS] = held[1][3];
        leftX = deadzone(drift(stick[0][0]));
        leftY = deadzone(drift(-stick[0][1]));
        /* The head looks up and down, so the right stick only turns */
        rightX = deadzone(drift(stick[1][0]));
        rightY = 0.0F;
    }

    /** Called when a VR pointer moves the cursor, so it isn't mistaken for the mouse. */
    public static void pointerMoved(int x, int y)
    {
        /* The trigger clicks at the controller cursor, so it has to follow the pointer */
        cursorX = (float)x;
        cursorY = (float)y;
        /* The system cursor stays put, so it mustn't look like the mouse moved */
        mouseAtX = seenX = Mouse.getX();
        mouseAtY = seenY = Mouse.getY();
        pointing = true;
    }

    private static boolean pointing;
    private static int mouseAtX, mouseAtY;

    /* The headset pointer has its own position, which the window can't clip. Moving the real mouse takes over */
    private static boolean usePointer()
    {
        if (pointing && (Mouse.getX() != mouseAtX || Mouse.getY() != mouseAtY))
        {
            pointing = false;
        }

        return pointing && net.minecraft.client.vr.VR.isActive();
    }

    public static int getX()
    {
        return usePointer() ? (int)cursorX : Mouse.getX();
    }

    public static int getY()
    {
        return usePointer() ? (int)cursorY : Mouse.getY();
    }

    /* A trigger stays pressed for as long as you hold it, so things can be dragged */
    private static void vrHold(Minecraft mc, GuiScreen screen) throws java.io.IOException
    {
        for (int mouseButton = 0; mouseButton < 2; ++mouseButton)
        {
            if (!virtualHeld[mouseButton] || mc.currentScreen != screen)
            {
                continue;
            }

            if (down(mouseButton == 0 ? DOWN : LEFT))
            {
                send(mc, screen, -1, false, 0);
            }
            else
            {
                virtualHeld[mouseButton] = false;
                send(mc, screen, mouseButton, false, 0);
            }
        }
    }

    private static boolean padActive()
    {
        for (int i = 0; i < COUNT; ++i)
        {
            if (now[i])
            {
                return true;
            }
        }

        return Math.abs(leftX) > 0.3F || Math.abs(leftY) > 0.3F
                || Math.abs(rightX) > 0.3F || Math.abs(rightY) > 0.3F;
    }

    private static boolean keyboardOrMouseActive()
    {
        if (Mouse.isButtonDown(0) || Mouse.isButtonDown(1))
        {
            return true;
        }

        for (int key = 1; key < Keyboard.KEYBOARD_SIZE; ++key)
        {
            if (Keyboard.isKeyDown(key))
            {
                return true;
            }
        }

        return Math.abs(Mouse.getX() - seenX)
                + Math.abs(Mouse.getY() - seenY) > 3;
    }

    private static boolean down(int button)
    {
        return button >= 0 && now[button] && !ignored[button];
    }

    static boolean pressedNow(int button)
    {
        return down(button) && !last[button];
    }

    // ---------------------------------------------------------------- cursor

    private static org.lwjgl.input.Cursor padCursor;
    private static boolean padCursorShown, cursorFailed;

    private static void updateCursor(Minecraft mc)
    {
        if (usingPad == padCursorShown || cursorFailed)
        {
            return;
        }

        try
        {
            if (padCursor == null)
            {
                java.io.InputStream in = mc.getResourceManager()
                        .getResource(new ResourceLocation("textures/gui/controller/cursor.png"))
                        .getInputStream();

                java.awt.image.BufferedImage image;

                try
                {
                    image = javax.imageio.ImageIO.read(in);
                }
                finally
                {
                    in.close();
                }

                int width = image.getWidth();
                int height = image.getHeight();

                java.nio.IntBuffer pixels =
                        org.lwjgl.BufferUtils.createIntBuffer(width * height);

                for (int y = height - 1; y >= 0; --y)
                {
                    for (int x = 0; x < width; ++x)
                    {
                        pixels.put(image.getRGB(x, y));
                    }
                }

                pixels.flip();

                padCursor = new org.lwjgl.input.Cursor(
                        width, height, 11, height - 1 - 11, 1, pixels, null);
            }

            Mouse.setNativeCursor(usingPad ? padCursor : null);
            padCursorShown = usingPad;
        }
        catch (Exception e)
        {
            cursorFailed = true;
            System.out.println("[Controller] Couldn't set the cursor: " + e);
        }
    }

    // ---------------------------------------------------------------- every frame

    public static void onFrame(Minecraft mc)
    {
        if (!initDone)
        {
            init(mc);
        }

        if (!available && !net.minecraft.client.vr.VR.isActive())
        {
            return;
        }

        long time = System.nanoTime();

        float seconds = lastFrame == 0L ? 0.0F
                : Math.min(0.1F, (float)(time - lastFrame) / 1.0E9F);

        lastFrame = time;

        if (available)
        {
            Controllers.poll();
            choosePad();
        }

        /* VR controllers stand in for a gamepad, so menus, key binds and hints all work with them */
        boolean hands = net.minecraft.client.vr.VR.readHands();

        usingHands = hands;

        if (hands)
        {
            readHands(mc);
        }
        else if (pad == null)
        {
            return;
        }
        else
        {
            read();
        }

        /* A headset is often used while another window on the PC has the focus */
        if (!hands && !Display.isActive())
        {
            for (int i = 0; i < COUNT; ++i)
            {
                now[i] = false;
            }

            leftX = leftY = rightX = rightY = 0.0F;
        }

        if (padActive())
        {
            usingPad = true;
        }
        else if (keyboardOrMouseActive() || Mouse.isButtonDown(2)
                || mc.currentScreen == null
                && (mc.mouseHelper.deltaX != 0 || mc.mouseHelper.deltaY != 0))
        {
            usingPad = false;
        }

        updateCursor(mc);

        GuiScreen screen = mc.currentScreen;

        if (screen != lastScreen)
        {
            for (int i = 0; i < COUNT; ++i)
            {
                ignored[i] = now[i];
            }

            virtualHeld[0] = virtualHeld[1] = false;
            System.arraycopy(vrNow, 0, vrIgnored, 0, vrNow.length);

            for (KeyBinding binding : mc.gameSettings.keyBindings)
            {
                binding.setControllerDown(false);
            }

            cursorX = (float)Mouse.getX();
            cursorY = (float)Mouse.getY();

            selectedGuiButton = -1;
            controllerWorldIndex = -1;
            controllerServerIndex = -1;
            controllerKeyEntry = -1;
            controllerKeyButton = 0;
            lastScreen = screen;

            grabbedSlider = null;
            OnScreenKeyboard.close();

            // chat and signs are only for typing, so bring the keyboard up straight away
            if ((usingPad || net.minecraft.client.vr.VR.isActive()) && (screen instanceof GuiChat || screen instanceof GuiEditSign || screen instanceof net.minecraft.client.gui.GuiAnvilName))
            {
                OnScreenKeyboard.open(0);
            }
        }

        if (!usingPad)
        {
            grabbedSlider = null;

            /* Letting go of the trigger mustn't take the headset keyboard away */
            if (!net.minecraft.client.vr.VR.isActive())
            {
                OnScreenKeyboard.close();
            }
        }

        for (int i = 0; i < COUNT; ++i)
        {
            ignored[i] &= now[i];
        }

        if (screen != null)
        {
            menuControls(mc, screen, seconds);
        }
        else if (mc.thePlayer != null && mc.inGameHasFocus)
        {
            gameControls(mc, seconds);
        }

        for (int i = 0; i < COUNT; ++i)
        {
            last[i] = down(i);
        }

        for (int i = 0; i < vrNow.length; ++i)
        {
            vrLast[i] = vrNow[i];
            vrIgnored[i] &= vrNow[i];
        }

        seenX = Mouse.getX();
        seenY = Mouse.getY();
    }

    private static void gameControls(Minecraft mc, float seconds)
    {
        for (KeyBinding binding : mc.gameSettings.keyBindings)
        {
            int button = getButton(binding);

            int input = usingHands ? net.minecraft.client.vr.VR.bind(binding.getKeyDescription()) : -1;
            boolean held = usingHands ? vrDown(input, false) : down(button);
            boolean tapped = usingHands ? vrDown(input, true) : pressedNow(button);

            if (binding == mc.gameSettings.keyBindSneak
                    && !mc.thePlayer.isRiding()
                    && !mc.thePlayer.capabilities.isFlying)
            {
                sneakToggle ^= tapped;
                held = sneakToggle;
                tapped = false;
            }
            else if (binding == mc.gameSettings.keyBindSprint)
            {
                sprintLatch = (sprintLatch || tapped) && leftY < -0.5F;
                held |= sprintLatch;
            }

            /* Ducking in real life sneaks until you stand up again, and hopping jumps */
            if (usingHands)
            {
                held |= binding == mc.gameSettings.keyBindSneak && net.minecraft.client.vr.VR.crouching();
                held |= binding == mc.gameSettings.keyBindJump && net.minecraft.client.vr.VR.jumping();
            }

            binding.setControllerDown(held);

            if (tapped)
            {
                binding.pressFromController();

                if (binding == mc.gameSettings.keyBindScreenshot)
                {
                    mc.ingameGUI.getChatGUI().printChatMessage(
                            ScreenShotHelper.saveScreenshot(
                                    mc.mcDataDir, mc.displayWidth,
                                    mc.displayHeight, mc.getFramebuffer()));
                }
            }
        }

        /* In VR the grips change hotbar slot unless you bind them to something */
        if (pressedNow(LB) && (!usingHands || vrFree(3, mc)))
        {
            scrollHotbar(mc, 1);
        }

        if (pressedNow(RB) && (!usingHands || vrFree(2, mc)))
        {
            scrollHotbar(mc, -1);
        }

        if (pressedNow(START))
        {
            mc.displayInGameMenu();
            return;
        }

        net.minecraft.client.vr.VR.teleport(mc.thePlayer, -leftY);

        if (net.minecraft.client.vr.VR.snapTurn(Freecam.getLookTarget(mc), rightX))
        {
            return;
        }

        if (rightX != 0.0F || rightY != 0.0F)
        {
            float speed = LOOK_SPEEDS[lookChoice] * seconds / 0.15F;

            float yaw = rightX * Math.abs(rightX) * speed;
            float pitch = -rightY * Math.abs(rightY) * speed * 0.7F;

            Entity target = Freecam.getLookTarget(mc);

            target.setAngles(yaw,
                    mc.gameSettings.invertMouse ? -pitch : pitch);
        }
    }

    private static void scrollHotbar(Minecraft mc, int direction)
    {
        if (mc.thePlayer.isSpectator())
        {
            if (mc.ingameGUI.getSpectatorGui().isMenuActive())
            {
                mc.ingameGUI.getSpectatorGui().onMouseScroll(-direction);
            }
        }
        else if (ItemSpyglass.isUsingSpyglass(mc.thePlayer))
        {
            ItemSpyglass.adjustZoom(direction * 120);
        }
        else
        {
            mc.thePlayer.inventory.changeCurrentItem(direction);
        }
    }

    // ---------------------------------------------------------------- container navigation

    /**
     * Moves the controller cursor to the next actual inventory slot.
     * Converts raw display coordinates to scaled GUI coordinates.
     */
    private static void snapContainerCursor(
            Minecraft mc, GuiContainer container,
            int directionX, int directionY)
    {
        ScaledResolution res = new ScaledResolution(mc);

        int guiX = (int)(cursorX * res.getScaledWidth() / mc.displayWidth);

        int guiY = res.getScaledHeight()
                - (int)(cursorY * res.getScaledHeight() / mc.displayHeight) - 1;

        int[] position = container.getControllerNavigationPosition(
                guiX, guiY, directionX, directionY);

        cursorX = position[0] * (float)mc.displayWidth
                / res.getScaledWidth();

        cursorY = (res.getScaledHeight() - position[1] - 1)
                * (float)mc.displayHeight / res.getScaledHeight();

        cursorX = Math.max(0.0F,
                Math.min(mc.displayWidth - 1.0F, cursorX));

        cursorY = Math.max(0.0F,
                Math.min(mc.displayHeight - 1.0F, cursorY));

        Mouse.setCursorPosition((int)cursorX, (int)cursorY);
    }

    // ---------------------------------------------------------------- menus
    




    private static void snapGuiButtonCursor(
            Minecraft mc, GuiScreen screen,
            int directionX, int directionY)
    {
        try
        {
            java.util.List<GuiButton> buttons =
                    new java.util.ArrayList<GuiButton>();

            java.util.List<GuiButton> screenButtons =
                    new java.util.ArrayList<GuiButton>();

            java.util.List<GuiButton> rawButtons = screen.getControllerButtons();

            for (Object object : rawButtons)
            {
                GuiButton button = (GuiButton)object;
                buttons.add(button);
                screenButtons.add(button);
            }

            // Find option lists and text boxes stored in this screen or its parent classes.
            Class<?> type = screen.getClass();

            while (type != null && type != Object.class)
            {
                for (java.lang.reflect.Field field : type.getDeclaredFields())
                {
                    try
                    {
                        field.setAccessible(true);
                        Object value = field.get(screen);

                        if (value instanceof GuiTextField && ((GuiTextField)value).getVisible())
                        {
                            // stand-in so the d-pad can reach text boxes too
                            GuiTextField box = (GuiTextField)value;
                            buttons.add(new GuiButton(-1, box.xPosition, box.yPosition,
                                    box.getBoxWidth(), box.getBoxHeight(), ""));
                        }

                        if (value instanceof GuiOptionsRowList)
                        {
                            GuiOptionsRowList options =
                                    (GuiOptionsRowList)value;

                            for (GuiButton button :
                                    options.getVisibleOptionButtons())
                            {
                                if (!buttons.contains(button))
                                {
                                    buttons.add(button);
                                }
                            }
                        }
                    }
                    catch (Exception ignoredException)
                    {
                    }
                }

                type = type.getSuperclass();
            }

            ScaledResolution res = new ScaledResolution(mc);

            int mouseX = (int)(cursorX * res.getScaledWidth()
                    / mc.displayWidth);

            int mouseY = res.getScaledHeight()
                    - (int)(cursorY * res.getScaledHeight()
                    / mc.displayHeight) - 1;

            GuiButton current = null;

            if (selectedGuiButton >= 0
                    && selectedGuiButton < buttons.size())
            {
                GuiButton candidate = buttons.get(selectedGuiButton);

                if (candidate.visible && candidate.enabled)
                {
                    current = candidate;
                }
            }

            if (current == null)
            {
                double nearest = Double.MAX_VALUE;

                for (int i = 0; i < buttons.size(); ++i)
                {
                    GuiButton button = buttons.get(i);

                    if (!button.visible || !button.enabled)
                    {
                        continue;
                    }

                    int width = button.getButtonWidth();
                    int height = button.getButtonHeight();

                    double centerX = button.xPosition + width / 2.0;
                    double centerY = button.yPosition + height / 2.0;

                    double dx = centerX - mouseX;
                    double dy = centerY - mouseY;

                    double distance = dx * dx + dy * dy;

                    if (distance < nearest)
                    {
                        nearest = distance;
                        current = button;
                        selectedGuiButton = i;
                    }
                }
            }

            if (current == null)
            {
                selectedGuiButton = -1;
                return;
            }

            int currentWidth = current.getButtonWidth();
            int currentHeight = current.getButtonHeight();

            double startX = current.xPosition + currentWidth / 2.0;
            double startY = current.yPosition + currentHeight / 2.0;

            // Keep horizontal movement inside the Video Settings tab row.
            if (screen instanceof GuiVideoSettings
                    && directionX != 0
                    && current.yPosition < 54)
            {
                GuiButton bestButton = null;
                double bestDistance = Double.MAX_VALUE;

                for (GuiButton button : screenButtons)
                {
                    if (!button.visible || !button.enabled
                            || button == current || button.yPosition >= 54)
                    {
                        continue;
                    }

                    int width = button.getButtonWidth();
                    int height = button.getButtonHeight();

                    double targetX = button.xPosition + width / 2.0;
                    double targetY = button.yPosition + height / 2.0;

                    double dx = targetX - startX;

                    if (dx * directionX <= 0.0)
                    {
                        continue;
                    }

                    double dy = Math.abs(targetY - startY);

                    if (dy > 12.0)
                    {
                        continue;
                    }

                    double distance = Math.abs(dx);

                    if (distance < bestDistance)
                    {
                        bestDistance = distance;
                        bestButton = button;
                    }
                }

                if (bestButton == null)
                {
                    return;
                }

                selectedGuiButton = buttons.indexOf(bestButton);

                int targetWidth = bestButton.getButtonWidth();
                int targetHeight = bestButton.getButtonHeight();

                int targetX = bestButton.xPosition + targetWidth / 2;
                int targetY = bestButton.yPosition + targetHeight / 2;

                cursorX = targetX * (float)mc.displayWidth
                        / res.getScaledWidth();

                cursorY = (res.getScaledHeight() - targetY - 1)
                        * (float)mc.displayHeight / res.getScaledHeight();

                Mouse.setCursorPosition((int)cursorX, (int)cursorY);
                return;
            }

            int alignedIndex = -1;
            double alignedScore = Double.MAX_VALUE;

            int fallbackIndex = -1;
            double fallbackScore = Double.MAX_VALUE;

            for (int i = 0; i < buttons.size(); ++i)
            {
                GuiButton button = buttons.get(i);

                if (!button.visible || !button.enabled || button == current)
                {
                    continue;
                }

                int width = button.getButtonWidth();
                int height = button.getButtonHeight();

                double targetX = button.xPosition + width / 2.0;
                double targetY = button.yPosition + height / 2.0;

                double dx = targetX - startX;
                double dy = targetY - startY;

                double forward = dx * directionX + dy * directionY;

                if (forward <= 0.0)
                {
                    continue;
                }

                double sideways =
                        Math.abs(dx * directionY - dy * directionX);

                double tolerance;

                if (directionX != 0)
                {
                    tolerance = Math.max(12.0,
                            Math.min(24.0,
                                    Math.min(currentHeight, height) / 2.0 + 4.0));
                }
                else
                {
                    tolerance = Math.max(16.0,
                            Math.min(32.0,
                                    Math.min(currentWidth, width) / 2.0 + 4.0));
                }

                if (sideways <= tolerance)
                {
                    double score = forward + sideways * 3.0;

                    if (score < alignedScore)
                    {
                        alignedScore = score;
                        alignedIndex = i;
                    }
                }

                double score = forward + sideways * 2.5;

                if (score < fallbackScore)
                {
                    fallbackScore = score;
                    fallbackIndex = i;
                }
            }

            int bestIndex = alignedIndex != -1
                    ? alignedIndex : fallbackIndex;

            if (bestIndex == -1)
            {
                return;
            }

            selectedGuiButton = bestIndex;

            GuiButton target = buttons.get(bestIndex);

            int targetWidth = target.getButtonWidth();
            int targetHeight = target.getButtonHeight();

            int targetX = target.xPosition + targetWidth / 2;
            int targetY = target.yPosition + targetHeight / 2;

            cursorX = targetX * (float)mc.displayWidth
                    / res.getScaledWidth();

            cursorY = (res.getScaledHeight() - targetY - 1)
                    * (float)mc.displayHeight / res.getScaledHeight();

            Mouse.setCursorPosition((int)cursorX, (int)cursorY);
        }
        catch (Exception e)
        {
            System.out.println(
                    "[Controller] GUI button navigation failed: " + e);
        }
    }





    private static void snapControlsCursor(
            Minecraft mc, GuiControls screen,
            int directionX, int directionY)
    {
        GuiKeyBindingList list = screen.getKeyBindingList();

        if (list == null)
        {
            return;
        }

        int count = list.getControllerKeyEntryCount();

        if (count <= 0)
        {
            return;
        }

        if (controllerKeyEntry < 0 || controllerKeyEntry >= count)
        {
            controllerKeyEntry = 0;
            controllerKeyButton = 0;
        }
        else if (directionY < 0)
        {
            controllerKeyEntry = Math.max(0, controllerKeyEntry - 1);
        }
        else if (directionY > 0)
        {
            controllerKeyEntry = Math.min(count - 1, controllerKeyEntry + 1);
        }
        else if (directionX < 0)
        {
            controllerKeyButton = Math.max(0, controllerKeyButton - 1);
        }
        else if (directionX > 0)
        {
            controllerKeyButton = Math.min(1, controllerKeyButton + 1);
        }

        list.controllerEnsureVisible(controllerKeyEntry);

        GuiButton target =
                list.getControllerButton(controllerKeyEntry, controllerKeyButton);

        if (target == null || !target.enabled || !target.visible)
        {
            controllerKeyButton = 0;

            target = list.getControllerButton(controllerKeyEntry, 0);

            if (target == null)
            {
                return;
            }
        }

        ScaledResolution res = new ScaledResolution(mc);

        int targetX = list.getControllerButtonX(controllerKeyButton);
        int targetY = list.getControllerButtonY(controllerKeyEntry);

        cursorX = targetX * (float)mc.displayWidth
                / res.getScaledWidth();

        cursorY = (res.getScaledHeight() - targetY - 1)
                * (float)mc.displayHeight / res.getScaledHeight();

        Mouse.setCursorPosition((int)cursorX, (int)cursorY);

        selectedGuiButton = -1;
    }


private static void snapWorldSelectionCursor(
        Minecraft mc, GuiWorldSelection screen,
        int directionY)
{
    GuiListWorldSelection list = screen.getSelectionList();

    if (list == null)
    {
        return;
    }

    int count = list.getControllerWorldCount();

    if (count <= 0)
    {
        return;
    }

    if (controllerWorldIndex < 0 || controllerWorldIndex >= count)
    {
        int selected = list.getControllerSelectedWorld();

        controllerWorldIndex = selected >= 0 && selected < count
                ? selected : 0;
    }
    else if (directionY < 0)
    {
        controllerWorldIndex =
                Math.max(0, controllerWorldIndex - 1);
    }
    else if (directionY > 0)
    {
        controllerWorldIndex =
                Math.min(count - 1, controllerWorldIndex + 1);
    }

    list.controllerSelectWorld(controllerWorldIndex);

    ScaledResolution res = new ScaledResolution(mc);

    int targetX = list.getControllerPlayX();
    int targetY = list.getControllerPlayY(controllerWorldIndex);

    cursorX = targetX * (float)mc.displayWidth
            / res.getScaledWidth();

    cursorY = (res.getScaledHeight() - targetY - 1)
            * (float)mc.displayHeight / res.getScaledHeight();

    Mouse.setCursorPosition((int)cursorX, (int)cursorY);

    selectedGuiButton = -1;
}


private static void menuControls(
        Minecraft mc, GuiScreen screen, float seconds)
{
    try
    {
        // Controller binding screen.
        if (screen instanceof GuiControls
                && ((GuiControls)screen).isWaitingForController())
        {
            GuiControls controls = (GuiControls)screen;

            if (controls.vrMode)
            {
                /* Takes the next VR button pressed. The menu button leaves it unbound */
                for (int i = 0; i < vrNow.length; ++i)
                {
                    if (vrDown(i, true))
                    {
                        controls.vrBind(i);
                        vrIgnored[i] = true;
                        System.arraycopy(now, 0, ignored, 0, COUNT);
                        return;
                    }
                }

                if (pressedNow(START))
                {
                    controls.vrBind(-1);
                    ignored[START] = true;
                }

                return;
            }

            for (int i = 0; i < COUNT; ++i)
            {
                if (pressedNow(i))
                {
                    ((GuiControls)screen).controllerBind(i);
                    ignored[i] = true;
                    break;
                }
            }

            return;
        }

        if (net.minecraft.client.vr.VR.isActive())
        {
            vrHold(mc, screen);

            if (mc.currentScreen != screen)
            {
                return;
            }
        }

        /* In a headset you tap the keys, so the buttons stay free for pointing. B puts it away */
        if (OnScreenKeyboard.isOpen() && net.minecraft.client.vr.VR.isActive())
        {
            if (pressedNow(RIGHT) || pressedNow(BACK))
            {
                OnScreenKeyboard.close();
                return;
            }
        }
        else if (OnScreenKeyboard.isOpen())
        {
            OnScreenKeyboard.update(mc, screen);
            return;
        }

        if (grabbedSlider != null)
        {
            adjustSlider(mc);
            return;
        }

        // Back / Select brings up the keyboard anywhere, for boxes that can't be clicked
        if (pressedNow(BACK))
        {
            OnScreenKeyboard.open(0);
            return;
        }

        boolean containerScreen = screen instanceof GuiContainer;
        boolean creativeScreen = screen instanceof GuiContainerCreative;

        // Creative inventory tab switching.
        if (creativeScreen)
        {
            GuiContainerCreative creative =
                    (GuiContainerCreative)screen;

            if (pressedNow(LB))
            {
                creative.cycleCreativeTab(-1);
            }

            if (pressedNow(RB))
            {
                creative.cycleCreativeTab(1);
            }
        }

        boolean dpadLeft = pressedNow(DPAD_LEFT);
        boolean dpadRight = pressedNow(DPAD_RIGHT);
        boolean dpadUp = pressedNow(DPAD_UP);
        boolean dpadDown = pressedNow(DPAD_DOWN);

        int directionX = dpadLeft ? -1 : (dpadRight ? 1 : 0);
        int directionY = dpadUp ? -1 : (dpadDown ? 1 : 0);

        // Special GUI list navigation.
        boolean specialListNavigation = false;

        // Controls screen: navigate actual key-binding entries.
        if (screen instanceof GuiControls)
        {
            GuiControls controls = (GuiControls)screen;

            if ((directionX != 0 || directionY != 0)
                    && controls.getKeyBindingList() != null
                    && controls.getKeyBindingList()
                            .getControllerKeyEntryCount() > 0)
            {
                snapControlsCursor(
                        mc, controls, directionX, directionY);

                send(mc, screen, -1, false, 0);
                specialListNavigation = true;
            }
        }

        // World Selection: navigate saved worlds.
        else if (screen instanceof GuiWorldSelection)
        {
            GuiWorldSelection worlds = (GuiWorldSelection)screen;

            GuiListWorldSelection list = worlds.getSelectionList();

            if ((directionX != 0 || directionY != 0)
                    && list != null
                    && list.getControllerWorldCount() > 0)
            {
                int count = list.getControllerWorldCount();

                // Moving UP from the bottom buttons returns to the last world.
                if (controllerWorldIndex == count && directionY < 0)
                {
                    controllerWorldIndex = count - 1;

                    snapWorldSelectionCursor(mc, worlds, 0);

                    send(mc, screen, -1, false, 0);

                    specialListNavigation = true;
                }

                // Moving DOWN from the last world enters the bottom buttons.
                else if (controllerWorldIndex >= 0
                        && controllerWorldIndex < count
                        && controllerWorldIndex == count - 1
                        && directionY > 0)
                {
                    controllerWorldIndex = count;

                    snapNearestGuiButtonCursor(mc, screen);

                    send(mc, screen, -1, false, 0);

                    specialListNavigation = true;
                }

                // Already navigating the bottom buttons:
                // let ordinary GUI button navigation handle the input.
                else if (controllerWorldIndex == count)
                {
                    // Intentionally leave specialListNavigation false.
                }

                // Otherwise, navigate the saved-world list normally.
                else
                {
                    snapWorldSelectionCursor(
                            mc, worlds, directionY);

                    send(mc, screen, -1, false, 0);

                    specialListNavigation = true;
                }
            }
        }

        // Server list: up and down pick a server, A joins it.
        else if (screen instanceof GuiMultiplayer)
        {
            specialListNavigation = serverListNavigation(
                    mc, (GuiMultiplayer)screen, directionX, directionY);

            if (controllerServerIndex >= 0 && pressedNow(DOWN))
            {
                ((GuiMultiplayer)screen).connectToSelected();
                return;
            }
        }

        // Inventory and chest slot navigation.
        if (containerScreen)
        {
            if (directionX != 0 || directionY != 0)
            {
                snapContainerCursor(
                        mc, (GuiContainer)screen,
                        directionX, directionY);

                send(mc, screen, -1, false, 0);
            }
        }
        // Ordinary buttons and settings controls.
        else if (!specialListNavigation
                && (directionX != 0 || directionY != 0))
        {
            snapGuiButtonCursor(
                    mc, screen, directionX, directionY);

            send(mc, screen, -1, false, 0);
        }

        // Left stick moves the cursor freely. Not in VR, where the hand points instead.
        float stickX = net.minecraft.client.vr.VR.isActive() ? 0.0F : leftX;
        float stickY = net.minecraft.client.vr.VR.isActive() ? 0.0F : leftY;
        float moveX = stickX * Math.abs(stickX)
                * (float)mc.displayHeight * 1.1F * seconds;

        float moveY = -stickY * Math.abs(stickY)
                * (float)mc.displayHeight * 1.1F * seconds;

        if (moveX != 0.0F || moveY != 0.0F)
        {
            if (Math.abs(cursorX - (float)Mouse.getX()) > 4.0F
                    && leftX == 0.0F && leftY == 0.0F)
            {
                cursorX = (float)Mouse.getX();
                cursorY = (float)Mouse.getY();
            }

            cursorX = Math.max(0.0F,
                    Math.min((float)(mc.displayWidth - 1),
                            cursorX + moveX));

            cursorY = Math.max(0.0F,
                    Math.min((float)(mc.displayHeight - 1),
                            cursorY + moveY));

            Mouse.setCursorPosition(
                    (int)cursorX, (int)cursorY);

            if (!containerScreen)
            {
                selectedGuiButton = -1;
                controllerServerIndex = -1;
            }

            send(mc, screen, -1, false, 0);
        }
        else if (!usingPad)
        {
            cursorX = (float)Mouse.getX();
            cursorY = (float)Mouse.getY();
            selectedGuiButton = -1;
            controllerServerIndex = -1;
        }

        // A = left click. X = right click.
        click(mc, screen, DOWN, 0);
        click(mc, screen, LEFT, 1);

        // Y = quick move, except while chat is open.
        if (!(screen instanceof GuiChat)
                && pressedNow(UP)
                && mc.currentScreen == screen)
        {
            shiftHeld = true;

            try
            {
                send(mc, screen, 0, true, 0);

                if (mc.currentScreen == screen)
                {
                    send(mc, screen, 0, false, 0);
                }
            }
            finally
            {
                shiftHeld = false;
            }
        }

        // Scrolling.
        float scroll = rightY != 0.0F
                ? -rightY
                : (!creativeScreen && down(LB)
                        ? 1.0F
                        : (!creativeScreen && down(RB)
                                ? -1.0F : 0.0F));

        if (scroll != 0.0F
                && Minecraft.getSystemTime() >= nextScroll
                && mc.currentScreen == screen)
        {
            nextScroll = Minecraft.getSystemTime()
                    + (long)(160.0F - 100.0F * Math.abs(scroll));

            send(mc, screen, -1, false,
                    scroll > 0.0F ? 120 : -120);
        }

        // B or START closes the current screen.
        if ((pressedNow(RIGHT) || pressedNow(START))
                && mc.currentScreen == screen)
        {
            screen.controllerKeyTyped('\u001b', Keyboard.KEY_ESCAPE);
        }
    }
    catch (java.io.IOException e)
    {
        System.out.println("Controller menu input failed: " + e);
    }
}



    /**
     * D-pad movement on the multiplayer screen. Returns false to leave the press
     * to ordinary button navigation.
     */
    private static boolean serverListNavigation(
            Minecraft mc, GuiMultiplayer screen,
            int directionX, int directionY)
            throws java.io.IOException
    {
        if (directionX == 0 && directionY == 0)
        {
            return false;
        }

        ScaledResolution res = new ScaledResolution(mc);
        int row;

        if (controllerServerIndex >= 0)
        {
            if (directionY == 0)
            {
                return true;
            }

            row = screen.getControllerServerRow(controllerServerIndex, directionY);

            if (row < 0 && directionY > 0)
            {
                // past the last server: down to the buttons
                controllerServerIndex = -1;
                snapNearestGuiButtonCursor(mc, screen);
                send(mc, screen, -1, false, 0);
                return true;
            }

            if (row < 0)
            {
                return true;
            }
        }
        else
        {
            int guiY = res.getScaledHeight() - 1
                    - (int)(cursorY * res.getScaledHeight() / mc.displayHeight);

            // from the bottom row of buttons, up goes to the row above first
            if (directionY > 0 || directionX != 0
                    || guiY >= res.getScaledHeight() - 30)
            {
                return false;
            }

            row = screen.getControllerSelectedServer();

            if (row < 0)
            {
                row = screen.getControllerServerRow(-1, 1);
            }

            if (row < 0)
            {
                return false;
            }
        }

        controllerServerIndex = row;
        selectedGuiButton = -1;

        int targetY = screen.controllerSelectServer(row);

        cursorX = screen.getControllerPlayX() * (float)mc.displayWidth
                / res.getScaledWidth();

        cursorY = (res.getScaledHeight() - targetY - 1)
                * (float)mc.displayHeight / res.getScaledHeight();

        Mouse.setCursorPosition((int)cursorX, (int)cursorY);
        send(mc, screen, -1, false, 0);
        return true;
    }

    /**
     * Hands the open screen a made-up mouse event, as if it came from a real mouse.
     */
    private static void send(
            Minecraft mc, GuiScreen screen,
            int button, boolean state, int wheel)
            throws java.io.IOException
    {
        eventX = (int)cursorX;
        eventY = (int)cursorY;
        eventButton = button;
        eventState = state;
        eventWheel = wheel;
        synthetic = true;

        try
        {
            screen.handleMouseInput();
        }
        finally
        {
            synthetic = false;
        }
    }

    // ---------------------------------------------------------------- what the screens read instead of Mouse

    public static int getEventX()
    {
        return synthetic ? eventX : Mouse.getEventX();
    }

    public static int getEventY()
    {
        return synthetic ? eventY : Mouse.getEventY();
    }

    public static int getEventButton()
    {
        return synthetic ? eventButton : Mouse.getEventButton();
    }

    public static boolean getEventButtonState()
    {
        return synthetic ? eventState : Mouse.getEventButtonState();
    }

    public static int getEventDWheel()
    {
        return synthetic ? eventWheel : Mouse.getEventDWheel();
    }

    public static boolean isButtonDown(int button)
    {
        return button >= 0 && button < 2 && virtualHeld[button]
                || Mouse.isButtonDown(button);
    }

    /**
     * Called by a slider as it is clicked. A controller click takes hold of the slider
     * instead of jumping it to wherever the cursor is.
     */
    public static boolean grabSlider(GuiButton slider)
    {
        /* A headset pointer drags sliders like a mouse */
        if (!synthetic || net.minecraft.client.vr.VR.isActive())
        {
            return false;
        }

        grabbedSlider = slider;
        sliderDirection = 0;
        return true;
    }

    private static void adjustSlider(Minecraft mc)
    {
        if (!grabbedSlider.visible || pressedNow(DOWN) || pressedNow(RIGHT) || pressedNow(START))
        {
            grabbedSlider = null;
            return;
        }

        int direction = down(DPAD_LEFT) || leftX < -0.5F ? -1 : (down(DPAD_RIGHT) || leftX > 0.5F ? 1 : 0);
        long time = Minecraft.getSystemTime();

        if (direction == 0)
        {
            sliderDirection = 0;
        }
        else if (direction != sliderDirection || time >= sliderRepeatAt)
        {
            sliderRepeats = direction == sliderDirection ? sliderRepeats + 1 : 0;
            sliderRepeatAt = time + (sliderRepeats == 0 ? 350L : 70L);
            sliderDirection = direction;
            // holding it for a while speeds it up
            ((ControllerSlider)grabbedSlider).controllerStep(mc, direction * (sliderRepeats > 15 ? 4 : 1));
        }
    }

    /** A text box was clicked. Only clicks made with the controller bring up the keyboard. */
    public static void textBoxClicked(int textBoxBottom)
    {
        if (!synthetic)
        {
            return;
        }

        /* In a headset, clicking the same box again puts the keyboard away */
        if (net.minecraft.client.vr.VR.isActive() && OnScreenKeyboard.isOpen() && textBoxBottom == keyboardBox)
        {
            OnScreenKeyboard.close();
            return;
        }

        keyboardBox = textBoxBottom;
        OnScreenKeyboard.open(textBoxBottom);
    }

    private static int keyboardBox;

    public static boolean isShiftHeld()
    {
        return shiftHeld;
    }

    // ---------------------------------------------------------------- walking

    /** Left stick, forwards positive. */
    public static float moveForward()
    {
        return walk()[0];
    }

    /** Left stick, left positive (the way the game counts strafing). */
    public static float moveStrafe()
    {
        return walk()[1];
    }

    private static float[] walk()
    {
        if (Minecraft.getMinecraft().currentScreen != null
                || net.minecraft.client.vr.VR.isActive() && net.minecraft.client.vr.VR.teleporting()
                && !(Minecraft.getMinecraft().thePlayer != null && (Minecraft.getMinecraft().thePlayer.isRiding() || Minecraft.getMinecraft().thePlayer.isOnLadder())))
        {
            return new float[2];
        }

        return net.minecraft.client.vr.VR.steer(-leftY, -leftX);
    }
    
    public static float getLeftStickX()
    {
        return leftX;
    }

    public static float getLeftStickY()
    {
        return leftY;
    }

    public static boolean isControllerButtonDown(int button)
    {
        return down(button);
    }
    private static void click(
            Minecraft mc,
            GuiScreen screen,
            int button,
            int mouseButton)
            throws java.io.IOException
    {
        // Only click once when the controller button is first pressed.
        if (!pressedNow(button))
        {
            return;
        }

        virtualHeld[mouseButton] = true;

        if (net.minecraft.client.vr.VR.isActive())
        {
            /* vrHold lets go when the trigger does */
            send(mc, screen, mouseButton, true, 0);
            return;
        }

        try
        {
            send(mc, screen, mouseButton, true, 0);
        }
        finally
        {
            try
            {
                send(mc, screen, mouseButton, false, 0);
            }
            finally
            {
                virtualHeld[mouseButton] = false;
            }
        }
    }
    private static void snapNearestGuiButtonCursor(
            Minecraft mc, GuiScreen screen)
    {
        try
        {
            java.util.List<GuiButton> buttons = screen.getControllerButtons();

            ScaledResolution res = new ScaledResolution(mc);

            int mouseX = (int)(cursorX * res.getScaledWidth()
                    / mc.displayWidth);

            int mouseY = res.getScaledHeight() - 1
                    - (int)(cursorY * res.getScaledHeight()
                    / mc.displayHeight);

            int bestIndex = -1;
            double bestDistance = Double.MAX_VALUE;

            for (int i = 0; i < buttons.size(); i++)
            {
                GuiButton button = buttons.get(i);

                if (!button.visible || !button.enabled)
                {
                    continue;
                }

                int width = button.getButtonWidth();
                int height = button.getButtonHeight();

                int centerX = button.xPosition + width / 2;
                int centerY = button.yPosition + height / 2;

                double dx = centerX - mouseX;
                double dy = centerY - mouseY;
                double distance = dx * dx + dy * dy;

                if (distance < bestDistance)
                {
                    bestDistance = distance;
                    bestIndex = i;
                }
            }

            if (bestIndex < 0)
            {
                return;
            }

            GuiButton target = buttons.get(bestIndex);

            int width = target.getButtonWidth();
            int height = target.getButtonHeight();

            int targetX = target.xPosition + width / 2;
            int targetY = target.yPosition + height / 2;

            cursorX = targetX * (float)mc.displayWidth
                    / res.getScaledWidth();

            cursorY = (res.getScaledHeight() - targetY - 1)
                    * (float)mc.displayHeight
                    / res.getScaledHeight();

            Mouse.setCursorPosition((int)cursorX, (int)cursorY);

            selectedGuiButton = bestIndex;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
