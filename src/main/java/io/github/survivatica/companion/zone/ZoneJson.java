package io.github.survivatica.companion.zone;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * JSON form of {@link ZoneData}. Kept free of Minecraft types so it can be unit tested.
 * <pre>
 * { "version": 1,
 *   "storage": { "dimension": "minecraft:overworld", "boxes": [[minX,minY,minZ,maxX,maxY,maxZ], ...] },
 *   "input":   { ... },
 *   "placement": "my_build",
 *   "outputs": { "Region_01": { ... }, ... } }
 * </pre>
 */
public final class ZoneJson
{
    private ZoneJson()
    {
    }

    public static JsonObject write(ZoneData data)
    {
        JsonObject root = new JsonObject();
        root.addProperty("version", ZoneData.FORMAT_VERSION);

        if (data.getStorage() != null) root.add("storage", writeZone(data.getStorage()));
        if (data.getInput() != null) root.add("input", writeZone(data.getInput()));
        if (data.getPlacementName() != null) root.addProperty("placement", data.getPlacementName());

        JsonObject outputs = new JsonObject();

        for (Map.Entry<String, Zone> entry : data.getOutputs().entrySet())
        {
            outputs.add(entry.getKey(), writeZone(entry.getValue()));
        }

        root.add("outputs", outputs);
        return root;
    }

    /** Reads what {@link #write} produced; malformed entries are skipped rather than failing the whole file. */
    public static ZoneData read(JsonObject root)
    {
        ZoneData data = new ZoneData();
        data.setStorage(readZone(root.get("storage")));
        data.setInput(readZone(root.get("input")));

        if (root.has("placement") && root.get("placement").isJsonPrimitive())
        {
            data.setPlacementName(root.get("placement").getAsString());
        }

        if (root.has("outputs") && root.get("outputs").isJsonObject())
        {
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("outputs").entrySet())
            {
                data.setOutput(entry.getKey(), readZone(entry.getValue()));
            }
        }

        return data;
    }

    private static JsonObject writeZone(Zone zone)
    {
        JsonObject obj = new JsonObject();
        obj.addProperty("dimension", zone.dimension());
        JsonArray boxes = new JsonArray();

        for (ZoneBox box : zone.boxes())
        {
            JsonArray arr = new JsonArray();
            for (int v : box.toArray()) arr.add(v);
            boxes.add(arr);
        }

        obj.add("boxes", boxes);
        return obj;
    }

    private static Zone readZone(JsonElement element)
    {
        if (element == null || !element.isJsonObject())
        {
            return null;
        }

        JsonObject obj = element.getAsJsonObject();

        if (!obj.has("dimension") || !obj.has("boxes") || !obj.get("boxes").isJsonArray())
        {
            return null;
        }

        List<ZoneBox> boxes = new ArrayList<>();

        for (JsonElement e : obj.getAsJsonArray("boxes"))
        {
            try
            {
                JsonArray a = e.getAsJsonArray();
                boxes.add(ZoneBox.of(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(),
                                     a.get(3).getAsInt(), a.get(4).getAsInt(), a.get(5).getAsInt()));
            }
            catch (RuntimeException ignored)
            {
                // skip a malformed box
            }
        }

        return boxes.isEmpty() ? null : new Zone(obj.get("dimension").getAsString(), boxes);
    }
}
