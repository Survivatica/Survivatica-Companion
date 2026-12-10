package io.github.survivatica.companion.config;

import java.nio.file.Files;
import java.nio.file.Path;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import fi.dy.masa.malilib.util.FileUtils;
import fi.dy.masa.malilib.util.JsonUtils;

import io.github.survivatica.companion.Reference;
import io.github.survivatica.companion.SurvivaticaCompanion;

/** Global mod options, saved to config/survivatica.json. Per-world data (zones) lives in the world save. */
public class Configs implements IConfigHandler
{
    private static final String CONFIG_FILE_NAME = Reference.MOD_ID + ".json";
    private static final String GENERIC_KEY = Reference.MOD_ID + ".config.generic";
    private static final String RENDERING_KEY = Reference.MOD_ID + ".config.rendering";
    private static final String COLORS_KEY = Reference.MOD_ID + ".config.colors";

    public static class Generic
    {
        public static final ConfigBoolean COUNT_STORAGE_ZONE      = new ConfigBoolean("countStorageZone", true).apply(GENERIC_KEY);
        public static final ConfigInteger STORAGE_SCAN_INTERVAL   = new ConfigInteger("storageScanInterval", 20, 5, 1200).apply(GENERIC_KEY);
        public static final ConfigInteger PREVIEW_VALIDITY        = new ConfigInteger("previewValidity", 120, 10, 3600).apply(GENERIC_KEY);
        public static final ConfigBoolean DEBUG_LOGGING           = new ConfigBoolean("debugLogging", false).apply(GENERIC_KEY);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                COUNT_STORAGE_ZONE,
                STORAGE_SCAN_INTERVAL,
                PREVIEW_VALIDITY,
                DEBUG_LOGGING
        );
    }

    public static class Rendering
    {
        public static final ConfigBooleanHotkeyed RENDER_ZONES    = new ConfigBooleanHotkeyed("renderZones", true, "K,R").apply(RENDERING_KEY);
        public static final ConfigBoolean RENDER_STORAGE          = new ConfigBoolean("renderStorage", true).apply(RENDERING_KEY);
        public static final ConfigBoolean RENDER_INPUT            = new ConfigBoolean("renderInput", true).apply(RENDERING_KEY);
        public static final ConfigBoolean RENDER_OUTPUTS          = new ConfigBoolean("renderOutputs", true).apply(RENDERING_KEY);
        public static final ConfigBoolean RENDER_LABELS           = new ConfigBoolean("renderLabels", true).apply(RENDERING_KEY);
        public static final ConfigInteger RENDER_DISTANCE         = new ConfigInteger("renderDistance", 128, 16, 1024).apply(RENDERING_KEY);
        public static final ConfigDouble LINE_WIDTH               = new ConfigDouble("lineWidth", 2.0, 0.5, 10.0).apply(RENDERING_KEY);
        public static final ConfigDouble LABEL_SCALE              = new ConfigDouble("labelScale", 0.03, 0.005, 0.2).apply(RENDERING_KEY);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RENDER_ZONES,
                RENDER_STORAGE,
                RENDER_INPUT,
                RENDER_OUTPUTS,
                RENDER_LABELS,
                RENDER_DISTANCE,
                LINE_WIDTH,
                LABEL_SCALE
        );

        public static final ImmutableList<IHotkey> HOTKEY_LIST = ImmutableList.of(
                RENDER_ZONES
        );
    }

    public static class Colors
    {
        public static final ConfigColor STORAGE         = new ConfigColor("storageColor",        "#FF40D060").apply(COLORS_KEY);
        public static final ConfigColor INPUT           = new ConfigColor("inputColor",          "#FF4090FF").apply(COLORS_KEY);
        public static final ConfigColor OUTPUT          = new ConfigColor("outputColor",         "#FFFFA030").apply(COLORS_KEY);
        public static final ConfigColor CURRENT_REGION  = new ConfigColor("currentRegionColor",  "#FFFFFF50").apply(COLORS_KEY);
        public static final ConfigColor OUTPUT_TOO_SMALL= new ConfigColor("outputTooSmallColor", "#FFFF3030").apply(COLORS_KEY);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STORAGE,
                INPUT,
                OUTPUT,
                CURRENT_REGION,
                OUTPUT_TOO_SMALL
        );
    }

    public static void loadFromFile()
    {
        Path configFile = FileUtils.getConfigDirectoryAsPath().resolve(CONFIG_FILE_NAME);

        if (Files.isReadable(configFile))
        {
            JsonElement element = JsonUtils.parseJsonFileAsPath(configFile);

            if (element != null && element.isJsonObject())
            {
                JsonObject root = element.getAsJsonObject();
                ConfigUtils.readConfigBase(root, "Generic", Generic.OPTIONS);
                ConfigUtils.readConfigBase(root, "Rendering", Rendering.OPTIONS);
                ConfigUtils.readConfigBase(root, "Colors", Colors.OPTIONS);
                ConfigUtils.readConfigBase(root, "Hotkeys", Hotkeys.HOTKEY_LIST);
            }
            else
            {
                SurvivaticaCompanion.LOGGER.error("Failed to load config file '{}'", configFile.toAbsolutePath());
            }
        }
    }

    public static void saveToFile()
    {
        Path dir = FileUtils.getConfigDirectoryAsPath();
        FileUtils.createDirectoriesIfMissing(dir);

        if (Files.isDirectory(dir))
        {
            JsonObject root = new JsonObject();
            ConfigUtils.writeConfigBase(root, "Generic", Generic.OPTIONS);
            ConfigUtils.writeConfigBase(root, "Rendering", Rendering.OPTIONS);
            ConfigUtils.writeConfigBase(root, "Colors", Colors.OPTIONS);
            ConfigUtils.writeConfigBase(root, "Hotkeys", Hotkeys.HOTKEY_LIST);
            JsonUtils.writeJsonToFileAsPath(root, dir.resolve(CONFIG_FILE_NAME));
        }
    }

    @Override
    public void load()
    {
        loadFromFile();
    }

    @Override
    public void save()
    {
        saveToFile();
    }
}
