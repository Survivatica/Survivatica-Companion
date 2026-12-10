package io.github.survivatica.companion.gui;

import java.util.ArrayList;
import java.util.List;

import fi.dy.masa.malilib.gui.GuiConfigsBase;

import io.github.survivatica.companion.Reference;
import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.config.Hotkeys;

/** Single-page config screen (generic options, then hotkeys). Tabs come later if needed. */
public class GuiConfigs extends GuiConfigsBase
{
    public GuiConfigs()
    {
        super(10, 30, Reference.MOD_ID, null, "survivatica.gui.title.configs", Reference.MOD_VERSION);
    }

    @Override
    public List<ConfigOptionWrapper> getConfigs()
    {
        List<ConfigOptionWrapper> configs = new ArrayList<>();
        configs.addAll(ConfigOptionWrapper.createFor(Configs.Generic.OPTIONS));
        configs.addAll(ConfigOptionWrapper.createFor(Hotkeys.HOTKEY_LIST));
        return configs;
    }
}
