package io.github.survivatica.companion.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

import fi.dy.masa.malilib.event.InitializationHandler;

import io.github.survivatica.companion.InitHandler;
import io.github.survivatica.companion.SurvivaticaMod;

/** Client entry point. MaLiLib and Litematica are needed on the client only (a server runs without them). */
public class SurvivaticaClient implements ClientModInitializer
{
    @Override
    public void onInitializeClient()
    {
        if (!FabricLoader.getInstance().isModLoaded("malilib") || !FabricLoader.getInstance().isModLoaded("litematica"))
        {
            SurvivaticaMod.LOGGER.error("Survivatica Companion needs MaLiLib and Litematica on the client: client features disabled");
            return;
        }

        ClientNet.init();
        // MaLiLib calls InitHandler once the game is ready (configs, hotkeys, GUI).
        InitializationHandler.getInstance().registerInitializationHandler(new InitHandler());
    }
}
