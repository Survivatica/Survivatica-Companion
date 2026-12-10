package io.github.survivatica.companion.distribution;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.survivatica.companion.distribution.DistributionPlanner.Plan;
import io.github.survivatica.companion.distribution.DistributionPlanner.RegionDemand;

import static org.junit.jupiter.api.Assertions.*;

class DistributionPlannerTest
{
    /** "bed" stacks to 1, "sign" to 16, everything else to 64. */
    private final DistributionPlanner<String> planner = new DistributionPlanner<>(k -> switch (k)
    {
        case "bed" -> 1;
        case "sign" -> 16;
        default -> 64;
    });

    private static Map<String, Long> items(Object... kv)
    {
        Map<String, Long> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) map.put((String) kv[i], ((Number) kv[i + 1]).longValue());
        return map;
    }

    private static RegionDemand<String> region(String name, int outputSlots, Object... kv)
    {
        return new RegionDemand<>(name, items(kv), outputSlots, true);
    }

    @Test
    void exactSupplyAllGoesOut()
    {
        Plan<String> plan = this.planner.plan(items("stone", 130, "glass", 70), 1, 27, 0,
                List.of(region("R1", 27, "stone", 130, "glass", 70)));

        assertTrue(plan.ok(), plan.problems().toString());
        assertEquals(items("stone", 130, "glass", 70), plan.regions().get(0).allocated());
        assertEquals(5, plan.regions().get(0).stacks()); // 64+64+2, 64+6
        assertEquals(1, plan.regions().get(0).boxes());
        assertTrue(plan.leftover().isEmpty());
        assertEquals(0, plan.inputSlotsNeeded());
    }

    @Test
    void shortageServesRegionsInBuildOrder()
    {
        Plan<String> plan = this.planner.plan(items("bricks", 20), 5, 27, 0, List.of(
                region("R1", 27, "bricks", 10),
                region("R2", 27, "bricks", 25),
                region("R3", 27, "bricks", 5)));

        assertTrue(plan.ok());
        assertEquals(items("bricks", 10), plan.regions().get(0).allocated());
        assertEquals(items("bricks", 10), plan.regions().get(1).allocated());
        assertEquals(items("bricks", 15), plan.regions().get(1).missing());
        assertEquals(items(), plan.regions().get(2).allocated());
        assertEquals(items("bricks", 5), plan.regions().get(2).missing());
        assertEquals(items("bricks", 20), plan.totalMissing());
        assertEquals(0, plan.regions().get(2).boxes());
    }

    @Test
    void stackSizesAreRespected()
    {
        // 27 beds = 27 stacks = 1 box; 28 beds = 2 boxes; 17 signs = 2 stacks
        assertEquals(27, this.planner.stacks(items("bed", 27)));
        assertEquals(2, DistributionPlanner.boxesFor(this.planner.stacks(items("bed", 28))));
        assertEquals(2, this.planner.stacks(items("sign", 17)));
    }

    @Test
    void leftoverGoesBackPackedInRemainingBoxes()
    {
        // 3000 stone needed (47 stacks, 2 boxes), 3200 supplied: 200 left (4 stacks) + 1 other stack
        Plan<String> plan = this.planner.plan(items("stone", 3200), 4, 10, 1,
                List.of(region("R1", 27, "stone", 3000)));

        assertTrue(plan.ok(), plan.problems().toString());
        assertEquals(2, plan.boxesForRegions());
        assertEquals(items("stone", 200L), plan.leftover());
        assertEquals(5, plan.leftoverStacks());
        assertEquals(1, plan.boxesForLeftover());
        assertEquals(0, plan.looseLeftoverStacks());
        assertEquals(2, plan.inputSlotsNeeded()); // 1 box with leftovers + 1 empty box
    }

    @Test
    void refusesWhenBoxesOrSlotsAreMissing()
    {
        Plan<String> noBoxes = this.planner.plan(items("stone", 3000), 1, 27, 0,
                List.of(region("R1", 27, "stone", 3000)));
        assertFalse(noBoxes.ok());
        assertEquals("not_enough_boxes", noBoxes.problems().get(0).key());

        Plan<String> smallOutput = this.planner.plan(items("stone", 3000), 5, 27, 0,
                List.of(region("R1", 1, "stone", 3000)));
        assertEquals("output_too_small", smallOutput.problems().get(0).key());

        Plan<String> noOutput = this.planner.plan(items("stone", 10), 5, 27, 0,
                List.of(new RegionDemand<>("R1", items("stone", 10), 0, false)));
        assertEquals("no_output", noOutput.problems().get(0).key());

        // Leftover with no box left and no room in the input
        Plan<String> fullInput = this.planner.plan(items("stone", 64 * 40), 0, 27, 0, List.of());
        assertEquals("input_too_small", fullInput.problems().get(0).key());
    }

    @Test
    void regionWithNothingToReceiveNeedsNoOutput()
    {
        Plan<String> plan = this.planner.plan(items(), 0, 0, 0,
                List.of(new RegionDemand<>("R1", items("stone", 10), 0, false)));
        assertTrue(plan.ok(), plan.problems().toString());
        assertEquals(items("stone", 10), plan.regions().get(0).missing());
    }
}
