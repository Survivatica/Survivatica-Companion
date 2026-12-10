package io.github.survivatica.companion.distribution;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import io.github.survivatica.companion.util.Dimensions;
import io.github.survivatica.companion.util.Nullable;

import io.github.survivatica.companion.SurvivaticaMod;
import io.github.survivatica.companion.distribution.DistributionPlanner.Plan;
import io.github.survivatica.companion.distribution.DistributionPlanner.Problem;
import io.github.survivatica.companion.distribution.DistributionPlanner.RegionDemand;
import io.github.survivatica.companion.distribution.DistributionPlanner.RegionPlan;
import io.github.survivatica.companion.distribution.DistributionRequest.RegionRequest;
import io.github.survivatica.companion.storage.ZoneChunks;
import io.github.survivatica.companion.zone.Zone;

/**
 * Plans and performs the distribution on the server thread, in one go: read every container,
 * plan, build the new contents in memory, check that no item is created or lost, then write.
 * <p>
 * Containers used: chests (incl. trapped/copper) and barrels, each block entity once. Distributable items are
 * plain items (no component changes); anything else (renamed blocks, tools, bundles…) stays in the input as is.
 */
public final class DistributionExecutor
{
    private DistributionExecutor()
    {
    }

    /** Undo data of the last execution of {@link #run} on this thread, taken by the caller right after it. */
    @Nullable
    private static UndoRecord lastUndo;

    /** Takes (and clears) the undo data of the last successful execution. Server thread. */
    @Nullable
    public static UndoRecord takeLastUndo()
    {
        UndoRecord undo = lastUndo;
        lastUndo = null;
        return undo;
    }

    public static DistributionReport run(MinecraftServer server, DistributionRequest request, boolean execute, int expectedFingerprint)
    {
        lastUndo = null;
        List<Problem> problems = new ArrayList<>();

        if (request.input() == null)
        {
            return refused(request, new Problem("no_input"));
        }

        List<BlockEntity> inputs = containers(server, request.input());

        if (inputs == null)
        {
            return refused(request, new Problem("zone_not_loaded", "input"));
        }

        if (inputs.isEmpty())
        {
            return refused(request, new Problem("no_input_containers"));
        }

        // Outputs, and a check that no container is used twice
        Set<BlockPos> seen = new HashSet<>();
        inputs.forEach(be -> seen.add(be.getBlockPos()));
        Map<String, List<BlockEntity>> outputs = new LinkedHashMap<>();

        for (RegionRequest region : request.regions())
        {
            List<BlockEntity> list = List.of();

            if (region.output() != null)
            {
                list = containers(server, region.output());

                if (list == null)
                {
                    return refused(request, new Problem("zone_not_loaded", region.name()));
                }

                for (BlockEntity be : list)
                {
                    if (!seen.add(be.getBlockPos()))
                    {
                        return refused(request, new Problem("zone_overlap", region.name(), pos(be.getBlockPos())));
                    }
                }
            }

            outputs.put(region.name(), list);
        }

        // Read the input
        Map<Item, Long> supply = new LinkedHashMap<>();
        List<ItemStack> boxes = new ArrayList<>();
        List<ItemStack> others = new ArrayList<>();
        int inputSlots = 0;

        for (BlockEntity be : inputs)
        {
            Container container = (Container) be;
            inputSlots += container.getContainerSize();

            for (int slot = 0; slot < container.getContainerSize(); slot++)
            {
                ItemStack stack = container.getItem(slot);

                if (stack.isEmpty())
                {
                    continue;
                }

                if (isShulkerBox(stack))
                {
                    ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
                    for (ItemStack inner : contents.nonEmptyItemsCopy()) classify(inner, supply, others);
                    ItemStack box = stack.copyWithCount(1);
                    box.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
                    for (int i = 0; i < stack.getCount(); i++) boxes.add(box.copy());
                }
                else
                {
                    classify(stack.copy(), supply, others);
                }
            }
        }

        // Plan
        List<RegionDemand<Item>> demands = new ArrayList<>();

        for (RegionRequest region : request.regions())
        {
            demands.add(new RegionDemand<>(region.name(), region.demand(), emptySlots(outputs.get(region.name())), region.output() != null));
        }

        DistributionPlanner<Item> planner = new DistributionPlanner<>(StackSizes::max);
        Plan<Item> plan = planner.plan(supply, boxes.size(), inputSlots, others.size(), demands);
        problems.addAll(plan.problems());
        int fingerprint = fingerprint(plan, supply, boxes.size(), others.size());

        Map<Item, Long> otherCounts = new LinkedHashMap<>();
        for (ItemStack other : others) otherCounts.merge(other.getItem(), (long) other.getCount(), Long::sum);

        if (!execute || !problems.isEmpty())
        {
            return new DistributionReport(request.placementName(), plan, problems, false, fingerprint, otherCounts, 0);
        }

        if (fingerprint != expectedFingerprint)
        {
            problems.add(new Problem("changed_since_preview"));
            return new DistributionReport(request.placementName(), plan, problems, false, fingerprint, otherCounts, 0);
        }

        // Build the new contents in memory
        Map<BlockEntity, ItemStack[]> after = new LinkedHashMap<>();
        int nextBox = 0;

        for (RegionPlan<Item> region : plan.regions())
        {
            if (region.boxes() == 0)
            {
                continue;
            }

            List<ItemStack> filled = new ArrayList<>();

            for (List<ItemStack> content : pack(toStacks(region.allocated())))
            {
                ItemStack box = boxes.get(nextBox++);
                box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(content));
                filled.add(box);
            }

            placeIntoEmptySlots(outputs.get(region.name()), filled, after);
        }

        List<ItemStack> leftovers = toStacks(plan.leftover());
        leftovers.addAll(others);
        List<ItemStack> newInput = new ArrayList<>();
        List<List<ItemStack>> leftoverBoxes = pack(leftovers);
        int packed = 0;

        for (List<ItemStack> content : leftoverBoxes)
        {
            if (nextBox >= boxes.size())
            {
                break;
            }

            ItemStack box = boxes.get(nextBox++);
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(content));
            newInput.add(box);
            packed += content.size();
        }

        while (nextBox < boxes.size())
        {
            newInput.add(boxes.get(nextBox++)); // unused boxes go back empty
        }

        newInput.addAll(leftovers.subList(packed, leftovers.size())); // no box left: loose
        writeSequentially(inputs, newInput, after);

        // Conservation: everything read must be found again, nothing more
        List<BlockEntity> touched = new ArrayList<>(inputs);
        outputs.values().forEach(touched::addAll);
        Counts before = new Counts();
        Counts afterCounts = new Counts();

        for (BlockEntity be : touched)
        {
            Container container = (Container) be;
            ItemStack[] next = after.get(be);

            for (int slot = 0; slot < container.getContainerSize(); slot++)
            {
                countDeep(container.getItem(slot), before);
                countDeep(next != null ? next[slot] : container.getItem(slot), afterCounts);
            }
        }

        if (!before.equals(afterCounts))
        {
            SurvivaticaMod.LOGGER.error("Distribution aborted, item conservation check failed: before={} after={}", before, afterCounts);
            problems.add(new Problem("conservation_failed"));
            return new DistributionReport(request.placementName(), plan, problems, false, fingerprint, otherCounts, 0);
        }

        // Keep what is needed to undo: contents before and after, copied
        List<UndoRecord.Entry> undo = new ArrayList<>();

        for (Map.Entry<BlockEntity, ItemStack[]> e : after.entrySet())
        {
            Container container = (Container) e.getKey();
            ItemStack[] old = new ItemStack[container.getContainerSize()];
            ItemStack[] written = new ItemStack[old.length];

            for (int slot = 0; slot < old.length; slot++)
            {
                old[slot] = container.getItem(slot).copy();
                written[slot] = e.getValue()[slot].copy();
            }

            undo.add(new UndoRecord.Entry(e.getKey().getBlockPos().immutable(), old, written));
        }

        lastUndo = new UndoRecord(request.input().dimension(), request.placementName(), System.currentTimeMillis(), List.copyOf(undo));

        // Write
        for (Map.Entry<BlockEntity, ItemStack[]> e : after.entrySet())
        {
            Container container = (Container) e.getKey();
            ItemStack[] next = e.getValue();

            for (int slot = 0; slot < next.length; slot++)
            {
                container.setItem(slot, next[slot]);
            }

            e.getKey().setChanged();
        }

        return new DistributionReport(request.placementName(), plan, problems, true, fingerprint, otherCounts, 0);
    }

    // ---------------------------------------------------------------- helpers

    private static DistributionReport refused(DistributionRequest request, Problem problem)
    {
        return new DistributionReport(request.placementName(), null, List.of(problem), false, 0, Map.of(), 0);
    }

    private static void classify(ItemStack stack, Map<Item, Long> supply, List<ItemStack> others)
    {
        if (stack.getComponentsPatch().isEmpty() && !isShulkerBox(stack))
        {
            supply.merge(stack.getItem(), (long) stack.getCount(), Long::sum);
        }
        else
        {
            others.add(stack);
        }
    }

    static boolean isShulkerBox(ItemStack stack)
    {
        return stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock;
    }

    private static List<ItemStack> toStacks(Map<Item, Long> items)
    {
        List<ItemStack> stacks = new ArrayList<>();

        for (Map.Entry<Item, Long> e : items.entrySet())
        {
            int max = StackSizes.max(e.getKey());
            long left = e.getValue();

            while (left > 0)
            {
                int n = (int) Math.min(max, left);
                ItemStack stack = new ItemStack(e.getKey(), n);
                stacks.add(stack);
                left -= n;
            }
        }

        return stacks;
    }

    private static List<List<ItemStack>> pack(List<ItemStack> stacks)
    {
        List<List<ItemStack>> boxes = new ArrayList<>();

        for (int i = 0; i < stacks.size(); i += DistributionPlanner.SLOTS_PER_BOX)
        {
            boxes.add(new ArrayList<>(stacks.subList(i, Math.min(stacks.size(), i + DistributionPlanner.SLOTS_PER_BOX))));
        }

        return boxes;
    }

    private static int emptySlots(List<BlockEntity> containers)
    {
        int n = 0;

        for (BlockEntity be : containers)
        {
            Container c = (Container) be;
            for (int slot = 0; slot < c.getContainerSize(); slot++) if (c.getItem(slot).isEmpty()) n++;
        }

        return n;
    }

    private static void placeIntoEmptySlots(List<BlockEntity> containers, List<ItemStack> items, Map<BlockEntity, ItemStack[]> after)
    {
        int next = 0;

        for (BlockEntity be : containers)
        {
            ItemStack[] contents = after.computeIfAbsent(be, DistributionExecutor::snapshot);

            for (int slot = 0; slot < contents.length && next < items.size(); slot++)
            {
                if (contents[slot].isEmpty())
                {
                    contents[slot] = items.get(next++);
                }
            }
        }

        if (next < items.size())
        {
            throw new IllegalStateException("planner allowed more boxes than output slots"); // planner checks this
        }
    }

    private static void writeSequentially(List<BlockEntity> containers, List<ItemStack> items, Map<BlockEntity, ItemStack[]> after)
    {
        int next = 0;

        for (BlockEntity be : containers)
        {
            ItemStack[] contents = new ItemStack[((Container) be).getContainerSize()];

            for (int slot = 0; slot < contents.length; slot++)
            {
                contents[slot] = next < items.size() ? items.get(next++) : ItemStack.EMPTY;
            }

            after.put(be, contents);
        }

        if (next < items.size())
        {
            throw new IllegalStateException("planner allowed more stacks than input slots"); // planner checks this
        }
    }

    private static ItemStack[] snapshot(BlockEntity be)
    {
        Container c = (Container) be;
        ItemStack[] contents = new ItemStack[c.getContainerSize()];
        for (int slot = 0; slot < contents.length; slot++) contents[slot] = c.getItem(slot);
        return contents;
    }

    /**
     * Exact item counts for the conservation check. Plain items (the bulk) are counted by item, without copying;
     * items with components by their exact components.
     */
    private record Counts(Map<Item, Long> plain, Map<StackKey, Long> exact)
    {
        Counts()
        {
            this(new HashMap<>(), new HashMap<>());
        }

        void add(ItemStack stack, long n)
        {
            if (stack.getComponentsPatch().isEmpty())
            {
                this.plain.merge(stack.getItem(), n, Long::sum);
            }
            else
            {
                this.exact.merge(StackKey.of(stack), n, Long::sum);
            }
        }
    }

    /** Shulker box contents opened, the box itself counted as an empty box. */
    private static void countDeep(ItemStack stack, Counts counts)
    {
        if (stack.isEmpty())
        {
            return;
        }

        if (isShulkerBox(stack))
        {
            for (ItemStack inner : stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems())
            {
                counts.add(inner, (long) inner.getCount() * stack.getCount());
            }

            ItemStack box = stack.copyWithCount(1);
            box.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
            counts.add(box, stack.getCount());
        }
        else
        {
            counts.add(stack, stack.getCount());
        }
    }

    private static int fingerprint(Plan<Item> plan, Map<Item, Long> supply, int boxes, int others)
    {
        List<Object> parts = new ArrayList<>();
        parts.add(supply);
        parts.add(boxes);
        parts.add(others);

        for (RegionPlan<Item> r : plan.regions())
        {
            parts.add(r.name());
            parts.add(r.allocated());
            parts.add(r.outputSlots());
        }

        return Objects.hash(parts.toArray());
    }

    /** Chests and barrels whose position is inside the zone, sorted; null if a chunk of the zone is not loaded. */
    @Nullable
    private static List<BlockEntity> containers(MinecraftServer server, Zone zone)
    {
        ServerLevel level = null;

        for (ServerLevel l : server.getAllLevels())
        {
            if (Dimensions.id(l).equals(zone.dimension())) level = l;
        }

        if (level == null)
        {
            return null;
        }

        List<BlockEntity> found = new ArrayList<>();

        for (long packed : ZoneChunks.of(zone))
        {
            LevelChunk chunk = level.getChunkSource().getChunkNow(ZoneChunks.x(packed), ZoneChunks.z(packed));

            if (chunk == null)
            {
                return null;
            }

            for (BlockEntity be : chunk.getBlockEntities().values())
            {
                BlockPos p = be.getBlockPos();

                if ((be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity)
                    && zone.contains(zone.dimension(), p.getX(), p.getY(), p.getZ()))
                {
                    found.add(be);
                }
            }
        }

        found.sort(Comparator.comparingInt((BlockEntity be) -> be.getBlockPos().getY())
                .thenComparingInt(be -> be.getBlockPos().getZ())
                .thenComparingInt(be -> be.getBlockPos().getX()));
        return found;
    }

    private static String pos(BlockPos p)
    {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }
}
