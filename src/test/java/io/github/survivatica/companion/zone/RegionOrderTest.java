package io.github.survivatica.companion.zone;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RegionOrderTest
{
    @Test
    void naturalSortHandlesUnpaddedNumbers()
    {
        assertEquals(List.of("Region_1", "Region_2", "Region_10"),
                     RegionOrder.sorted(List.of("Region_10", "Region_2", "Region_1")));
        assertEquals(List.of("Region_01", "Region_02", "Region_10"),
                     RegionOrder.sorted(List.of("Region_10", "Region_01", "Region_02")));
    }

    @Test
    void chainSkipsAssignedRegions()
    {
        List<String> order = List.of("R1", "R2", "R3", "R4");
        assertEquals("R1", RegionOrder.firstUnassigned(order, Set.of()));
        assertEquals("R3", RegionOrder.firstUnassigned(order, Set.of("R1", "R2")));
        assertEquals("R4", RegionOrder.nextUnassignedAfter(order, Set.of("R1", "R2", "R3"), "R2"));
        assertNull(RegionOrder.nextUnassignedAfter(order, Set.of("R4"), "R3"));
        assertNull(RegionOrder.firstUnassigned(order, Set.of("R1", "R2", "R3", "R4")));
    }

    @Test
    void stepIsClamped()
    {
        List<String> order = List.of("R1", "R2", "R3");
        assertEquals("R2", RegionOrder.step(order, "R1", 1));
        assertEquals("R3", RegionOrder.step(order, "R3", 1));
        assertEquals("R1", RegionOrder.step(order, "R1", -1));
        assertEquals("R1", RegionOrder.step(order, null, 1));
        assertEquals("R3", RegionOrder.step(order, null, -1));
        assertNull(RegionOrder.step(List.of(), "R1", 1));
    }
}
