package io.github.survivatica.companion.event;

import io.github.survivatica.companion.util.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import fi.dy.masa.malilib.interfaces.IWorldLoadListener;

import io.github.survivatica.companion.storage.StorageTotals;
import io.github.survivatica.companion.zone.ZoneManager;

public class WorldLoadListener implements IWorldLoadListener
{
    @Override
    public void onWorldLoadPost(@Nullable ClientLevel worldBefore, @Nullable ClientLevel worldAfter, Minecraft mc)
    {
        ZoneManager.getInstance().onWorldChanged(mc);

        if (worldAfter == null)
        {
            StorageTotals.clear();
        }
    }
}
