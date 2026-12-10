package io.github.survivatica.companion.zone;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ZoneBoxTest
{
    @Test
    void cornersInAnyOrder()
    {
        ZoneBox box = ZoneBox.of(5, 70, -3, 1, 64, -8);
        assertEquals(new ZoneBox(1, 64, -8, 5, 70, -3), box);
    }

    @Test
    void volumeAndContainsAreInclusive()
    {
        ZoneBox box = ZoneBox.of(0, 0, 0, 1, 2, 3);
        assertEquals(2 * 3 * 4, box.volume());
        assertTrue(box.contains(0, 0, 0));
        assertTrue(box.contains(1, 2, 3));
        assertFalse(box.contains(2, 0, 0));
        assertEquals(1, ZoneBox.of(7, 7, 7, 7, 7, 7).volume());
    }

    @Test
    void zoneChecksDimension()
    {
        Zone zone = new Zone("minecraft:overworld", java.util.List.of(ZoneBox.of(0, 0, 0, 10, 10, 10)));
        assertTrue(zone.contains("minecraft:overworld", 5, 5, 5));
        assertFalse(zone.contains("minecraft:the_nether", 5, 5, 5));
        assertFalse(zone.contains("minecraft:overworld", 11, 5, 5));
    }
}
