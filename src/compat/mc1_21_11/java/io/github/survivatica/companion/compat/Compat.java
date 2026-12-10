package io.github.survivatica.companion.compat;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;

import io.github.survivatica.companion.Reference;

/** Shims for Minecraft 1.21.11 (common side). Same API in every src/compat folder. */
public final class Compat
{
    private Compat()
    {
    }

    public static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String path)
    {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Reference.MOD_ID, path));
    }

    public static boolean hasPermission(ServerPlayer player, int level)
    {
        return level <= 0 || player.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(Math.min(level, 4))));
    }
}
