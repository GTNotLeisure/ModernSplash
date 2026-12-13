package gkappa.modernsplash.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.common.config.Property.Type;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.config.GuiButtonExt;
import cpw.mods.fml.client.config.GuiConfig;
import cpw.mods.fml.client.config.GuiConfigEntries;
import cpw.mods.fml.client.config.GuiConfigEntries.IConfigEntry;
import cpw.mods.fml.client.config.GuiConfigEntries.StringEntry;
import cpw.mods.fml.client.config.IConfigElement;
import gkappa.modernsplash.CustomSplash;
import gkappa.modernsplash.ModernSplash;
import gkappa.modernsplash.Reference;
import gkappa.modernsplash.SplashConfig;
import gkappa.modernsplash.SplashProperties;

public class SplashConfigScreen extends GuiConfig {

    private static final String PREFIX = "modernsplash.config.";
    private static final int DONE = 2000;
    private static final int STARTUP = 2010;
    private static final int RELOAD = 2011;
    private static final int APPLY = 2012;

    public SplashConfigScreen(GuiScreen parent) {
        super(
            parent,
            elements(),
            Reference.MOD_ID,
            false,
            false,
            "ModernSplash  /  splash.properties",
            I18n.format(PREFIX + "hint"));
    }

    @SuppressWarnings("rawtypes")
    private static List<IConfigElement> elements() {
        Properties values = SplashProperties.read();
        List<IConfigElement> entries = new ArrayList<>();
        SplashProperties.DEFAULTS.forEach((key, fallback) -> {
            String value = values.getProperty(key, fallback);
            Type type = "true".equals(fallback) || "false".equals(fallback) ? Type.BOOLEAN : Type.STRING;
            Property property = new Property(key, value, type, PREFIX + key).setDefaultValue(fallback);
            if (fallback.startsWith("0x")) property.setConfigEntryClass(ColorEntry.class);
            entries.add(new ConfigElement<>(property));
        });
        return entries;
    }

    @Override
    public void initGui() {
        super.initGui();
        entryList.top = 55;
        int half = Math.min(155, width / 2 - 6);
        int left = width / 2 - half;
        int bottom = height - 29;
        int actionWidth = half - 29;
        for (GuiButton button : buttonList) {
            switch (button.id) {
                case DONE -> {
                    button.xPosition = left;
                    button.width = actionWidth;
                }
                case 2001, 2002 -> {
                    button.width = 22;
                    button.displayString = "";
                    button.xPosition = width / 2 + half - (button.id == 2001 ? 22 : 48);
                }
                // The global checkbox only affects nested categories.
                case 2003 -> button.visible = false;
            }
        }
        buttonList.add(
            new GuiButtonExt(APPLY, left + actionWidth + 4, bottom, actionWidth, 20, I18n.format(PREFIX + "apply")));
        buttonList.add(new GuiButtonExt(STARTUP, left, 31, half - 2, 20, I18n.format(PREFIX + "startup")));
        buttonList.add(new GuiButtonExt(RELOAD, width / 2 + 2, 31, half - 2, 20, I18n.format(PREFIX + "reload")));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        titleLine2 = I18n.format(PREFIX + "hint");
        if (button.id != STARTUP && button.id != RELOAD && button.id != DONE && button.id != APPLY) {
            super.actionPerformed(button);
            return;
        }
        if (button.id == DONE && !entryList.hasChangedEntry(true)) {
            super.actionPerformed(button);
            return;
        }

        Properties draft = new Properties();
        for (IConfigEntry<?> entry : entryList.listEntries) {
            String key = entry.getConfigElement()
                .getName();
            String value = entry.getCurrentValue()
                .toString()
                .trim();
            if (!SplashProperties.valid(key, value)) {
                titleLine2 = EnumChatFormatting.RED + I18n.format(PREFIX + "invalid", I18n.format(PREFIX + key));
                return;
            }
            draft.setProperty(key, value);
        }

        if (button.id == STARTUP || button.id == RELOAD) {
            mc.displayGuiScreen(new SplashPreviewScreen(this, SplashConfig.from(draft), button.id == STARTUP));
            return;
        }

        try {
            CustomSplash.saveAndApply(draft);
        } catch (IOException e) {
            ModernSplash.LOGGER.error("Could not save splash.properties", e);
            titleLine2 = EnumChatFormatting.RED + I18n.format(PREFIX + "saveFailed");
            return;
        } catch (RuntimeException e) {
            assetError(e);
            return;
        }

        if (button.id == DONE) {
            super.actionPerformed(button);
        } else {
            int scroll = entryList.getAmountScrolled();
            configElements.clear();
            configElements.addAll(elements());
            needsRefresh = true;
            setWorldAndResolution(mc, width, height);
            entryList.scrollBy(scroll);
            titleLine2 = EnumChatFormatting.GREEN + I18n.format(PREFIX + "saved");
        }
    }

    public void assetError(RuntimeException error) {
        ModernSplash.LOGGER.warn("Could not display splash artwork", error);
        titleLine2 = EnumChatFormatting.RED + I18n.format(PREFIX + "assetFailed");
    }

    public static class ColorEntry extends StringEntry {

        private String lastText;
        private int color;

        public ColorEntry(GuiConfig screen, GuiConfigEntries entries, IConfigElement<?> element) {
            super(screen, entries, element);
        }

        @Override
        public int getLabelWidth() {
            return super.getLabelWidth() + 16;
        }

        @Override
        public void drawEntry(int index, int x, int y, int width, int height, Tessellator tessellator, int mouseX,
            int mouseY, boolean selected) {
            String text = textFieldValue.getText()
                .trim();
            if (!text.equals(lastText)) {
                lastText = text;
                isValidValue = SplashProperties.valid(configElement.getName(), text);
                color = isValidValue ? 0xFF000000 | Integer.decode(text) : 0xFF202020;
            }
            super.drawEntry(index, x, y, width, height, tessellator, mouseX, mouseY, selected);
            int left = owningEntryList.controlX - 17;
            Gui.drawRect(left, y + 2, left + 13, y + 15, isValidValue ? 0xFFAAAAAA : 0xFFFF5555);
            Gui.drawRect(left + 1, y + 3, left + 12, y + 14, color);
            GL11.glColor4f(1, 1, 1, 1);
        }
    }
}
