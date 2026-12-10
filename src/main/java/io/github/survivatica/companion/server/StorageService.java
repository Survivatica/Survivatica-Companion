package io.github.survivatica.companion.server;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

import io.github.survivatica.companion.SurvivaticaMod;
import io.github.survivatica.companion.net.Msg;
import io.github.survivatica.companion.storage.ChunkCountCache;
import io.github.survivatica.companion.storage.ZoneChunks;
import io.github.survivatica.companion.util.ItemIds;
import io.github.survivatica.companion.zone.Zone;

/**
 * Counts the content of each player's storage zone and sends the totals to that player when they change.
 * <p>
 * Counted: chests (trapped and copper included), barrels and placed shulker boxes, each block entity once (a
 * double chest counts its two halves exactly once). Shulker box and bundle items are opened like Litematica does:
 * their content counts, a full box itself does not, an empty box counts as one item. A chunk that unloads keeps
 * its last known content; on the first scan an unloaded chunk is read from the save (small zones only).
 */
public final class StorageService
{
    private static final class PlayerState
    {
        final ChunkCountCache<Item> cache = new ChunkCountCache<>();
        Zone scanned;
        Object2IntOpenHashMap<Item> lastSent;
    }

    private final CompanionServer owner;
    private final Map<UUID, PlayerState> states = new HashMap<>();
    private int ticks;

    StorageService(CompanionServer owner)
    {
        this.owner = owner;
    }

    void tick()
    {
        if (++this.ticks < this.owner.config().storageScanInterval)
        {
            return;
        }

        this.ticks = 0;

        for (ServerPlayer player : this.owner.server().getPlayerList().getPlayers())
        {
            if (this.owner.hasClient(player))
            {
                this.scan(player);
            }
        }
    }

    /** Scans the player's storage zone now and sends the totals if they changed. Public for the tests. */
    public Object2IntOpenHashMap<Item> scan(ServerPlayer player)
    {
        PlayerState state = this.states.computeIfAbsent(player.getUUID(), u -> new PlayerState());
        Zone zone = this.owner.zones().get(player.getUUID()).getStorage();
        Object2IntOpenHashMap<Item> total;

        if (zone == null)
        {
            state.cache.clear();
            state.scanned = null;
            total = new Object2IntOpenHashMap<>();
        }
        else
        {
            if (zone != state.scanned)
            {
                state.cache.clear();
                state.scanned = zone;
            }

            ServerLevel level = this.owner.level(zone.dimension());

            if (level != null)
            {
                Set<Long> chunks = ZoneChunks.of(zone);
                boolean mayLoad = chunks.size() <= this.owner.config().maxForceLoadedChunks;

                for (long packed : chunks)
                {
                    int cx = ZoneChunks.x(packed);
                    int cz = ZoneChunks.z(packed);
                    LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);

                    if (chunk == null)
                    {
                        if (state.cache.has(packed) || !mayLoad)
                        {
                            continue; // unloaded: cannot have changed since we last saw it
                        }

                        chunk = level.getChunk(cx, cz); // first time: read it from the save
                    }

                    state.cache.put(packed, countChunk(chunk, zone));
                }

                state.cache.retainOnly(chunks);
            }

            total = state.cache.total();
        }

        if (!total.equals(state.lastSent))
        {
            state.lastSent = total;
            JsonObject items = new JsonObject();
            for (Object2IntMap.Entry<Item> e : total.object2IntEntrySet()) items.addProperty(ItemIds.id(e.getKey()), e.getIntValue());
            JsonObject body = new JsonObject();
            body.add("items", items);
            this.owner.send(player, Msg.STORAGE, body);

            if (this.owner.config().debugLogging)
            {
                SurvivaticaMod.LOGGER.info("Storage of {}: {} chunk(s), {} item type(s)", player.getName().getString(), state.cache.chunkCount(), total.size());
            }
        }

        return total;
    }

    /** Forgets the cached counts of a player (next scan starts over, and is sent). Public for the tests. */
    public void reset(UUID player)
    {
        this.states.remove(player);
    }

    private static Object2IntOpenHashMap<Item> countChunk(LevelChunk chunk, Zone zone)
    {
        Object2IntOpenHashMap<Item> counts = new Object2IntOpenHashMap<>();

        for (BlockEntity be : chunk.getBlockEntities().values())
        {
            BlockPos pos = be.getBlockPos();

            if ((be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity)
                && zone.contains(zone.dimension(), pos.getX(), pos.getY(), pos.getZ()))
            {
                Container container = (Container) be;

                for (int slot = 0; slot < container.getContainerSize(); slot++)
                {
                    count(container.getItem(slot), counts);
                }
            }
        }

        return counts;
    }

    /** Same rules as Litematica's {@code MaterialListUtils.getInventoryItemCounts}, keyed by item. */
    static void count(ItemStack stack, Object2IntOpenHashMap<Item> counts)
    {
        if (stack.isEmpty())
        {
            return;
        }

        if (stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock)
        {
            ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
            boolean any = false;

            for (ItemStack inner : contents.nonEmptyItemsCopy())
            {
                counts.addTo(inner.getItem(), inner.getCount());
                any = true;
            }

            if (any) return;
        }
        else if (stack.getItem() instanceof BundleItem)
        {
            BundleContents contents = stack.get(DataComponents.BUNDLE_CONTENTS);
            boolean any = false;

            if (contents != null)
            {
                for (ItemStack inner : contents.itemsCopy())
                {
                    counts.addTo(inner.getItem(), inner.getCount());
                    any = true;
                }
            }

            if (any) return;
        }

        counts.addTo(stack.getItem(), stack.getCount());
    }
}
