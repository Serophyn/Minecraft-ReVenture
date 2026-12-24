package net.minecraft.client.renderer;

import com.google.common.collect.Ordering;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Container;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

public abstract class InventoryEffectRenderer extends GuiContainer
{
    /** Narrowest space to the right that still fits effect names. Below this only the icons are shown. */
    private static final int MIN_NAMED_WIDTH = 110;
    private static final int FULL_WIDTH = 140;
    private static final int ICON_WIDTH = 32;

    public InventoryEffectRenderer(Container inventorySlotsIn)
    {
        super(inventorySlotsIn);
    }

    /**
     * Adds the buttons (and other controls) to the screen in question. Called when the GUI is displayed and when the
     * window resizes, the buttonList is cleared beforehand.
     */
    public void initGui()
    {
        super.initGui();
        this.updateActivePotionEffects();
    }

    protected void updateActivePotionEffects()
    {
        // the window stays centered; effects are listed to the right of it
        this.guiLeft = (this.width - this.xSize) / 2;
    }

    private int effectsLeft()
    {
        return this.guiLeft + this.xSize + 2;
    }

    private int effectWidth()
    {
        int space = this.width - this.effectsLeft() - 2;
        return space >= MIN_NAMED_WIDTH ? Math.min(FULL_WIDTH, space) : ICON_WIDTH;
    }

    private static int effectSpacing(int count)
    {
        return count > 5 ? 132 / (count - 1) : 33;
    }

    private static String effectName(PotionEffect effect)
    {
        String name = I18n.format(effect.getPotion().getName(), new Object[0]);
        int amplifier = effect.getAmplifier();
        return amplifier >= 1 && amplifier <= 3 ? name + " " + I18n.format("enchantment.level." + (amplifier + 1), new Object[0]) : name;
    }

    /**
     * Display the potion effects list
     */
    protected void drawBesideContainer()
    {
        Collection<PotionEffect> collection = this.mc.thePlayer.getActivePotionEffects();

        if (collection.isEmpty())
        {
            return;
        }

        int i = this.effectsLeft();
        int j = this.guiTop;
        int width = this.effectWidth();
        int spacing = effectSpacing(collection.size());
        GlStateManager.disableLighting();

        for (PotionEffect potioneffect : Ordering.natural().sortedCopy(collection))
        {
            Potion potion = potioneffect.getPotion();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            this.mc.getTextureManager().bindTexture(INVENTORY_BACKGROUND);
            // the box is drawn as its left part plus its right edge, so it can be any width
            this.drawTexturedModalRect(i, j, 0, 166, width - 4, 32);
            this.drawTexturedModalRect(i + width - 4, j, 136, 166, 4, 32);

            if (potion.hasStatusIcon())
            {
                int i1 = potion.getStatusIconIndex();

                if (i1 % 14 >= 8)
                {
                    this.mc.getTextureManager().bindTexture(NEW_EFFECT_ICONS);
                }

                this.drawTexturedModalRect(i + (width == ICON_WIDTH ? 7 : 6), j + 7, 0 + i1 % 14 * 18, 198 + i1 / 14 * 18, 18, 18);
            }

            if (width != ICON_WIDTH)
            {
                String name = effectName(potioneffect);
                int room = width - 28 - 5;

                if (this.fontRendererObj.getStringWidth(name) > room)
                {
                    name = this.fontRendererObj.trimStringToWidth(name, room - this.fontRendererObj.getStringWidth("...")) + "...";
                }

                this.fontRendererObj.drawStringWithShadow(name, (float)(i + 28), (float)(j + 6), 16777215);
                this.fontRendererObj.drawStringWithShadow(Potion.getPotionDurationString(potioneffect, 1.0F), (float)(i + 28), (float)(j + 16), 8355711);
            }

            j += spacing;
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Draws the screen and all the components in it.
     */
    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        super.drawScreen(mouseX, mouseY, partialTicks);
        this.drawEffectTooltip(mouseX, mouseY);
    }

    /** With only icons showing, pointing at one gives its name and time left. */
    private void drawEffectTooltip(int mouseX, int mouseY)
    {
        Collection<PotionEffect> collection = this.mc.thePlayer.getActivePotionEffects();
        int left = this.effectsLeft();

        if (collection.isEmpty() || this.effectWidth() != ICON_WIDTH || mouseX < left || mouseX >= left + ICON_WIDTH || mouseY < this.guiTop)
        {
            return;
        }

        List<PotionEffect> effects = Ordering.natural().sortedCopy(collection);
        int spacing = effectSpacing(effects.size());
        // squeezed boxes overlap, and the later one is on top
        int index = Math.min((mouseY - this.guiTop) / spacing, effects.size() - 1);

        if (mouseY < this.guiTop + index * spacing + 32)
        {
            PotionEffect effect = effects.get(index);
            this.drawHoveringText(Arrays.asList(new String[] {effectName(effect), Potion.getPotionDurationString(effect, 1.0F)}), mouseX, mouseY);
        }
    }
}
