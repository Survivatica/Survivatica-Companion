package io.github.survivatica.companion.zone;

import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ZoneJsonTest
{
    @Test
    void roundTrip()
    {
        ZoneData data = new ZoneData();
        data.setStorage(new Zone("minecraft:overworld", List.of(ZoneBox.of(0, 60, 0, 10, 64, 10), ZoneBox.of(20, 60, 0, 25, 62, 4))));
        data.setInput(new Zone("minecraft:overworld", List.of(ZoneBox.of(-5, 60, -5, -1, 61, -1))));
        data.setPlacementName("castle");
        data.setOutput("Region_10", new Zone("minecraft:overworld", List.of(ZoneBox.of(1, 1, 1, 2, 2, 2))));
        data.setOutput("Region_02", new Zone("minecraft:overworld", List.of(ZoneBox.of(3, 3, 3, 4, 4, 4))));

        JsonObject json = JsonParser.parseString(ZoneJson.write(data).toString()).getAsJsonObject();
        ZoneData back = ZoneJson.read(json);

        assertEquals(data.getStorage(), back.getStorage());
        assertEquals(data.getInput(), back.getInput());
        assertEquals("castle", back.getPlacementName());
        assertEquals(List.of("Region_02", "Region_10"), List.copyOf(back.getOutputs().keySet()));
        assertEquals(data.getOutputs(), back.getOutputs());
    }

    @Test
    void malformedEntriesAreSkipped()
    {
        String text = """
            { "version": 1,
              "storage": { "dimension": "minecraft:overworld", "boxes": [{"from": "1 1 1", "to": "0 0 0"}, {"from": "1 2", "to": "3 4 5"}, "x", {"to": "1 1 1"}] },
              "input": { "boxes": [{"from": "0 0 0", "to": "1 1 1"}] },
              "outputs": { "Region_01": { "dimension": "minecraft:overworld", "boxes": [] } } }
            """;
        ZoneData data = ZoneJson.read(JsonParser.parseString(text).getAsJsonObject());

        assertEquals(List.of(ZoneBox.of(0, 0, 0, 1, 1, 1)), data.getStorage().boxes());
        assertNull(data.getInput());
        assertTrue(data.getOutputs().isEmpty());
    }

    @Test
    void emptyFileGivesEmptyData()
    {
        ZoneData data = ZoneJson.read(new JsonObject());
        assertNull(data.getStorage());
        assertNull(data.getInput());
        assertTrue(data.getOutputs().isEmpty());
    }
}
