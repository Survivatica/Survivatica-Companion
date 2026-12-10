package io.github.survivatica.companion.storage;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

/**
 * Item counts of the storage zone, one entry per chunk. A chunk that is not loaded keeps its last known
 * counts: nothing can change in it until it is loaded again, and then it is rescanned.
 *
 * @param <K> item key (Litematica's ItemType in game, anything in tests)
 */
public final class ChunkCountCache<K>
{
    private final Map<Long, Object2IntOpenHashMap<K>> byChunk = new HashMap<>();

    public boolean has(long chunk)
    {
        return this.byChunk.containsKey(chunk);
    }

    public void put(long chunk, Object2IntOpenHashMap<K> counts)
    {
        this.byChunk.put(chunk, counts);
    }

    /** Forgets chunks that are no longer part of the zone. */
    public void retainOnly(Set<Long> chunks)
    {
        this.byChunk.keySet().retainAll(chunks);
    }

    public void clear()
    {
        this.byChunk.clear();
    }

    public int chunkCount()
    {
        return this.byChunk.size();
    }

    public Object2IntOpenHashMap<K> total()
    {
        Object2IntOpenHashMap<K> total = new Object2IntOpenHashMap<>();

        for (Object2IntOpenHashMap<K> counts : this.byChunk.values())
        {
            for (Object2IntMap.Entry<K> entry : counts.object2IntEntrySet())
            {
                total.addTo(entry.getKey(), entry.getIntValue());
            }
        }

        return total;
    }
}
