package io.github.survivatica.companion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;

import io.github.survivatica.companion.net.Payloads;
import io.github.survivatica.companion.server.CompanionServer;

/**
 * Common entry point, run on the client and on a dedicated server. The server side (zones, storage scan,
 * distribution) runs on whatever server the player is on: the integrated server in singleplayer, or a
 * dedicated server that has this mod. Nothing here may touch client classes, MaLiLib or Litematica.
 */
public class SurvivaticaMod implements ModInitializer
{
    public static final Logger LOGGER = LoggerFactory.getLogger(Reference.MOD_ID);

    @Override
    public void onInitialize()
    {
        Payloads.register();
        CompanionServer.init();
    }
}
