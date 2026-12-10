package io.github.survivatica.companion.gametest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.google.gson.JsonParser;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;

import io.github.survivatica.companion.zone.Zone;
import io.github.survivatica.companion.zone.ZoneBox;
import io.github.survivatica.companion.zone.ZoneData;
import io.github.survivatica.companion.zone.ZoneJson;
import io.github.survivatica.companion.zone.ZoneManager;

import static io.github.survivatica.companion.gametest.TestUtil.*;

/**
 * End to end: zones are defined from Litematica selections, outputs chain through the sub-regions of a
 * placement in build order, and everything survives closing and reopening the world.
 */
public class ZonesClientGameTest implements FabricClientGameTest
{
    private static final String DIM = "minecraft:overworld";

    @Override
    public void runTest(ClientGameTestContext context)
    {
        TestWorldSave save;
        UUID player;

        try (TestSingleplayerContext world = context.worldBuilder().create())
        {
            world.getClientWorld().waitForChunksRender();
            save = world.getWorldSave();
            waitForZones(context);
            player = context.computeOnClient(mc -> mc.player.getUUID());

            context.runOnClient(mc -> {
                ZoneManager zones = ZoneManager.getInstance();

                // Storage: two boxes, corners given in reverse order on purpose
                select(new Box(new BlockPos(10, 64, 10), new BlockPos(0, 60, 0), "s1"),
                       new Box(new BlockPos(20, 60, 0), new BlockPos(25, 62, 4), "s2"));
                zones.setStorageFromSelection();

                select(new Box(new BlockPos(-5, 60, -5), new BlockPos(-1, 61, -1), "in"));
                zones.setInputFromSelection();

                // Placement with regions named out of natural order, to check the build order
                AreaSelection area = new AreaSelection();
                area.setName("gametest_build");
                area.addSubRegionBox(new Box(new BlockPos(100, 60, 0), new BlockPos(101, 61, 1), "Region_10"), false);
                area.addSubRegionBox(new Box(new BlockPos(110, 60, 0), new BlockPos(111, 61, 1), "Region_2"), false);
                area.addSubRegionBox(new Box(new BlockPos(120, 60, 0), new BlockPos(121, 61, 1), "Region_1"), false);
                LitematicaSchematic schematic = Objects.requireNonNull(LitematicaSchematic.createEmptySchematic(area, "gametest"));
                SchematicPlacement placement = SchematicPlacement.createFor(schematic, new BlockPos(100, 60, 0), "gametest_build", true, false);
                DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, false);
                DataManager.getSchematicPlacementManager().setSelectedSchematicPlacement(placement);

                // Assign outputs one after the other: Region_1, Region_2, Region_10
                select(new Box(new BlockPos(0, 70, 0), new BlockPos(1, 70, 0), "o1"));
                zones.assignOutputFromSelection();
                select(new Box(new BlockPos(0, 71, 0), new BlockPos(2, 71, 0), "o2"));
                zones.assignOutputFromSelection();
                select(new Box(new BlockPos(0, 72, 0), new BlockPos(3, 72, 0), "o3"));
                zones.assignOutputFromSelection();

                ZoneData data = zones.getData();
                checkEquals(List.of("Region_1", "Region_2", "Region_10"), List.copyOf(data.getOutputs().keySet()), "output regions");
                checkEquals(zone(ZoneBox.of(0, 70, 0, 1, 70, 0)), data.getOutputs().get("Region_1"), "Region_1 output");
                checkEquals(zone(ZoneBox.of(0, 72, 0, 3, 72, 0)), data.getOutputs().get("Region_10"), "Region_10 output");

                // All assigned: "previous" goes to the last region; reassigning replaces Region_10 only
                zones.stepRegion(-1);
                select(new Box(new BlockPos(5, 73, 5), new BlockPos(5, 73, 5), "o3b"));
                zones.assignOutputFromSelection();
                checkEquals(zone(ZoneBox.of(5, 73, 5, 5, 73, 5)), zones.getData().getOutputs().get("Region_10"), "reassigned Region_10");
                checkEquals(3, zones.getData().getOutputs().size(), "output count after reassign");
            });

            roundTrip(context);

            // The server refuses a zone far from the player, and the client copy goes back to the server's
            context.runOnClient(mc -> {
                select(new Box(new BlockPos(90_000, 60, 90_000), new BlockPos(90_001, 60, 90_001), "far"));
                ZoneManager.getInstance().setStorageFromSelection();
            });
            roundTrip(context);
            context.runOnClient(mc -> checkEquals(zone(ZoneBox.of(0, 60, 0, 10, 64, 10), ZoneBox.of(20, 60, 0, 25, 62, 4)),
                    ZoneManager.getInstance().getData().getStorage(), "storage after a refused far zone"));
        }

        // The server saved the player's zones in the world
        Path file = save.getSaveDirectory().resolve("survivatica").resolve("players").resolve(player + ".json");
        check(Files.isRegularFile(file), "zones file must exist at " + file);
        ZoneData fromDisk = readZones(file);

        checkEquals(zone(ZoneBox.of(0, 60, 0, 10, 64, 10), ZoneBox.of(20, 60, 0, 25, 62, 4)), fromDisk.getStorage(), "storage on disk");
        checkEquals("gametest_build", fromDisk.getPlacementName(), "placement name on disk");

        context.runOnClient(mc -> check(ZoneManager.getInstance().getData() == null, "no zone data outside a world"));

        // Reopening the same world loads the same zones
        try (TestSingleplayerContext world = save.open())
        {
            world.getClientWorld().waitForChunksDownload();
            waitForZones(context);
            context.runOnClient(mc -> {
                ZoneData data = ZoneManager.getInstance().getData();
                check(data != null, "zone data after reopening");
                checkEquals(fromDisk.getStorage(), data.getStorage(), "storage after reopening");
                checkEquals(zone(ZoneBox.of(-5, 60, -5, -1, 61, -1)), data.getInput(), "input after reopening");
                checkEquals(fromDisk.getOutputs(), data.getOutputs(), "outputs after reopening");
                checkEquals(zone(ZoneBox.of(5, 73, 5, 5, 73, 5)), data.getOutputs().get("Region_10"), "Region_10 after reopening");
            });
        }
    }

    private static ZoneData readZones(Path file)
    {
        try
        {
            return ZoneJson.read(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
        }
        catch (Exception e)
        {
            throw new AssertionError("cannot read " + file, e);
        }
    }

    private static Zone zone(ZoneBox... boxes)
    {
        return new Zone(DIM, List.of(boxes));
    }
}
