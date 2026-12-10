package io.github.survivatica.companion.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.player.Player;

import fi.dy.masa.litematica.materials.MaterialListEntry;
import fi.dy.masa.litematica.materials.MaterialListUtils;
import fi.dy.masa.malilib.util.ItemType;
import it.unimi.dsi.fastutil.objects.Object2IntMap;

import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.storage.StorageTotals;

/**
 * Litematica computes "available" (player inventory + optional ender chest cache) in this one method.
 * We add the storage zone on top: available = inventory + zone.
 */
@Mixin(value = MaterialListUtils.class, remap = false)
public abstract class MaterialListUtilsMixin
{
    @Inject(method = "updateAvailableCounts", at = @At("TAIL"))
    private static void survivatica$addStorageZone(List<MaterialListEntry> list, Player player, CallbackInfo ci)
    {
        if (player == null || !Configs.Generic.COUNT_STORAGE_ZONE.getBooleanValue())
        {
            return;
        }

        Object2IntMap<ItemType> zone = StorageTotals.get();

        if (zone.isEmpty())
        {
            return;
        }

        for (MaterialListEntry entry : list)
        {
            int extra = zone.getInt(new ItemType(entry.getStack(), true, false));

            if (extra > 0)
            {
                entry.setCountAvailable(entry.getCountAvailable() + extra);
            }
        }
    }
}
