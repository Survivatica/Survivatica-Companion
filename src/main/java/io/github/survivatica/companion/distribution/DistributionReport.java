package io.github.survivatica.companion.distribution;

import java.util.List;

import net.minecraft.world.item.Item;

import io.github.survivatica.companion.util.Nullable;

import io.github.survivatica.companion.distribution.DistributionPlanner.Plan;
import io.github.survivatica.companion.distribution.DistributionPlanner.Problem;

/**
 * Result of a preview or an execution.
 *
 * @param plan        null when the zones could not even be read (see problems)
 * @param problems    blocking problems (plan problems included); nothing was written if not empty
 * @param executed    true if the inventories were rewritten
 * @param fingerprint identifies the plan, so an execution can check nothing changed since the preview
 */
public record DistributionReport(String placementName, @Nullable Plan<Item> plan, List<Problem> problems,
                                 boolean executed, int fingerprint)
{
    public boolean ok()
    {
        return this.problems.isEmpty();
    }
}
