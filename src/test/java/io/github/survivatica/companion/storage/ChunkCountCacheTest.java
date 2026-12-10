package io.github.survivatica.companion.storage;

import java.util.List;
import java.util.Set;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.junit.jupiter.api.Test;

import io.github.survivatica.companion.zone.Zone;
import io.github.survivatica.companion.zone.ZoneBox;

import static org.junit.jupiter.api.Assertions.*;

class ChunkCountCacheTest
{
    private static Object2IntOpenHashMap<String> counts(Object... kv)
    {
        Object2IntOpenHashMap<String> map = new Object2IntOpenHashMap<>();
        for (int i = 0; i < kv.length; i += 2) map.addTo((String) kv[i], (Integer) kv[i + 1]);
        return map;
    }

    @Test
    void totalSumsChunksAndKeepsUntouchedOnes()
    {
        ChunkCountCache<String> cache = new ChunkCountCache<>();
        cache.put(1L, counts("stone", 64, "glass", 10));
        cache.put(2L, counts("stone", 36));
        assertEquals(counts("stone", 100, "glass", 10), cache.total());

        // chunk 2 rescanned (emptied), chunk 1 unloaded: keeps its last known counts
        cache.put(2L, counts());
        assertEquals(counts("stone", 64, "glass", 10), cache.total());
    }

    @Test
    void retainOnlyDropsChunksOutsideTheZone()
    {
        ChunkCountCache<String> cache = new ChunkCountCache<>();
        cache.put(1L, counts("stone", 1));
        cache.put(2L, counts("stone", 2));
        cache.retainOnly(Set.of(2L));
        assertFalse(cache.has(1L));
        assertEquals(counts("stone", 2), cache.total());
    }

    @Test
    void zoneChunksCoverNegativeCoordinates()
    {
        Zone zone = new Zone("minecraft:overworld", List.of(ZoneBox.of(-1, 0, -17, 16, 5, -16)));
        Set<Long> chunks = ZoneChunks.of(zone);
        // x: -1 -> chunk -1, 16 -> chunk 1 ; z: -17 -> chunk -2, -16 -> chunk -1
        assertEquals(3 * 2, chunks.size());
        assertTrue(chunks.contains(ZoneChunks.pack(-1, -2)));
        assertTrue(chunks.contains(ZoneChunks.pack(1, -1)));

        long packed = ZoneChunks.pack(-5, 123456);
        assertEquals(-5, ZoneChunks.x(packed));
        assertEquals(123456, ZoneChunks.z(packed));
    }
}
