package io.github.survivatica.companion.zone;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;

import io.github.survivatica.companion.client.ClientNet;
import io.github.survivatica.companion.client.Notify;
import io.github.survivatica.companion.client.Notify.Kind;
import io.github.survivatica.companion.net.Msg;
import io.github.survivatica.companion.util.Dimensions;
import io.github.survivatica.companion.util.Nullable;

/**
 * Client copy of the player's zones, and the hotkey actions that edit them from Litematica's area selection.
 * The server side of the mod (integrated or dedicated server) owns and saves the zones: each change is applied
 * here at once and sent to it; it checks the change and sends the zones back if it refuses it.
 */
public final class ZoneManager
{
    private static final ZoneManager INSTANCE = new ZoneManager();
    private static final String MSG = "survivatica.message.";

    /** Null until the server sent the zones (and outside a world). */
    @Nullable private volatile ZoneData data;
    /** Region the next "assign output" goes to. Not saved: recomputed as the first unassigned one. */
    @Nullable private String currentRegion;

    private ZoneManager()
    {
    }

    public static ZoneManager getInstance()
    {
        return INSTANCE;
    }

    /** Region the next "assign output" goes to, if known (null until the outputs are first used). */
    @Nullable
    public String getCurrentRegion()
    {
        return this.currentRegion;
    }

    @Nullable
    public ZoneData getData()
    {
        return this.data;
    }

    // ---------------------------------------------------------------- world lifecycle and sync

    /** Called after every world change (join, leave, dimension change). */
    public void onWorldChanged(Minecraft mc)
    {
        if (mc.level == null)
        {
            this.data = null;
            this.currentRegion = null;
        }
    }

    /** The server sent the zones (on join, or after refusing a change). */
    public void onSynced(ZoneData zones)
    {
        boolean first = this.data == null;
        this.data = zones;

        if (first)
        {
            this.currentRegion = null;
        }
    }

    private void send(String role, @Nullable String region, @Nullable Zone zone)
    {
        JsonObject body = new JsonObject();
        body.addProperty("role", role);
        if (region != null) body.addProperty("region", region);
        if (zone != null) body.add("zone", ZoneJson.writeZone(zone));
        ClientNet.send(Msg.SET_ZONE, body);
    }

    // ---------------------------------------------------------------- hotkey actions

    public boolean setStorageFromSelection()
    {
        Zone zone = this.zoneFromSelection();

        if (zone != null)
        {
            this.data.setStorage(zone);
            this.send("storage", null, zone);
            Notify.show(Kind.SUCCESS, MSG + "storage_set", zone.boxes().size(), zone.volume());
        }

        return true;
    }

    public boolean setInputFromSelection()
    {
        Zone zone = this.zoneFromSelection();

        if (zone != null)
        {
            this.data.setInput(zone);
            this.send("input", null, zone);
            Notify.show(Kind.SUCCESS, MSG + "input_set", zone.boxes().size(), zone.volume());
        }

        return true;
    }

    /** Assigns the selection to the current region, then moves on to the next unassigned region. */
    public boolean assignOutputFromSelection()
    {
        List<String> regions = this.regionsOfSelectedPlacement();

        if (regions == null)
        {
            return true;
        }

        String region = this.resolveCurrentRegion(regions);

        if (region == null)
        {
            Notify.show(Kind.INFO, MSG + "all_outputs_assigned", regions.size());
            return true;
        }

        Zone zone = this.zoneFromSelection();

        if (zone == null)
        {
            return true;
        }

        this.data.setOutput(region, zone);
        this.send("output", region, zone);

        String next = RegionOrder.nextUnassignedAfter(regions, this.data.getOutputs().keySet(), region);

        if (next == null)
        {
            next = RegionOrder.firstUnassigned(regions, this.data.getOutputs().keySet());
        }

        this.currentRegion = next;
        int done = this.countAssigned(regions);

        if (next != null)
        {
            Notify.show(Kind.SUCCESS, MSG + "output_set_next",
                    region, zone.boxes().size(), done, regions.size(), next);
        }
        else
        {
            Notify.show(Kind.SUCCESS, MSG + "output_set_last",
                    region, zone.boxes().size(), done, regions.size());
        }

        return true;
    }

    public boolean stepRegion(int delta)
    {
        List<String> regions = this.regionsOfSelectedPlacement();

        if (regions != null)
        {
            String start = this.currentRegion != null && regions.contains(this.currentRegion)
                    ? this.currentRegion : this.resolveCurrentRegion(regions);
            this.currentRegion = RegionOrder.step(regions, start, delta);
            this.showCurrentRegion(regions);
        }

        return true;
    }

    public boolean clearCurrentOutput()
    {
        List<String> regions = this.regionsOfSelectedPlacement();

        if (regions != null)
        {
            String region = this.currentRegion != null && regions.contains(this.currentRegion)
                    ? this.currentRegion : RegionOrder.step(regions, null, 0);

            if (region != null && this.data.getOutputs().containsKey(region))
            {
                this.data.setOutput(region, null);
                this.send("output", region, null);
                this.currentRegion = region;
                Notify.show(Kind.SUCCESS, MSG + "output_cleared", region);
            }
            else
            {
                this.showCurrentRegion(regions);
            }
        }

        return true;
    }

    /** Opens the zones screen. */
    public boolean showSummary()
    {
        if (this.checkWorld())
        {
            Minecraft.getInstance().setScreen(new io.github.survivatica.companion.gui.ZonesScreen());
        }

        return true;
    }

    /** Sub-regions of the selected placement in build order, or the regions with a saved output; no message. */
    public List<String> listRegions()
    {
        List<String> regions = this.regionsOf(DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement());

        if (regions != null)
        {
            return regions;
        }

        return this.data != null ? List.copyOf(this.data.getOutputs().keySet()) : List.of();
    }

    /** Makes a region the current one (the next K+O assigns it). */
    public void setCurrentRegion(String region)
    {
        this.currentRegion = region;
    }

    /** Removes the output of a region. */
    public void clearOutput(String region)
    {
        if (this.checkWorld() && this.data.getOutputs().containsKey(region))
        {
            this.data.setOutput(region, null);
            this.send("output", region, null);
            this.currentRegion = region;
            Notify.show(Kind.SUCCESS, MSG + "output_cleared", region);
        }
    }

    // ---------------------------------------------------------------- helpers

    private void showCurrentRegion(List<String> regions)
    {
        if (this.currentRegion == null)
        {
            return;
        }

        Zone zone = this.data.getOutputs().get(this.currentRegion);
        int index = regions.indexOf(this.currentRegion) + 1;
        Notify.show(Kind.INFO, zone != null ? MSG + "region_assigned" : MSG + "region_unassigned",
                this.currentRegion, index, regions.size(), zone != null ? zone.boxes().size() : 0);
    }

    @Nullable
    private String resolveCurrentRegion(List<String> regions)
    {
        if (this.currentRegion == null || !regions.contains(this.currentRegion))
        {
            this.currentRegion = RegionOrder.firstUnassigned(regions, this.data.getOutputs().keySet());
        }

        return this.currentRegion;
    }

    private int countAssigned(List<String> regions)
    {
        int n = 0;

        for (String region : regions)
        {
            if (this.data.getOutputs().containsKey(region)) n++;
        }

        return n;
    }

    private boolean checkWorld()
    {
        if (!ClientNet.available())
        {
            Notify.show(Kind.ERROR, MSG + "error.server_missing_mod");
            return false;
        }

        if (this.data == null)
        {
            Notify.show(Kind.ERROR, MSG + "error.not_synced");
            return false;
        }

        return true;
    }

    /** Sub-region names of the selected Litematica placement, in build order; null (after a message) if none. */
    @Nullable
    private List<String> regionsOfSelectedPlacement()
    {
        if (!this.checkWorld())
        {
            return null;
        }

        SchematicPlacement placement = DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement();
        List<String> regions = this.regionsOf(placement);

        if (regions == null)
        {
            Notify.show(Kind.ERROR, MSG + "error.no_placement");
            return null;
        }

        if (!placement.getName().equals(this.data.getPlacementName()))
        {
            this.data.setPlacementName(placement.getName());
            JsonObject body = new JsonObject();
            body.addProperty("name", placement.getName());
            ClientNet.send(Msg.SET_PLACEMENT, body);
        }

        return regions;
    }

    @Nullable
    private List<String> regionsOf(@Nullable SchematicPlacement placement)
    {
        if (placement == null)
        {
            return null;
        }

        List<String> regions = RegionOrder.sorted(placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.ANY).keySet());
        return regions.isEmpty() ? null : regions;
    }

    /** The boxes of Litematica's current area selection as a zone; null (after a message) if unusable. */
    @Nullable
    private Zone zoneFromSelection()
    {
        if (!this.checkWorld())
        {
            return null;
        }

        Minecraft mc = Minecraft.getInstance();
        AreaSelection selection = DataManager.getSelectionManager().getCurrentSelection();
        List<ZoneBox> boxes = new ArrayList<>();

        if (selection != null)
        {
            for (Box box : selection.getAllSubRegionBoxes())
            {
                BlockPos p1 = box.getPos1();
                BlockPos p2 = box.getPos2();

                if (p1 != null && p2 != null)
                {
                    boxes.add(ZoneBox.of(p1.getX(), p1.getY(), p1.getZ(), p2.getX(), p2.getY(), p2.getZ()));
                }
            }
        }

        if (boxes.isEmpty())
        {
            Notify.show(Kind.ERROR, MSG + "error.no_selection");
            return null;
        }

        for (ZoneBox box : boxes)
        {
            if (box.volume() > ZoneBox.MAX_VOLUME)
            {
                Notify.show(Kind.ERROR, MSG + "error.box_too_big", box.volume(), ZoneBox.MAX_VOLUME);
                return null;
            }
        }

        return new Zone(Dimensions.id(mc.level), boxes);
    }
}
