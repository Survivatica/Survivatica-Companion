package io.github.survivatica.companion.storage;

import fi.dy.masa.malilib.util.ItemType;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

/**
 * Item totals of the storage zone, keyed like Litematica's material list.
 * Written by the zone scanner (to come), read by the material list mixin.
 */
public final class StorageTotals
{
    private static volatile Object2IntMap<ItemType> totals = Object2IntMaps.emptyMap();

    private StorageTotals()
    {
    }

    public static Object2IntMap<ItemType> get()
    {
        return totals;
    }

    public static void set(Object2IntOpenHashMap<ItemType> newTotals)
    {
        totals = Object2IntMaps.unmodifiable(newTotals);
    }

    public static void clear()
    {
        totals = Object2IntMaps.emptyMap();
    }
}
