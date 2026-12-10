package io.github.survivatica.companion.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

import io.github.survivatica.companion.gui.GuiConfigs;

/** Mod Menu's "Configure" button opens our config screen. Only loaded when Mod Menu is installed. */
public class ModMenuImpl implements ModMenuApi
{
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory()
    {
        return parent -> {
            GuiConfigs gui = new GuiConfigs();
            gui.setParent(parent);
            return gui;
        };
    }
}
