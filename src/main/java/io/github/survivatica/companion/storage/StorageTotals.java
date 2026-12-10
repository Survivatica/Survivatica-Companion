package io.github.survivatica.companion.storage;

import net.minecraft.world.item.Item;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

/**
 * Item totals of the player's storage zone, as last sent by the server. Keyed by item, like Litematica's
 * material list (which ignores components). Read by the material list mixin.
 */
public final class StorageTotals
{
    private static volatile Object2IntMap<Item> totals = Object2IntMaps.emptyMap();

    private StorageTotals()
    {
    }

    public static Object2IntMap<Item> get()
    {
        return totals;
    }

    public static void set(Object2IntOpenHashMap<Item> newTotals)
    {
        totals = Object2IntMaps.unmodifiable(newTotals);
    }

    public static void clear()
    {
        totals = Object2IntMaps.emptyMap();
    }
}
