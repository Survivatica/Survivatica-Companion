package io.github.survivatica.companion.storage;

import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import fi.dy.masa.litematica.materials.MaterialListUtils;
import fi.dy.masa.malilib.util.ItemType;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

import io.github.survivatica.companion.util.Dimensions;
import io.github.survivatica.companion.SurvivaticaCompanion;
import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.zone.Zone;
import io.github.survivatica.companion.zone.ZoneData;
import io.github.survivatica.companion.zone.ZoneManager;

/**
 * Reads the containers of the storage zone on the integrated server thread, once per second, and publishes
 * the item totals to {@link StorageTotals} (read by the material list mixin).
 * <p>
 * Counted: chests (trapped and copper included), barrels and placed shulker boxes, each block entity once,
 * so a double chest counts its two halves exactly once. Items inside shulker boxes are counted through
 * Litematica's own {@code getInventoryItemCounts}, so the keys match its material list.
 */
public final class StorageScanner
{
    public static final StorageScanner INSTANCE = new StorageScanner();

    /** Ticks between two scans. */
    private static final int INTERVAL = 20;
    /** Above this many chunks, unloaded chunks are not force-loaded (they count once visited). */
    private static final int MAX_FORCE_LOADED_CHUNKS = 64;

    private final ChunkCountCache<ItemType> cache = new ChunkCountCache<>();
    private Zone scannedZone;
    private int ticks;

    private StorageScanner()
    {
    }

    /** Called at the end of every server tick. Only acts for the integrated server of this client. */
    public void onServerTick(MinecraftServer server)
    {
        if (++this.ticks < INTERVAL || server != Minecraft.getInstance().getSingleplayerServer())
        {
            return;
        }

        this.ticks = 0;
        this.scan(server);
    }

    /** Runs one scan now (server thread). Public for the in-game tests. */
    public void scan(MinecraftServer server)
    {
        ZoneData data = ZoneManager.getInstance().getData();
        Zone zone = data != null ? data.getStorage() : null;

        if (zone == null || !Configs.Generic.COUNT_STORAGE_ZONE.getBooleanValue())
        {
            if (this.scannedZone != null || this.cache.chunkCount() > 0)
            {
                this.reset();
            }

            return;
        }

        if (zone != this.scannedZone)
        {
            this.cache.clear();
            this.scannedZone = zone;
        }

        ServerLevel level = findLevel(server, zone.dimension());

        if (level == null)
        {
            return;
        }

        Set<Long> chunks = ZoneChunks.of(zone);
        boolean mayForceLoad = chunks.size() <= MAX_FORCE_LOADED_CHUNKS;

        for (long packed : chunks)
        {
            int cx = ZoneChunks.x(packed);
            int cz = ZoneChunks.z(packed);
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);

            if (chunk == null)
            {
                // Unloaded: its content cannot have changed since we last saw it.
                if (this.cache.has(packed) || !mayForceLoad)
                {
                    continue;
                }

                chunk = level.getChunk(cx, cz); // first time this session: read it from the save
            }

            this.cache.put(packed, countChunk(chunk, zone));
        }

        this.cache.retainOnly(chunks);
        Object2IntOpenHashMap<ItemType> total = this.cache.total();
        StorageTotals.set(total);

        if (Configs.Generic.DEBUG_LOGGING.getBooleanValue())
        {
            SurvivaticaCompanion.LOGGER.info("Storage scan: {} chunk(s), {} item type(s)", this.cache.chunkCount(), total.size());
        }
    }

    public void reset()
    {
        this.cache.clear();
        this.scannedZone = null;
        StorageTotals.clear();
    }

    private static Object2IntOpenHashMap<ItemType> countChunk(LevelChunk chunk, Zone zone)
    {
        Object2IntOpenHashMap<ItemType> counts = new Object2IntOpenHashMap<>();
        String dimension = zone.dimension();

        for (BlockEntity be : chunk.getBlockEntities().values())
        {
            BlockPos pos = be.getBlockPos();

            if (isStorage(be) && zone.contains(dimension, pos.getX(), pos.getY(), pos.getZ()))
            {
                for (Object2IntMap.Entry<ItemType> e : MaterialListUtils.getInventoryItemCounts((Container) be).object2IntEntrySet())
                {
                    counts.addTo(e.getKey(), e.getIntValue());
                }
            }
        }

        return counts;
    }

    private static boolean isStorage(BlockEntity be)
    {
        return be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity;
    }

    private static ServerLevel findLevel(MinecraftServer server, String dimension)
    {
        for (ServerLevel level : server.getAllLevels())
        {
            if (Dimensions.id(level).equals(dimension))
            {
                return level;
            }
        }

        return null;
    }
}
