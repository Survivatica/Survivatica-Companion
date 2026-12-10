package io.github.survivatica.companion.zone;

import java.util.Map;
import java.util.TreeMap;

/**
 * Zones of one world: the storage zone (counted in the material list), the input zone and one output zone
 * per schematic sub-region (for the distribution).
 */
public class ZoneData
{
    public static final int FORMAT_VERSION = 1;

    private volatile Zone storage; // read by the storage scanner (server thread)
    private volatile Zone input;
    /** Name of the Litematica placement the outputs were assigned for (informative). */
    private String placementName;
    private final Map<String, Zone> outputs = new TreeMap<>(RegionOrder.NATURAL);

    public Zone getStorage()
    {
        return this.storage;
    }

    public void setStorage(Zone storage)
    {
        this.storage = storage;
    }

    public Zone getInput()
    {
        return this.input;
    }

    public void setInput(Zone input)
    {
        this.input = input;
    }

    public String getPlacementName()
    {
        return this.placementName;
    }

    public void setPlacementName(String placementName)
    {
        this.placementName = placementName;
    }

    /** Outputs by region name, in build order. */
    public Map<String, Zone> getOutputs()
    {
        return this.outputs;
    }

    public void setOutput(String region, Zone zone)
    {
        if (zone == null)
        {
            this.outputs.remove(region);
        }
        else
        {
            this.outputs.put(region, zone);
        }
    }
}
