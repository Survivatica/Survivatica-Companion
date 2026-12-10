package io.github.survivatica.companion.compat;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import io.github.survivatica.companion.Reference;

/** Shims for Minecraft 1.21.6 to 1.21.10 (common side). Same API in every src/compat folder. */
public final class Compat
{
    private Compat()
    {
    }

    public static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String path)
    {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, path));
    }

    public static boolean hasPermission(ServerPlayer player, int level)
    {
        return level <= 0 || player.hasPermissions(level);
    }
}
