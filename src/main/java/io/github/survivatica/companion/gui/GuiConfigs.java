package io.github.survivatica.companion.gui;

import java.util.ArrayList;
import java.util.List;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.util.StringUtils;

import io.github.survivatica.companion.Reference;
import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.config.Hotkeys;

/**
 * Config screen with tabs. Reachable with K+C, from Mod Menu, and from any MaLiLib config screen
 * (Litematica's included) through MaLiLib's mod switcher drop-down in the top right corner.
 */
public class GuiConfigs extends GuiConfigsBase
{
    public enum Tab
    {
        GENERIC("survivatica.gui.tab.generic"),
        RENDERING("survivatica.gui.tab.rendering"),
        COLORS("survivatica.gui.tab.colors"),
        HOTKEYS("survivatica.gui.tab.hotkeys");

        private final String translationKey;

        Tab(String translationKey)
        {
            this.translationKey = translationKey;
        }

        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }
    }

    private static Tab currentTab = Tab.GENERIC;

    public GuiConfigs()
    {
        super(10, 50, Reference.MOD_ID, null, "survivatica.gui.title.configs", Reference.MOD_VERSION);
    }

    public static Tab getCurrentTab()
    {
        return currentTab;
    }

    public static void setCurrentTab(Tab tab)
    {
        currentTab = tab;
    }

    @Override
    public void initGui()
    {
        super.initGui();
        this.clearOptions();

        int x = 10;
        int y = 26;

        for (Tab tab : Tab.values())
        {
            ButtonGeneric button = new ButtonGeneric(x, y, -1, 20, tab.getDisplayName());
            button.setEnabled(currentTab != tab);
            this.addButton(button, new TabListener(tab, this));
            x += button.getWidth() + 2;
        }
    }

    @Override
    protected int getConfigWidth()
    {
        return switch (currentTab)
        {
            case COLORS -> 100;
            case HOTKEYS -> 200;
            default -> 120;
        };
    }

    @Override
    public List<ConfigOptionWrapper> getConfigs()
    {
        List<? extends IConfigBase> configs = switch (currentTab)
        {
            case GENERIC -> Configs.Generic.OPTIONS;
            case RENDERING -> Configs.Rendering.OPTIONS;
            case COLORS -> Configs.Colors.OPTIONS;
            case HOTKEYS -> Hotkeys.HOTKEY_LIST;
        };

        return new ArrayList<>(ConfigOptionWrapper.createFor(configs));
    }

    private record TabListener(Tab tab, GuiConfigs gui) implements IButtonActionListener
    {
        @Override
        public void actionPerformedWithButton(ButtonBase button, int mouseButton)
        {
            currentTab = this.tab;
            this.gui.reCreateListWidget();
            this.gui.getListWidget().resetScrollbarPosition();
            this.gui.initGui();
        }
    }
}
