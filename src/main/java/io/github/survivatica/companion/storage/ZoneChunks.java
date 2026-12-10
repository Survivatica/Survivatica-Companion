package io.github.survivatica.companion.storage;

import java.util.LinkedHashSet;
import java.util.Set;

import io.github.survivatica.companion.zone.Zone;
import io.github.survivatica.companion.zone.ZoneBox;

/** Chunks covered by a zone, as packed longs (same packing as Minecraft's ChunkPos.asLong). */
public final class ZoneChunks
{
    private ZoneChunks()
    {
    }

    public static Set<Long> of(Zone zone)
    {
        Set<Long> chunks = new LinkedHashSet<>();

        for (ZoneBox box : zone.boxes())
        {
            for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
            {
                for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++)
                {
                    chunks.add(pack(cx, cz));
                }
            }
        }

        return chunks;
    }

    public static long pack(int cx, int cz)
    {
        return (long) cx & 0xFFFFFFFFL | ((long) cz & 0xFFFFFFFFL) << 32;
    }

    public static int x(long packed)
    {
        return (int) packed;
    }

    public static int z(long packed)
    {
        return (int) (packed >>> 32);
    }
}
