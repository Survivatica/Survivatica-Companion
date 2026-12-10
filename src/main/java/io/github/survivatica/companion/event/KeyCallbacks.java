package io.github.survivatica.companion.event;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.hotkeys.KeyCallbackToggleBooleanConfigWithMessage;

import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.config.Hotkeys;
import io.github.survivatica.companion.distribution.DistributionController;
import io.github.survivatica.companion.gui.GuiConfigs;
import io.github.survivatica.companion.zone.ZoneManager;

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

        Configs.Rendering.RENDER_ZONES.getKeybind().setCallback(new KeyCallbackToggleBooleanConfigWithMessage(Configs.Rendering.RENDER_ZONES));

        ZoneManager zones = ZoneManager.getInstance();
        Hotkeys.SET_STORAGE_ZONE.getKeybind().setCallback((action, key) -> zones.setStorageFromSelection());
        Hotkeys.SET_INPUT_ZONE.getKeybind().setCallback((action, key) -> zones.setInputFromSelection());
        Hotkeys.ASSIGN_OUTPUT_ZONE.getKeybind().setCallback((action, key) -> zones.assignOutputFromSelection());
        Hotkeys.NEXT_OUTPUT_REGION.getKeybind().setCallback((action, key) -> zones.stepRegion(1));
        Hotkeys.PREVIOUS_OUTPUT_REGION.getKeybind().setCallback((action, key) -> zones.stepRegion(-1));
        Hotkeys.CLEAR_OUTPUT_ZONE.getKeybind().setCallback((action, key) -> zones.clearCurrentOutput());
        Hotkeys.SHOW_ZONES.getKeybind().setCallback((action, key) -> zones.showSummary());
        Hotkeys.PREVIEW_DISTRIBUTION.getKeybind().setCallback((action, key) -> DistributionController.INSTANCE.preview());
        Hotkeys.EXECUTE_DISTRIBUTION.getKeybind().setCallback((action, key) -> DistributionController.INSTANCE.execute());
        Hotkeys.UNDO_DISTRIBUTION.getKeybind().setCallback((action, key) -> DistributionController.INSTANCE.undo());
    }
}
