package net.minecraft.client.gui;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.GameRules;
import net.minecraft.world.PendingGameRules;

/** Game rule editor for the world creation screen, with saveable presets. */
public class GuiScreenGameRules extends GuiScreen
{
    private final GuiScreen parent;
    private final GameRules defaults = new GameRules();
    private final String[] ruleNames;
    private final Map<String, String> values = new LinkedHashMap<String, String>();
    private final List<GuiTextField> fields = new ArrayList<GuiTextField>();
    private final List<String> fieldRules = new ArrayList<String>();
    private final List<String> rowRules = new ArrayList<String>();
    private GuiTextField presetName;
    private Map<String, Map<String, String>> presets = new LinkedHashMap<String, Map<String, String>>();
    private int page;
    private int perPage = 6;
    private int presetIndex = -1;

    public GuiScreenGameRules(GuiScreen parent)
    {
        this.parent = parent;
        this.ruleNames = this.defaults.getRules();

        // show the block limit as on when the chosen world preset turns it on
        if (parent instanceof GuiCreateWorld)
        {
            boolean limited = net.minecraft.world.BlockLimit.defaultFor(((GuiCreateWorld)parent).getWorldPreset());
            this.defaults.setOrCreateGameRule(net.minecraft.world.BlockLimit.RULE, String.valueOf(limited));
        }

        for (String rule : this.ruleNames)
        {
            this.values.put(rule, PendingGameRules.RULES.containsKey(rule) ? PendingGameRules.RULES.get(rule) : this.defaults.getString(rule));
        }
    }

    private File presetFile()
    {
        return new File(this.mc.mcDataDir, "gamerule_presets.json");
    }

    private void loadPresets()
    {
        try
        {
            File file = this.presetFile();

            if (file.exists())
            {
                String json = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                Map<String, Map<String, String>> loaded = new Gson().fromJson(json, new TypeToken<LinkedHashMap<String, LinkedHashMap<String, String>>>() {}.getType());

                if (loaded != null)
                {
                    this.presets = loaded;
                }
            }
        }
        catch (Exception var4)
        {
            this.presets = new LinkedHashMap<String, Map<String, String>>();
        }
    }

    private void savePresets()
    {
        try
        {
            Files.write(this.presetFile().toPath(), new Gson().toJson(this.presets).getBytes(StandardCharsets.UTF_8));
        }
        catch (IOException var2)
        {
        }
    }

    /** Stores the text field values of the current page into the value map. */
    private void commitFields()
    {
        for (int i = 0; i < this.fields.size(); ++i)
        {
            this.values.put(this.fieldRules.get(i), this.fields.get(i).getText());
        }
    }

    public void initGui()
    {
        if (this.presets.isEmpty())
        {
            this.loadPresets();
        }

        this.buttonList.clear();
        this.fields.clear();
        this.fieldRules.clear();
        this.rowRules.clear();
        this.perPage = Math.max(1, (this.height - 135) / 22);
        int pages = (this.ruleNames.length + this.perPage - 1) / this.perPage;
        this.page = Math.max(0, Math.min(this.page, pages - 1));

        /* The bottom buttons go in first so their place in buttonList never changes. GuiScreen keeps looping
           over the list after a click rebuilds it, so a button that moved later in the list got pressed twice. */
        int a = this.height - 76;
        int b = this.height - 52;
        int c = this.height - 28;
        this.presetName = new GuiTextField(300, this.fontRendererObj, this.width / 2 - 155, a, 150, 20);
        this.presetName.setMaxStringLength(32);
        this.buttonList.add(new GuiButton(1, this.width / 2 + 5, a, 48, 20, "Save"));
        this.buttonList.add(new GuiButton(2, this.width / 2 + 56, a, 48, 20, "Load"));
        this.buttonList.add(new GuiButton(3, this.width / 2 + 107, a, 48, 20, "Delete"));
        this.buttonList.add(new GuiButton(4, this.width / 2 - 155, b, 50, 20, "< Page"));
        this.buttonList.add(new GuiButton(5, this.width / 2 - 100, b, 200, 20, "Presets: " + (this.presets.isEmpty() ? "none saved" : "click to cycle")));
        this.buttonList.add(new GuiButton(6, this.width / 2 + 105, b, 50, 20, "Page >"));
        this.buttonList.add(new GuiButton(7, this.width / 2 - 155, c, 150, 20, "Reset to Defaults"));
        this.buttonList.add(new GuiButton(0, this.width / 2 + 5, c, 150, 20, "Done"));

        for (int i = 0; i < this.perPage; ++i)
        {
            int index = this.page * this.perPage + i;

            if (index >= this.ruleNames.length)
            {
                break;
            }

            String rule = this.ruleNames[index];
            int y = 40 + i * 22;
            this.rowRules.add(rule);

            if (this.defaults.areSameType(rule, GameRules.ValueType.BOOLEAN_VALUE))
            {
                this.buttonList.add(new GuiButton(100 + i, this.width / 2 + 5, y, 150, 20, this.values.get(rule)));
            }
            else
            {
                GuiTextField field = new GuiTextField(200 + i, this.fontRendererObj, this.width / 2 + 5, y, 150, 20);
                field.setMaxStringLength(64);
                field.setText(this.values.get(rule));
                this.fields.add(field);
                this.fieldRules.add(rule);
            }
        }
    }

    protected void actionPerformed(GuiButton button) throws IOException
    {
        this.commitFields();

        if (button.id >= 100 && button.id < 200)
        {
            String rule = this.rowRules.get(button.id - 100);
            this.values.put(rule, "true".equals(this.values.get(rule)) ? "false" : "true");
            this.initGui();
            return;
        }

        String name = this.presetName.getText().trim();

        switch (button.id)
        {
            case 0:
                PendingGameRules.RULES.clear();

                for (String rule : this.ruleNames)
                {
                    if (!this.values.get(rule).equals(this.defaults.getString(rule)))
                    {
                        PendingGameRules.RULES.put(rule, this.values.get(rule));
                    }
                }

                this.mc.displayGuiScreen(this.parent);
                break;
            case 1:
                if (!name.isEmpty())
                {
                    this.presets.put(name, new LinkedHashMap<String, String>(this.values));
                    this.savePresets();
                    this.initGuiKeepName(name);
                }

                break;
            case 2:
                if (this.presets.containsKey(name))
                {
                    this.values.putAll(this.presets.get(name));
                    this.initGuiKeepName(name);
                }

                break;
            case 3:
                if (this.presets.remove(name) != null)
                {
                    this.savePresets();
                    this.presetIndex = -1;
                    this.initGuiKeepName("");
                }

                break;
            case 4:
                --this.page;
                this.initGui();
                break;
            case 5:
                if (!this.presets.isEmpty())
                {
                    List<String> names = new ArrayList<String>(this.presets.keySet());
                    this.presetIndex = (this.presetIndex + 1) % names.size();
                    this.initGuiKeepName(names.get(this.presetIndex));
                }

                break;
            case 6:
                ++this.page;
                this.initGui();
                break;
            case 7:
                for (String rule : this.ruleNames)
                {
                    this.values.put(rule, this.defaults.getString(rule));
                }

                this.initGui();
                break;
        }
    }

    private void initGuiKeepName(String name)
    {
        this.initGui();
        this.presetName.setText(name);
    }

    protected void keyTyped(char typedChar, int keyCode) throws IOException
    {
        if (keyCode == 1)
        {
            this.actionPerformed(new GuiButton(0, 0, 0, 0, 0, "Done"));
            return;
        }

        if (this.presetName.isFocused())
        {
            this.presetName.textboxKeyTyped(typedChar, keyCode);
            return;
        }

        for (int i = 0; i < this.fields.size(); ++i)
        {
            GuiTextField field = this.fields.get(i);

            if (field.isFocused())
            {
                boolean numeric = this.defaults.areSameType(this.fieldRules.get(i), GameRules.ValueType.NUMERICAL_VALUE);

                if (!numeric || Character.isDigit(typedChar) || typedChar == '-' || keyCode == 14 || keyCode == 211 || keyCode == 203 || keyCode == 205 || keyCode == 199 || keyCode == 207)
                {
                    field.textboxKeyTyped(typedChar, keyCode);
                }

                return;
            }
        }

        super.keyTyped(typedChar, keyCode);
    }

    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException
    {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        this.presetName.mouseClicked(mouseX, mouseY, mouseButton);

        for (GuiTextField field : this.fields)
        {
            field.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    public void updateScreen()
    {
        this.presetName.updateCursorCounter();

        for (GuiTextField field : this.fields)
        {
            field.updateCursorCounter();
        }
    }

    public void onGuiClosed()
    {
        this.commitFields();
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        this.drawDefaultBackground();
        this.drawCenteredString(this.fontRendererObj, "Game Rules", this.width / 2, 15, 16777215);
        int pages = (this.ruleNames.length + this.perPage - 1) / this.perPage;
        this.drawCenteredString(this.fontRendererObj, "Page " + (this.page + 1) + " of " + Math.max(1, pages) + "  (yellow = changed)", this.width / 2, 27, 10526880);

        for (int i = 0; i < this.rowRules.size(); ++i)
        {
            String rule = this.rowRules.get(i);
            boolean changed = !this.values.get(rule).equals(this.defaults.getString(rule));
            this.drawString(this.fontRendererObj, rule, this.width / 2 - 155, 46 + i * 22, changed ? 16776960 : 16777215);
        }

        this.drawString(this.fontRendererObj, "Preset name:", this.width / 2 - 155, this.height - 88, 10526880);

        for (GuiTextField field : this.fields)
        {
            field.drawTextBox();
        }

        this.presetName.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
