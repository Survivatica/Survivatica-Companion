package io.github.survivatica.companion;

import net.fabricmc.loader.api.FabricLoader;

public final class Reference
{
    public static final String MOD_ID = "survivatica";
    public static final String MOD_NAME = "Survivatica Companion";
    public static final String MOD_VERSION = FabricLoader.getInstance()
            .getModContainer(MOD_ID)
            .map(c -> c.getMetadata().getVersion().getFriendlyString())
            .orElse("dev");

    private Reference()
    {
    }
}
