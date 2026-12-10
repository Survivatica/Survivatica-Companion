package io.github.survivatica.companion.gametest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;

import io.github.survivatica.companion.distribution.DistributionReport;
import io.github.survivatica.companion.server.CompanionServer;
import io.github.survivatica.companion.storage.StorageTotals;
import io.github.survivatica.companion.zone.ZoneBox;
import io.github.survivatica.companion.zone.ZoneManager;

import static io.github.survivatica.companion.gametest.DistributionClientGameTest.container;
import static io.github.survivatica.companion.gametest.DistributionClientGameTest.deep;
import static io.github.survivatica.companion.gametest.DistributionClientGameTest.fill;
import static io.github.survivatica.companion.gametest.DistributionClientGameTest.run;
import static io.github.survivatica.companion.gametest.DistributionClientGameTest.shulker;
import static io.github.survivatica.companion.gametest.TestUtil.*;

/**
 * Multiplayer: a dedicated server with the mod, the client connects to it. Zones are saved on the server,
 * the storage zone is counted there, the distribution runs there; a permission level, when required, is enforced.
 */
public class ServerClientGameTest implements FabricClientGameTest
{
    @Override
    public void runTest(ClientGameTestContext context)
    {
        try (TestDedicatedServerContext server = context.worldBuilder().createServer())
        {
            try (TestServerConnection connection = server.connect())
            {
                connection.getClientWorld().waitForChunksRender();
                waitForZones(context);

                BlockPos base = server.computeOnServer(s -> {
                    ServerLevel level = s.overworld();
                    BlockPos b = s.getPlayerList().getPlayers().get(0).blockPosition().offset(3, 0, 3);
                    level.setBlockAndUpdate(b, Blocks.CHEST.defaultBlockState());          // input
                    container(level, b).setItem(0, shulker(Items.STONE, 2));
                    container(level, b).setItem(1, new ItemStack(Items.SHULKER_BOX));
                    level.setBlockAndUpdate(b.offset(0, 0, 3), Blocks.CHEST.defaultBlockState()); // output
                    level.setBlockAndUpdate(b.offset(4, 0, 0), Blocks.CHEST.defaultBlockState()); // storage
                    container(level, b.offset(4, 0, 0)).setItem(0, new ItemStack(Items.GLASS, 12));
                    return b;
                });

                context.runOnClient(mc -> {
                    createPlacement(base.offset(0, 20, 20));
                    ZoneManager zones = ZoneManager.getInstance();
                    select(new Box(base.offset(4, 0, 0), base.offset(4, 0, 0), "storage"));
                    zones.setStorageFromSelection();
                    select(new Box(base, base, "input"));
                    zones.setInputFromSelection();
                    select(new Box(base.offset(0, 0, 3), base.offset(0, 0, 3), "out"));
                    zones.assignOutputFromSelection();
                });
                roundTrip(context);

                // Zones saved by the server, in the server's world
                UUID player = context.computeOnClient(mc -> mc.player.getUUID());
                Path file = server.computeOnServer(s -> s.getWorldPath(LevelResource.ROOT).resolve("survivatica").resolve("players").resolve(player + ".json"));
                check(Files.isRegularFile(file), "zones saved on the server at " + file);

                // Storage counted on the server, totals sent to the client
                server.runOnServer(s -> CompanionServer.get().storage().scan(s.getPlayerList().getPlayers().get(0)));
                roundTrip(context);
                checkEquals(12, context.computeOnClient(mc -> StorageTotals.get().getInt(Items.GLASS)), "storage glass counted by the server");

                // Distribution on the server
                DistributionReport preview = run(context, false, 0);
                check(preview.ok(), "preview problems: " + preview.problems());
                DistributionReport done = run(context, true, preview.fingerprint());
                check(done.executed(), "not executed: " + done.problems());
                server.runOnServer(s -> checkEquals(Map.of("stone", 100L, "#boxes", 1L), deep(s.overworld(), base.offset(0, 0, 3)), "output on the server"));

                // Required permission level: players are not operators, the change is refused and undone
                server.runOnServer(s -> CompanionServer.get().config().requiredPermissionLevel = 2);
                context.runOnClient(mc -> {
                    select(new Box(base.offset(1, 0, 0), base.offset(1, 0, 0), "input2"));
                    ZoneManager.getInstance().setInputFromSelection();
                });
                roundTrip(context);
                context.runOnClient(mc -> checkEquals(List.of(ZoneBox.of(base.getX(), base.getY(), base.getZ(), base.getX(), base.getY(), base.getZ())),
                        Objects.requireNonNull(ZoneManager.getInstance().getData().getInput()).boxes(), "input after a refused change"));
                DistributionReport refused = run(context, false, 0);
                checkEquals("permission", refused.problems().get(0).key(), "distribution refused without the permission level");
                server.runOnServer(s -> CompanionServer.get().config().requiredPermissionLevel = 0);
            }
        }
    }

    private static void createPlacement(BlockPos origin)
    {
        AreaSelection area = new AreaSelection();
        area.setName("server_build");
        area.addSubRegionBox(new Box(new BlockPos(0, 0, 0), new BlockPos(9, 9, 0), "Region_1"), false);
        LitematicaSchematic schematic = Objects.requireNonNull(LitematicaSchematic.createEmptySchematic(area, "gametest"));
        fill(schematic.getSubRegionContainer("Region_1"), List.of(Blocks.STONE), List.of(100));
        SchematicPlacement placement = SchematicPlacement.createFor(schematic, origin, "server_build", true, false);
        DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, false);
        DataManager.getSchematicPlacementManager().setSelectedSchematicPlacement(placement);
    }
}
