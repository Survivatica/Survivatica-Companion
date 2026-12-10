package io.github.survivatica.companion.distribution;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.github.survivatica.companion.client.ClientNet;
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
 * needs), sends it to the server side of the mod, which uses the player's zones, and shows the report. Execution requires a recent preview of the
 * very same plan (same fingerprint).
 */
public final class DistributionController
{
    public static final DistributionController INSTANCE = new DistributionController();

    private static final String MSG = "survivatica.distribution.";

    private volatile Set<String> regionsWithTooSmallOutput = Set.of();
    private int previewFingerprint;
    private boolean pendingExecute;
    @Nullable private volatile DistributionReport lastReport;
    private volatile int reportCount;
    private long previewTime;

    private DistributionController()
    {
    }

    public boolean preview()
    {
        this.request(false, this.previewFingerprint);
        return true;
    }

    public boolean execute()
    {
        if (this.previewTime == 0 || System.currentTimeMillis() - this.previewTime > Configs.Generic.PREVIEW_VALIDITY.getIntegerValue() * 1000L)
        {
            say(Component.translatable(MSG + "preview_first").withStyle(ChatFormatting.YELLOW));
            return true;
        }

        this.request(true, this.previewFingerprint);
        return true;
    }

    /** Sends a preview or execution request; the answer arrives in {@link #onReport}. Public for the tests. */
    public void request(boolean execute, int fingerprint)
    {
        DistributionRequest request = this.buildRequest();

        if (request == null)
        {
            return;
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
        say(Component.translatable(execute ? MSG + "running" : MSG + "planning").withStyle(ChatFormatting.GRAY));
        ClientNet.send(Msg.DISTRIBUTE, body);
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

        for (Component line : describe(report))
        {
            say(line);
        }
    }

    /** Request for the selected placement, regions in build order; null (after a message) if not possible. */
    @Nullable
    public DistributionRequest buildRequest()
    {
        ZoneData data = ZoneManager.getInstance().getData();

        if (!ClientNet.available())
        {
            say(Component.translatable("survivatica.message.error.server_missing_mod").withStyle(ChatFormatting.RED));
            return null;
        }

        if (data == null)
        {
            say(Component.translatable("survivatica.message.error.not_synced").withStyle(ChatFormatting.RED));
            return null;
        }

        SchematicPlacement placement = DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement();

        if (placement == null || placement.getSchematic() == null)
        {
            say(Component.translatable("survivatica.message.error.no_placement").withStyle(ChatFormatting.RED));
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

    // ---------------------------------------------------------------- report text

    public static List<Component> describe(DistributionReport report)
    {
        List<Component> lines = new ArrayList<>();
        Plan<Item> plan = report.plan();

        if (plan != null)
        {
            lines.add(Component.translatable(report.executed() ? MSG + "header_done" : MSG + "header_preview",
                    report.placementName(), plan.regions().size(), plan.boxesForRegions(), plan.boxesAvailable())
                    .withStyle(ChatFormatting.GOLD));

            for (RegionPlan<Item> region : plan.regions())
            {
                MutableComponent line = Component.translatable(MSG + "region", region.name(), region.boxes(), region.stacks(), region.outputSlots());

                if (!region.missing().isEmpty())
                {
                    line.append(Component.translatable(MSG + "region_missing", items(region.missing(), 3)).withStyle(ChatFormatting.RED));
                }

                lines.add(line);
            }

            lines.add(Component.translatable(MSG + "leftover", plan.leftoverStacks(), plan.boxesForLeftover(), plan.looseLeftoverStacks())
                    .withStyle(ChatFormatting.GRAY));

            if (!report.others().isEmpty())
            {
                lines.add(Component.translatable(MSG + "others", items(report.others(), 3)).withStyle(ChatFormatting.GRAY));
            }
        }

        for (Problem problem : report.problems())
        {
            lines.add(Component.translatable(MSG + "problem." + problem.key(), problem.args().toArray()).withStyle(ChatFormatting.RED));
        }

        if (report.executed())
        {
            lines.add(Component.translatable(MSG + "done").withStyle(ChatFormatting.GREEN));
        }
        else if (report.ok())
        {
            lines.add(Component.translatable(MSG + "confirm").withStyle(ChatFormatting.GREEN));
        }

        return lines;
    }

    private static Component items(Map<Item, Long> items, int max)
    {
        MutableComponent text = Component.empty();
        int shown = 0;

        for (Map.Entry<Item, Long> e : items.entrySet())
        {
            if (shown == max)
            {
                text.append(Component.translatable(MSG + "and_more", items.size() - max));
                break;
            }

            if (shown > 0) text.append(", ");
            text.append(e.getValue() + " ").append(new ItemStack(e.getKey()).getHoverName());
            shown++;
        }

        return text;
    }

    private static void say(Component message)
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player != null)
        {
            mc.player.displayClientMessage(message, false);
        }
    }
}
