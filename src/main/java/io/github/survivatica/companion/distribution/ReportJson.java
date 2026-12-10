package io.github.survivatica.companion.distribution;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.world.item.Item;

import io.github.survivatica.companion.distribution.DistributionPlanner.Plan;
import io.github.survivatica.companion.distribution.DistributionPlanner.Problem;
import io.github.survivatica.companion.distribution.DistributionPlanner.RegionPlan;
import io.github.survivatica.companion.util.ItemIds;

/** JSON form of a {@link DistributionReport}, sent from the server to the client. */
public final class ReportJson
{
    private ReportJson()
    {
    }

    public static JsonObject write(DistributionReport report)
    {
        JsonObject json = new JsonObject();
        json.addProperty("placement", report.placementName());
        json.addProperty("executed", report.executed());
        json.addProperty("fingerprint", report.fingerprint());
        json.addProperty("millis", report.millis());
        json.add("others", ItemIds.write(report.others()));
        json.add("problems", writeProblems(report.problems()));

        Plan<Item> plan = report.plan();

        if (plan != null)
        {
            JsonObject p = new JsonObject();
            JsonArray regions = new JsonArray();

            for (RegionPlan<Item> r : plan.regions())
            {
                JsonObject region = new JsonObject();
                region.addProperty("name", r.name());
                region.add("allocated", ItemIds.write(r.allocated()));
                region.add("missing", ItemIds.write(r.missing()));
                region.addProperty("stacks", r.stacks());
                region.addProperty("boxes", r.boxes());
                region.addProperty("outputSlots", r.outputSlots());
                regions.add(region);
            }

            p.add("regions", regions);
            p.add("leftover", ItemIds.write(plan.leftover()));
            p.addProperty("leftoverStacks", plan.leftoverStacks());
            p.addProperty("boxesAvailable", plan.boxesAvailable());
            p.addProperty("boxesForRegions", plan.boxesForRegions());
            p.addProperty("boxesForLeftover", plan.boxesForLeftover());
            p.addProperty("looseLeftoverStacks", plan.looseLeftoverStacks());
            p.addProperty("inputSlotsNeeded", plan.inputSlotsNeeded());
            p.addProperty("inputSlots", plan.inputSlots());
            p.add("problems", writeProblems(plan.problems()));
            json.add("plan", p);
        }

        return json;
    }

    public static DistributionReport read(JsonObject json)
    {
        Plan<Item> plan = null;

        if (json.has("plan") && json.get("plan").isJsonObject())
        {
            JsonObject p = json.getAsJsonObject("plan");
            List<RegionPlan<Item>> regions = new ArrayList<>();

            for (JsonElement e : p.getAsJsonArray("regions"))
            {
                JsonObject r = e.getAsJsonObject();
                regions.add(new RegionPlan<>(r.get("name").getAsString(),
                        ItemIds.read(r.getAsJsonObject("allocated")), ItemIds.read(r.getAsJsonObject("missing")),
                        r.get("stacks").getAsInt(), r.get("boxes").getAsInt(), r.get("outputSlots").getAsInt()));
            }

            plan = new Plan<>(regions, ItemIds.read(p.getAsJsonObject("leftover")), p.get("leftoverStacks").getAsInt(),
                    p.get("boxesAvailable").getAsInt(), p.get("boxesForRegions").getAsInt(), p.get("boxesForLeftover").getAsInt(),
                    p.get("looseLeftoverStacks").getAsInt(), p.get("inputSlotsNeeded").getAsInt(), p.get("inputSlots").getAsInt(),
                    readProblems(p.getAsJsonArray("problems")));
        }

        return new DistributionReport(json.get("placement").getAsString(), plan, readProblems(json.getAsJsonArray("problems")),
                json.get("executed").getAsBoolean(), json.get("fingerprint").getAsInt(),
                ItemIds.read(json.getAsJsonObject("others")), json.has("millis") ? json.get("millis").getAsLong() : 0);
    }

    public static JsonArray writeProblems(List<Problem> problems)
    {
        JsonArray array = new JsonArray();

        for (Problem problem : problems)
        {
            JsonObject p = new JsonObject();
            p.addProperty("key", problem.key());
            JsonArray args = new JsonArray();

            for (Object arg : problem.args())
            {
                args.add(arg instanceof Number n ? new JsonPrimitive(n) : new JsonPrimitive(String.valueOf(arg)));
            }

            p.add("args", args);
            array.add(p);
        }

        return array;
    }

    public static List<Problem> readProblems(JsonArray array)
    {
        List<Problem> problems = new ArrayList<>();

        if (array == null)
        {
            return problems;
        }

        for (JsonElement e : array)
        {
            JsonObject p = e.getAsJsonObject();
            List<Object> args = new ArrayList<>();

            for (JsonElement arg : p.getAsJsonArray("args"))
            {
                JsonPrimitive prim = arg.getAsJsonPrimitive();
                args.add(prim.isNumber() ? (Object) prim.getAsLong() : prim.getAsString());
            }

            problems.add(new Problem(p.get("key").getAsString(), args));
        }

        return problems;
    }
}
