package io.github.survivatica.companion.distribution;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * Pure planning of the distribution (no Minecraft types, unit tested).
 * <p>
 * Rules (see CADRAGE.md):
 * <ul>
 *   <li>Regions are served in build order; for each item, a region gets what it needs while stock lasts
 *       (shortage: the first region short of it gets the rest, the following ones get nothing).</li>
 *   <li>Each region's items are cut into stacks and packed 27 stacks per shulker box, mixed, unsorted.</li>
 *   <li>All shulker boxes of the input are emptied into a pool and reused; boxes go one per output slot.</li>
 *   <li>Whatever is left goes back to the input: packed into the remaining boxes, loose if boxes run out.</li>
 * </ul>
 * The plan is refused (problems not empty) when boxes, output slots or input slots are insufficient.
 *
 * @param <K> item key
 */
public final class DistributionPlanner<K>
{
    public static final int SLOTS_PER_BOX = 27;

    public record RegionDemand<K>(String name, Map<K, Long> items, int outputSlots, boolean hasOutput) {}

    public record RegionPlan<K>(String name, Map<K, Long> allocated, Map<K, Long> missing, int stacks, int boxes, int outputSlots) {}

    public record Problem(String key, List<Object> args)
    {
        public Problem(String key, Object... args)
        {
            this(key, List.of(args));
        }
    }

    public record Plan<K>(List<RegionPlan<K>> regions, Map<K, Long> leftover, int leftoverStacks,
                          int boxesAvailable, int boxesForRegions, int boxesForLeftover, int looseLeftoverStacks,
                          int inputSlotsNeeded, int inputSlots, List<Problem> problems)
    {
        public boolean ok()
        {
            return this.problems.isEmpty();
        }

        public Map<K, Long> totalMissing()
        {
            Map<K, Long> total = new LinkedHashMap<>();
            for (RegionPlan<K> r : this.regions) r.missing().forEach((k, v) -> total.merge(k, v, Long::sum));
            return total;
        }
    }

    private final ToIntFunction<K> maxStackSize;

    public DistributionPlanner(ToIntFunction<K> maxStackSize)
    {
        this.maxStackSize = maxStackSize;
    }

    /**
     * @param supply      distributable items of the input (shulker box contents included, boxes excluded)
     * @param boxes       shulker boxes found in the input, full or empty (all reusable)
     * @param inputSlots  slots of the input containers (they are entirely rewritten)
     * @param otherStacks stacks of the input that are not distributable (kept as they are, go back to the input)
     * @param regions     demand per region, in build order
     */
    public Plan<K> plan(Map<K, Long> supply, int boxes, int inputSlots, int otherStacks, List<RegionDemand<K>> regions)
    {
        Map<K, Long> stock = new LinkedHashMap<>(supply);
        List<RegionPlan<K>> plans = new ArrayList<>();
        List<Problem> problems = new ArrayList<>();
        int boxesForRegions = 0;

        for (RegionDemand<K> region : regions)
        {
            Map<K, Long> allocated = new LinkedHashMap<>();
            Map<K, Long> missing = new LinkedHashMap<>();

            for (Map.Entry<K, Long> need : region.items().entrySet())
            {
                long wanted = need.getValue();

                if (wanted <= 0)
                {
                    continue;
                }

                long have = stock.getOrDefault(need.getKey(), 0L);
                long given = Math.min(wanted, have);

                if (given > 0)
                {
                    allocated.put(need.getKey(), given);
                    stock.put(need.getKey(), have - given);
                }

                if (given < wanted)
                {
                    missing.put(need.getKey(), wanted - given);
                }
            }

            int stacks = this.stacks(allocated);
            int regionBoxes = boxesFor(stacks);
            boxesForRegions += regionBoxes;

            if (regionBoxes > 0 && !region.hasOutput())
            {
                problems.add(new Problem("no_output", region.name()));
            }
            else if (regionBoxes > region.outputSlots())
            {
                problems.add(new Problem("output_too_small", region.name(), regionBoxes, region.outputSlots()));
            }

            plans.add(new RegionPlan<>(region.name(), allocated, missing, stacks, regionBoxes, region.outputSlots()));
        }

        stock.values().removeIf(v -> v <= 0);
        int leftoverStacks = this.stacks(stock) + otherStacks;

        if (boxesForRegions > boxes)
        {
            problems.add(new Problem("not_enough_boxes", boxesForRegions, boxes));
        }

        int boxesLeft = Math.max(0, boxes - boxesForRegions);
        int boxesForLeftover = Math.min(boxesLeft, boxesFor(leftoverStacks));
        int loose = Math.max(0, leftoverStacks - boxesForLeftover * SLOTS_PER_BOX);
        // Every remaining box goes back to the input, filled or empty, plus loose stacks if boxes ran out.
        int inputSlotsNeeded = boxesLeft + loose;

        if (inputSlotsNeeded > inputSlots)
        {
            problems.add(new Problem("input_too_small", inputSlotsNeeded, inputSlots));
        }

        return new Plan<>(plans, stock, leftoverStacks, boxes, boxesForRegions, boxesForLeftover, loose,
                          inputSlotsNeeded, inputSlots, problems);
    }

    public int stacks(Map<K, Long> items)
    {
        long stacks = 0;

        for (Map.Entry<K, Long> e : items.entrySet())
        {
            int max = Math.max(1, this.maxStackSize.applyAsInt(e.getKey()));
            stacks += (e.getValue() + max - 1) / max;
        }

        return Math.toIntExact(stacks);
    }

    public static int boxesFor(int stacks)
    {
        return (stacks + SLOTS_PER_BOX - 1) / SLOTS_PER_BOX;
    }
}
