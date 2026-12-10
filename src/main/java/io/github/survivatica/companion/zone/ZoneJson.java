package io.github.survivatica.companion.zone;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.github.survivatica.companion.util.Nullable;

/**
 * JSON form of {@link ZoneData}. Kept free of Minecraft types so it can be unit tested.
 * <pre>
 * { "version": 1,
 *   "storage": { "dimension": "minecraft:overworld", "boxes": [{ "from": "0 60 0", "to": "10 64 10" }, ...] },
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

    public static JsonObject writeZone(Zone zone)
    {
        JsonObject obj = new JsonObject();
        obj.addProperty("dimension", zone.dimension());
        JsonArray boxes = new JsonArray();

        for (ZoneBox box : zone.boxes())
        {
            JsonObject b = new JsonObject();
            b.addProperty("from", box.minX() + " " + box.minY() + " " + box.minZ());
            b.addProperty("to", box.maxX() + " " + box.maxY() + " " + box.maxZ());
            boxes.add(b);
        }

        obj.add("boxes", boxes);
        return obj;
    }

    @Nullable
    public static Zone readZone(JsonElement element)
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
                JsonObject b = e.getAsJsonObject();
                int[] from = parseXyz(b.get("from").getAsString());
                int[] to = parseXyz(b.get("to").getAsString());
                boxes.add(ZoneBox.of(from[0], from[1], from[2], to[0], to[1], to[2]));
            }
            catch (RuntimeException ignored)
            {
                // skip a malformed box
            }
        }

        return boxes.isEmpty() ? null : new Zone(obj.get("dimension").getAsString(), boxes);
    }

    private static int[] parseXyz(String text)
    {
        String[] parts = text.trim().split("\\s+");

        if (parts.length != 3)
        {
            throw new IllegalArgumentException("expected 'x y z': " + text);
        }

        return new int[] { Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]) };
    }
}
