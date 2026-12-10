package io.github.survivatica.companion;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.event.InputEventHandler;
import fi.dy.masa.malilib.event.RenderEventHandler;
import fi.dy.masa.malilib.event.WorldLoadHandler;
import fi.dy.masa.malilib.interfaces.IInitializationHandler;
import fi.dy.masa.malilib.registry.Registry;
import fi.dy.masa.malilib.util.data.ModInfo;

import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.event.InputHandler;
import io.github.survivatica.companion.event.KeyCallbacks;
import io.github.survivatica.companion.event.WorldLoadListener;
import io.github.survivatica.companion.gui.GuiConfigs;
import io.github.survivatica.companion.render.ZoneRenderer;
import io.github.survivatica.companion.storage.StorageScanner;

public class InitHandler implements IInitializationHandler
{
    @Override
    public void registerModHandlers()
    {
        ConfigManager.getInstance().registerConfigHandler(Reference.MOD_ID, new Configs());
        Registry.CONFIG_SCREEN.registerConfigScreenFactory(
                new ModInfo(Reference.MOD_ID, Reference.MOD_NAME, GuiConfigs::new));

        InputEventHandler.getKeybindManager().registerKeybindProvider(InputHandler.getInstance());
        KeyCallbacks.init();

        WorldLoadHandler.getInstance().registerWorldLoadPostHandler(new WorldLoadListener());
        ServerTickEvents.END_SERVER_TICK.register(StorageScanner.INSTANCE::onServerTick);
        RenderEventHandler.getInstance().registerWorldLastRenderer(new ZoneRenderer());

        SurvivaticaCompanion.LOGGER.info("{} {} initialized", Reference.MOD_NAME, Reference.MOD_VERSION);
    }
}
