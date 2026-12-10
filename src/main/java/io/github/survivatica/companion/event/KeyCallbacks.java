package io.github.survivatica.companion.event;

import fi.dy.masa.malilib.gui.GuiBase;

import io.github.survivatica.companion.config.Hotkeys;
import io.github.survivatica.companion.gui.GuiConfigs;

public final class KeyCallbacks
{
    private KeyCallbacks()
    {
    }

    public static void init()
    {
        Hotkeys.OPEN_CONFIG_GUI.getKeybind().setCallback((action, key) -> {
            GuiBase.openGui(new GuiConfigs());
            return true;
        });
    }
}
