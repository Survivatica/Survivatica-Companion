package io.github.survivatica.companion.config;

import java.util.List;

import com.google.common.collect.ImmutableList;

import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;

import io.github.survivatica.companion.Reference;

public class Hotkeys
{
    private static final String HOTKEYS_KEY = Reference.MOD_ID + ".config.hotkeys";

    public static final ConfigHotkey OPEN_CONFIG_GUI       = new ConfigHotkey("openConfigGui",       "K,C", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey SET_STORAGE_ZONE      = new ConfigHotkey("setStorageZone",      "K,S", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey SET_INPUT_ZONE        = new ConfigHotkey("setInputZone",        "K,I", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey ASSIGN_OUTPUT_ZONE    = new ConfigHotkey("assignOutputZone",    "K,O", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey NEXT_OUTPUT_REGION    = new ConfigHotkey("nextOutputRegion",    "K,RIGHT", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey PREVIOUS_OUTPUT_REGION= new ConfigHotkey("previousOutputRegion","K,LEFT", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey CLEAR_OUTPUT_ZONE     = new ConfigHotkey("clearOutputZone",     "", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey SHOW_ZONES            = new ConfigHotkey("showZones",           "K,Z", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey PREVIEW_DISTRIBUTION  = new ConfigHotkey("previewDistribution", "K,P", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey EXECUTE_DISTRIBUTION  = new ConfigHotkey("executeDistribution", "K,D", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey UNDO_DISTRIBUTION     = new ConfigHotkey("undoDistribution", "K,U", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);

    public static final List<ConfigHotkey> HOTKEY_LIST = ImmutableList.of(
            OPEN_CONFIG_GUI,
            SET_STORAGE_ZONE,
            SET_INPUT_ZONE,
            ASSIGN_OUTPUT_ZONE,
            NEXT_OUTPUT_REGION,
            PREVIOUS_OUTPUT_REGION,
            CLEAR_OUTPUT_ZONE,
            SHOW_ZONES,
            PREVIEW_DISTRIBUTION,
            EXECUTE_DISTRIBUTION,
            UNDO_DISTRIBUTION
    );
}
