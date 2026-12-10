package io.github.survivatica.companion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ClientModInitializer;

import fi.dy.masa.malilib.event.InitializationHandler;

public class SurvivaticaCompanion implements ClientModInitializer
{
    public static final Logger LOGGER = LoggerFactory.getLogger(Reference.MOD_ID);

    @Override
    public void onInitializeClient()
    {
        // MaLiLib calls InitHandler once the game is ready (configs, hotkeys, GUI).
        InitializationHandler.getInstance().registerInitializationHandler(new InitHandler());
    }
}
