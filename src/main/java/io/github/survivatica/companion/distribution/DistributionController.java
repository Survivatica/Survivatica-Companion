package io.github.survivatica.companion.distribution;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.github.survivatica.companion.client.ClientNet;
import io.github.survivatica.companion.client.Notify;
import io.github.survivatica.companion.client.Notify.Kind;
import io.github.survivatica.companion.gui.DistributionScreen;
import io.github.survivatica.companion.net.Msg;
import io.github.survivatica.companion.util.ItemIds;
import io.github.survivatica.companion.util.Nullable;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.materials.MaterialListEntry;
import fi.dy.masa.litematica.materials.MaterialListUtils;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;

import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.distribution.DistributionPlanner.Plan;
import io.github.survivatica.companion.distribution.DistributionPlanner.Problem;
import io.github.survivatica.companion.distribution.DistributionPlanner.RegionPlan;
import io.github.survivatica.companion.distribution.DistributionRequest.RegionRequest;
import io.github.survivatica.companion.zone.RegionOrder;
import io.github.survivatica.companion.zone.ZoneData;
import io.github.survivatica.companion.zone.ZoneManager;

/**
 * Client side of the distribution: builds the request from the selected Litematica placement (what each region
 * needs), sends it to the server side of the mod, which uses the player's zones; the report shows in the
 * distribution screen. Execution requires a recent preview of the
 * very same plan (same fingerprint).
 */
public final class DistributionController
{
    public static final DistributionController INSTANCE = new DistributionController();

    private static final String MSG = "survivatica.distribution.";

    private volatile Set<String> regionsWithTooSmallOutput = Set.of();
    private int previewFingerprint;
    private boolean pendingExecute;
    private volatile boolean loading;
    /** The last execution can be undone (as far as the client knows; the server decides). */
    private volatile boolean undoAvailable;
    private volatile boolean lastUndone;
    @Nullable private volatile String lastUndoKey;
    private volatile int undoCount;
    @Nullable private volatile DistributionReport lastReport;
    private volatile int reportCount;
    private long previewTime;

    private DistributionController()
    {
    }

    /** K+P: opens the distribution screen and asks the server for a fresh preview. */
    public boolean preview()
    {
        if (this.request(false, this.previewFingerprint))
        {
            Minecraft.getInstance().setScreen(new DistributionScreen());
        }

        return true;
    }

    /** K+D or the screen's button: runs the distribution previewed last (if still recent). */
    public boolean execute()
    {
        if (!this.canExecute())
        {
            Notify.show(Kind.WARNING, MSG + "preview_first");
            return true;
        }

        this.request(true, this.previewFingerprint);
        return true;
    }

    /** K+U or the screen's button: asks the server to put the containers back as before the last distribution. */
    public boolean undo()
    {
        if (!ClientNet.available())
        {
            Notify.show(Kind.ERROR, "survivatica.message.error.server_missing_mod");
            return true;
        }

        ClientNet.send(Msg.UNDO, new JsonObject());
        return true;
    }

    /** The server answered an undo request. */
    public void onUndone(boolean ok, String key, Object[] args)
    {
        this.lastUndoKey = key;
        this.undoCount++;

        if (ok)
        {
            this.undoAvailable = false;
            this.lastUndone = true;
            this.previewTime = 0;
        }
        else if (key.equals("nothing"))
        {
            this.undoAvailable = false;
        }

        Notify.show(ok ? Kind.SUCCESS : Kind.ERROR, "survivatica.undo." + key, args);
        DistributionScreen.refreshIfOpen();
    }

    public boolean isUndoAvailable()
    {
        return this.undoAvailable && !this.loading;
    }

    /** The last execution shown was undone. */
    public boolean isLastUndone()
    {
        return this.lastUndone;
    }

    /** For the tests. */
    @Nullable
    public String getLastUndoKey()
    {
        return this.lastUndoKey;
    }

    public int getUndoCount()
    {
        return this.undoCount;
    }

    /** A successful preview that is still recent, and no request on its way. */
    public boolean canExecute()
    {
        return !this.loading && this.previewTime != 0
               && System.currentTimeMillis() - this.previewTime <= Configs.Generic.PREVIEW_VALIDITY.getIntegerValue() * 1000L;
    }

    /** A request was sent and its report has not arrived yet. */
    public boolean isLoading()
    {
        return this.loading;
    }

    /** True if the last request was an execution. */
    public boolean wasExecution()
    {
        return this.pendingExecute;
    }

    /** Sends a preview or execution request; the answer arrives in {@link #onReport}. Public for the tests. */
    public boolean request(boolean execute, int fingerprint)
    {
        DistributionRequest request = this.buildRequest();

        if (request == null)
        {
            return false;
        }

        JsonObject body = new JsonObject();
        body.addProperty("execute", execute);
        body.addProperty("fingerprint", fingerprint);
        body.addProperty("placement", request.placementName());
        JsonArray regions = new JsonArray();

        for (RegionRequest region : request.regions())
        {
            JsonObject r = new JsonObject();
            r.addProperty("name", region.name());
            r.add("demand", ItemIds.write(region.demand()));
            regions.add(r);
        }

        body.add("regions", regions);
        this.pendingExecute = execute;
        this.loading = true;
        ClientNet.send(Msg.DISTRIBUTE, body);
        DistributionScreen.refreshIfOpen();
        return true;
    }

    /** Last report received, and how many were received (for the tests). */
    @Nullable
    public DistributionReport getLastReport()
    {
        return this.lastReport;
    }

    public int getReportCount()
    {
        return this.reportCount;
    }

    /** Regions whose output was too small at the last preview or run (drawn in the warning color). */
    public Set<String> getRegionsWithTooSmallOutput()
    {
        return this.regionsWithTooSmallOutput;
    }

    /** The server answered a preview or an execution. */
    public void onReport(DistributionReport report)
    {
        boolean execute = this.pendingExecute;
        this.loading = false;
        this.lastUndone = false;

        if (report.executed())
        {
            this.undoAvailable = true;
        }
        this.lastReport = report;
        this.reportCount++;
        Set<String> tooSmall = new HashSet<>();

        for (Problem problem : report.problems())
        {
            if (problem.key().equals("output_too_small") && !problem.args().isEmpty())
            {
                tooSmall.add(String.valueOf(problem.args().get(0)));
            }
        }

        this.regionsWithTooSmallOutput = Set.copyOf(tooSmall);

        if (!execute && report.ok())
        {
            this.previewFingerprint = report.fingerprint();
            this.previewTime = System.currentTimeMillis();
        }
        else if (execute)
        {
            this.previewTime = 0; // a new preview is needed before the next execution
        }

        if (!DistributionScreen.refreshIfOpen())
        {
            // Screen closed (K+D from the game): a one-line summary
            if (report.executed())
            {
                Notify.show(Kind.SUCCESS, MSG + "notify.done", report.plan().regions().size(), report.plan().boxesForRegions());
            }
            else if (!report.ok())
            {
                Notify.show(Kind.ERROR, MSG + "notify.problems", report.problems().size());
            }
            else
            {
                Notify.show(Kind.INFO, MSG + "notify.preview", report.plan().regions().size(), report.plan().boxesForRegions());
            }
        }
    }

    /** Request for the selected placement, regions in build order; null (after a message) if not possible. */
    @Nullable
    public DistributionRequest buildRequest()
    {
        ZoneData data = ZoneManager.getInstance().getData();

        if (!ClientNet.available())
        {
            Notify.show(Kind.ERROR, "survivatica.message.error.server_missing_mod");
            return null;
        }

        if (data == null)
        {
            Notify.show(Kind.ERROR, "survivatica.message.error.not_synced");
            return null;
        }

        SchematicPlacement placement = DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement();

        if (placement == null || placement.getSchematic() == null)
        {
            Notify.show(Kind.ERROR, "survivatica.message.error.no_placement");
            return null;
        }

        List<String> regions = RegionOrder.sorted(placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.ANY).keySet());
        List<RegionRequest> requests = new ArrayList<>();

        for (String region : regions)
        {
            Map<Item, Long> demand = new LinkedHashMap<>();

            for (MaterialListEntry entry : MaterialListUtils.createMaterialListFor(placement.getSchematic(), List.of(region)))
            {
                Item item = entry.getStack().getItem();

                if (item != Items.AIR && entry.getCountTotal() > 0)
                {
                    demand.merge(item, (long) entry.getCountTotal(), Long::sum);
                }
            }

            requests.add(new RegionRequest(region, demand, data.getOutputs().get(region)));
        }

        return new DistributionRequest(placement.getName(), data.getInput(), requests);
    }
}
