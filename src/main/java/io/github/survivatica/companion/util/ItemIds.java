package io.github.survivatica.companion.util;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Item ids as strings ("minecraft:stone"), and item count maps in JSON. */
public final class ItemIds
{
    private static volatile Map<String, Item> byId;

    private ItemIds()
    {
    }

    public static String id(Item item)
    {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    @Nullable
    public static Item item(String id)
    {
        Map<String, Item> map = byId;

        if (map == null)
        {
            map = new HashMap<>();
            for (Item item : BuiltInRegistries.ITEM) map.put(id(item), item);
            byId = map;
        }

        Item item = map.get(id.contains(":") ? id : "minecraft:" + id);
        return item == Items.AIR ? null : item;
    }

    public static JsonObject write(Map<Item, Long> counts)
    {
        JsonObject json = new JsonObject();
        counts.forEach((item, n) -> json.addProperty(id(item), n));
        return json;
    }

    /** Unknown items and non-positive counts are skipped. */
    public static Map<Item, Long> read(@Nullable JsonObject json)
    {
        Map<Item, Long> counts = new LinkedHashMap<>();

        if (json == null)
        {
            return counts;
        }

        for (Map.Entry<String, JsonElement> e : json.entrySet())
        {
            Item item = item(e.getKey());
            long n = e.getValue().isJsonPrimitive() ? e.getValue().getAsLong() : 0;

            if (item != null && n > 0)
            {
                counts.merge(item, n, Long::sum);
            }
        }

        return counts;
    }
}
