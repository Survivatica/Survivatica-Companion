package io.github.survivatica.companion.distribution;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.item.Item;

/**
 * Stack size used to pack items. Vanilla by default; {@link #override} is the hook for custom stack sizes
 * (e.g. water buckets stacking to 64 on modded setups), not exposed in the config yet.
 */
public final class StackSizes
{
    private static final Map<Item, Integer> OVERRIDES = new ConcurrentHashMap<>();

    private StackSizes()
    {
    }

    public static int max(Item item)
    {
        Integer custom = OVERRIDES.get(item);
        return custom != null ? custom : Math.max(1, item.getDefaultMaxStackSize());
    }

    public static void override(Item item, int size)
    {
        OVERRIDES.put(item, Math.max(1, Math.min(99, size)));
    }

    public static void clearOverrides()
    {
        OVERRIDES.clear();
    }
}
