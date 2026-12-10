package io.github.survivatica.companion.gametest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;

import io.github.survivatica.companion.SurvivaticaMod;
import io.github.survivatica.companion.distribution.DistributionController;
import io.github.survivatica.companion.distribution.DistributionReport;
import io.github.survivatica.companion.zone.ZoneManager;

import static io.github.survivatica.companion.gametest.DistributionClientGameTest.container;
import static io.github.survivatica.companion.gametest.DistributionClientGameTest.deep;
import static io.github.survivatica.companion.gametest.DistributionClientGameTest.fill;
import static io.github.survivatica.companion.gametest.DistributionClientGameTest.run;
import static io.github.survivatica.companion.gametest.TestUtil.*;

/**
 * CA2.3: a build of 1,000,000 blocks (100 regions of 10,000 blocks, 20 kinds each, 40 kinds in all, about
 * 15,600 stacks in some 580 shulker boxes) is distributed in one server tick, through the real path (material lists
 * on the client, request over the network, plan and write on the server). Times are logged; the test fails above
 * a generous limit so a slow CI machine does not make it flaky.
 */
public class PerfClientGameTest implements FabricClientGameTest
{
    private static final int REGIONS = 100;
    private static final int KINDS_PER_REGION = 20;
    private static final int PER_KIND = 500; // 20 x 500 = 10,000 blocks per region
    private static final int BOXES_PER_REGION = 6; // 20 kinds x 8 stacks = 160 stacks = 6 boxes
    private static final int SPARE_BOXES = 30;
    private static final long MAX_SERVER_MILLIS = 2_000;

    private static final List<Block> BLOCKS = List.of(
            Blocks.STONE, Blocks.GRANITE, Blocks.POLISHED_GRANITE, Blocks.DIORITE, Blocks.POLISHED_DIORITE,
            Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.COBBLESTONE, Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS,
            Blocks.BIRCH_PLANKS, Blocks.JUNGLE_PLANKS, Blocks.ACACIA_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.BRICKS,
            Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.GLASS,
            Blocks.WHITE_WOOL, Blocks.ORANGE_WOOL, Blocks.MAGENTA_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.YELLOW_WOOL,
            Blocks.LIME_WOOL, Blocks.PINK_WOOL, Blocks.GRAY_WOOL, Blocks.WHITE_CONCRETE, Blocks.ORANGE_CONCRETE,
            Blocks.MAGENTA_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.LIME_CONCRETE,
            Blocks.PINK_CONCRETE, Blocks.GRAY_CONCRETE, Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA,
            Blocks.ORANGE_TERRACOTTA, Blocks.QUARTZ_BLOCK);

    @Override
    public void runTest(ClientGameTestContext context)
    {
        try (TestSingleplayerContext world = context.worldBuilder().create())
        {
            world.getClientWorld().waitForChunksRender();
            waitForZones(context);

            // Demand: region i uses 20 kinds, 500 of each
            Map<Item, Long> total = new LinkedHashMap<>();
            for (int r = 0; r < REGIONS; r++) for (Block b : kinds(r)) total.merge(b.asItem(), (long) PER_KIND, Long::sum);

            int[] made = world.getServer().computeOnServer(server -> {
                ServerLevel level = server.overworld();
                BlockPos b = server.getPlayerList().getPlayers().get(0).blockPosition().offset(2, 0, 2);
                List<ItemStack> boxes = new ArrayList<>();
                List<ItemStack> content = new ArrayList<>();

                for (Map.Entry<Item, Long> e : total.entrySet())
                {
                    for (long left = e.getValue(); left > 0; left -= 64)
                    {
                        content.add(new ItemStack(e.getKey(), (int) Math.min(64, left)));

                        if (content.size() == 27)
                        {
                            boxes.add(box(content));
                            content = new ArrayList<>();
                        }
                    }
                }

                if (!content.isEmpty()) boxes.add(box(content));
                for (int i = 0; i < SPARE_BOXES; i++) boxes.add(new ItemStack(Items.SHULKER_BOX));

                int chests = (boxes.size() + 26) / 27;

                for (int c = 0; c < chests; c++)
                {
                    BlockPos pos = b.offset(c * 2, 0, 0);
                    level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
                    Container chest = container(level, pos);
                    for (int s = 0; s < 27 && c * 27 + s < boxes.size(); s++) chest.setItem(s, boxes.get(c * 27 + s));
                }

                for (int r = 0; r < REGIONS; r++)
                {
                    level.setBlockAndUpdate(output(b, r), Blocks.CHEST.defaultBlockState());
                }

                SurvivaticaMod.LOGGER.info("Perf: {} items, {} item kinds, {} shulker boxes in {} input chests",
                        total.values().stream().mapToLong(Long::longValue).sum(), total.size(), boxes.size(), chests);
                return new int[] { chests, boxes.size() };
            });
            int inputChests = made[0];

            BlockPos base = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).blockPosition().offset(2, 0, 2));

            context.runOnClient(mc -> {
                createPlacement(base.offset(0, 40, 80));
                ZoneManager zones = ZoneManager.getInstance();
                select(new Box(base, base.offset((inputChests - 1) * 2, 0, 0), "input"));
                zones.setInputFromSelection();

                for (int r = 0; r < REGIONS; r++)
                {
                    select(new Box(output(base, r), output(base, r), "o" + r));
                    zones.assignOutputFromSelection(); // Region_1, Region_2, ... in build order
                }
            });
            roundTrip(context);

            BlockPos[] inputs = new BlockPos[inputChests];
            for (int c = 0; c < inputChests; c++) inputs[c] = base.offset(c * 2, 0, 0);
            Map<String, Long> inputBefore = world.getServer().computeOnServer(server -> deep(server.overworld(), inputs));

            long buildStart = System.nanoTime();
            context.runOnClient(mc -> Objects.requireNonNull(DistributionController.INSTANCE.buildRequest(), "request"));
            long buildMillis = (System.nanoTime() - buildStart) / 1_000_000;

            long previewStart = System.nanoTime();
            DistributionReport preview = run(context, false, 0);
            long previewRoundTrip = (System.nanoTime() - previewStart) / 1_000_000;
            check(preview.ok(), "preview problems: " + preview.problems());
            checkEquals(REGIONS * BOXES_PER_REGION, preview.plan().boxesForRegions(), "boxes for the regions");
            context.setScreen(io.github.survivatica.companion.gui.DistributionScreen::new);
            context.waitTicks(3);
            context.takeScreenshot("survivatica_distribution_100_regions");
            context.setScreen(() -> null);

            long executeStart = System.nanoTime();
            DistributionReport done = run(context, true, preview.fingerprint());
            long executeRoundTrip = (System.nanoTime() - executeStart) / 1_000_000;
            check(done.executed(), "not executed: " + done.problems());

            SurvivaticaMod.LOGGER.info("Perf: 1,000,000 blocks / {} regions. Client material lists {} ms. Preview: {} ms on the server thread"
                    + " ({} ms round trip). Execution: {} ms on the server thread ({} ms round trip).",
                    REGIONS, buildMillis, preview.millis(), previewRoundTrip, done.millis(), executeRoundTrip);
            check(done.millis() < MAX_SERVER_MILLIS, "execution took " + done.millis() + " ms on the server thread");


            world.getServer().runOnServer(server -> {
                ServerLevel level = server.overworld();

                for (int r : new int[] { 0, 41, REGIONS - 1 })
                {
                    Map<String, Long> expected = new LinkedHashMap<>();
                    for (Block b : kinds(r)) expected.put(DistributionClientGameTest.id(new ItemStack(b)), (long) PER_KIND);
                    expected.put("#boxes", (long) BOXES_PER_REGION);
                    checkEquals(expected, deep(level, output(base, r)), "output of Region_" + (r + 1));
                }

                long boxesLeft = (long) made[1] - (long) REGIONS * BOXES_PER_REGION;
                checkEquals(Map.of("#boxes", boxesLeft), deep(level, inputs), "input after: only the unused empty boxes");
            });

            // Undo the whole build: the input is back as it was
            long undoStart = System.nanoTime();
            checkEquals("done", DistributionClientGameTest.undo(context), "undo of 1,000,000 blocks");
            SurvivaticaMod.LOGGER.info("Perf: undo of 1,000,000 blocks: {} ms round trip", (System.nanoTime() - undoStart) / 1_000_000);
            checkEquals(inputBefore, world.getServer().computeOnServer(server -> deep(server.overworld(), inputs)), "input after undo");
            world.getServer().runOnServer(server -> checkEquals(Map.of(), deep(server.overworld(), output(base, 0)), "output of Region_1 after undo"));
        }
    }

    private static List<Block> kinds(int region)
    {
        List<Block> kinds = new ArrayList<>();
        for (int k = 0; k < KINDS_PER_REGION; k++) kinds.add(BLOCKS.get((region * 7 + k) % BLOCKS.size()));
        return kinds;
    }

    private static BlockPos output(BlockPos base, int region)
    {
        return base.offset((region % 10) * 2, 0, 4 + (region / 10) * 2);
    }

    private static ItemStack box(List<ItemStack> content)
    {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(content));
        return box;
    }

    private static void createPlacement(BlockPos origin)
    {
        AreaSelection area = new AreaSelection();
        area.setName("perf_build");

        for (int r = 0; r < REGIONS; r++)
        {
            area.addSubRegionBox(new Box(new BlockPos(r * 12, 0, 0), new BlockPos(r * 12 + 9, 99, 9), "Region_" + (r + 1)), false);
        }

        LitematicaSchematic schematic = Objects.requireNonNull(LitematicaSchematic.createEmptySchematic(area, "gametest"));

        for (int r = 0; r < REGIONS; r++)
        {
            List<Integer> counts = new ArrayList<>();
            for (int k = 0; k < KINDS_PER_REGION; k++) counts.add(PER_KIND);
            fill(schematic.getSubRegionContainer("Region_" + (r + 1)), kinds(r), counts);
        }

        SchematicPlacement placement = SchematicPlacement.createFor(schematic, origin, "perf_build", true, false);
        DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, false);
        DataManager.getSchematicPlacementManager().setSelectedSchematicPlacement(placement);
    }
}
