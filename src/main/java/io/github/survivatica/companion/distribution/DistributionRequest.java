package io.github.survivatica.companion.distribution;

import java.util.List;
import java.util.Map;

import net.minecraft.world.item.Item;

import io.github.survivatica.companion.util.Nullable;

import io.github.survivatica.companion.zone.Zone;

/** What to distribute, built on the client thread from the Litematica placement and the zones. */
public record DistributionRequest(String placementName, @Nullable Zone input, List<RegionRequest> regions)
{
    /** @param demand items needed by the region (Litematica material list), @param output its output zone if any */
    public record RegionRequest(String name, Map<Item, Long> demand, @Nullable Zone output) {}
}
