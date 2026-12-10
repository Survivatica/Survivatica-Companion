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
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;

import io.github.survivatica.companion.distribution.DistributionController;
import io.github.survivatica.companion.distribution.DistributionPlanner.Problem;
import io.github.survivatica.companion.distribution.DistributionReport;
import io.github.survivatica.companion.zone.ZoneManager;

import static io.github.survivatica.companion.gametest.TestUtil.*;

/**
 * Distribution end to end: refused without an output, preview with a shortage served in build order,
 * execution (exact contents per region, existing output items kept, leftover back in the input),
 * a second execution refused because the input changed, and undo (back to before; refused once a chest changed).
 */
public class DistributionClientGameTest implements FabricClientGameTest
{
    @Override
    public void runTest(ClientGameTestContext context)
    {
        try (TestSingleplayerContext world = context.worldBuilder().create())
        {
            world.getClientWorld().waitForChunksRender();
            waitForZones(context);

            BlockPos base = world.getServer().computeOnServer(server -> {
                ServerLevel level = server.overworld();
                BlockPos b = server.getPlayerList().getPlayers().get(0).blockPosition().offset(3, 0, 3);

                // Input chest A: two full shulkers of stone (3200) and loose items
                BlockPos a = b;
                level.setBlockAndUpdate(a, Blocks.CHEST.defaultBlockState());
                Container ca = container(level, a);
                ca.setItem(0, shulker(Items.STONE, 27));            // 1728
                ca.setItem(1, shulker(Items.STONE, 23));            // 1472
                ca.setItem(2, new ItemStack(Items.GLASS, 64));
                ca.setItem(3, new ItemStack(Items.GLASS, 6));
                ca.setItem(4, new ItemStack(Items.OAK_PLANKS, 64));
                ca.setItem(5, new ItemStack(Items.OAK_PLANKS, 36));
                ca.setItem(6, new ItemStack(Items.BRICKS, 20));     // 35 needed: shortage
                ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
                pickaxe.set(DataComponents.DAMAGE, 10);
                ca.setItem(7, pickaxe);                            // damaged: never distributed

                // Input chest B: three empty shulkers
                BlockPos bb = b.offset(2, 0, 0);
                level.setBlockAndUpdate(bb, Blocks.CHEST.defaultBlockState());
                for (int i = 0; i < 3; i++) container(level, bb).setItem(i, new ItemStack(Items.SHULKER_BOX));

                // Outputs: chest, barrel, chest that already holds something
                level.setBlockAndUpdate(b.offset(0, 0, 4), Blocks.CHEST.defaultBlockState());
                level.setBlockAndUpdate(b.offset(2, 0, 4), Blocks.BARREL.defaultBlockState());
                level.setBlockAndUpdate(b.offset(4, 0, 4), Blocks.CHEST.defaultBlockState());
                container(level, b.offset(4, 0, 4)).setItem(0, new ItemStack(Items.DIRT));
                return b;
            });

            context.runOnClient(mc -> {
                createPlacement(base.offset(0, 20, 20));

                ZoneManager zones = ZoneManager.getInstance();
                select(new Box(base, base.offset(2, 0, 0), "input"));
                zones.setInputFromSelection();
                select(new Box(base.offset(0, 0, 4), base.offset(0, 0, 4), "o1"));
                zones.assignOutputFromSelection(); // Region_1
                select(new Box(base.offset(2, 0, 4), base.offset(2, 0, 4), "o2"));
                zones.assignOutputFromSelection(); // Region_2
            });
            roundTrip(context);

            Map<String, Long> inputBefore = world.getServer().computeOnServer(s -> deep(s.overworld(), base, base.offset(2, 0, 0)));

            // 1. Region_10 has no output yet: refused, nothing moved
            DistributionReport refused = run(context, false, 0);
            check(!refused.ok(), "must be refused without an output for Region_10");
            checkEquals("no_output", refused.problems().get(0).key(), "problem");
            checkEquals(inputBefore, world.getServer().computeOnServer(s -> deep(s.overworld(), base, base.offset(2, 0, 0))), "input untouched after a refused preview");

            context.runOnClient(mc -> {
                select(new Box(base.offset(4, 0, 4), base.offset(4, 0, 4), "o3"));
                ZoneManager.getInstance().assignOutputFromSelection(); // Region_10
            });
            roundTrip(context);

            // 2. Preview
            DistributionReport preview = run(context, false, 0);
            check(preview.ok(), "preview problems: " + preview.problems());
            checkEquals(4, preview.plan().boxesForRegions(), "boxes for regions");
            checkEquals(5, preview.plan().boxesAvailable(), "boxes in the input");
            checkEquals(10L, preview.plan().regions().get(0).allocated().get(Items.BRICKS), "Region_1 bricks (served first)");
            checkEquals(15L, preview.plan().regions().get(1).missing().get(Items.BRICKS), "Region_2 missing bricks");
            checkEquals(3, preview.plan().leftoverStacks(), "leftover stacks (70 stone + pickaxe)");
            checkEquals(Map.of(Items.DIAMOND_PICKAXE, 1L), preview.others(), "items never distributed, reported");
            checkEquals(inputBefore, world.getServer().computeOnServer(s -> deep(s.overworld(), base, base.offset(2, 0, 0))), "input untouched after the preview");
            context.setScreen(io.github.survivatica.companion.gui.DistributionScreen::new);
            context.waitTicks(3);
            context.takeScreenshot("survivatica_distribution_preview");
            context.setScreen(() -> null);

            // 3. Execute
            DistributionReport done = run(context, true, preview.fingerprint());
            check(done.executed(), "not executed: " + done.problems());
            context.setScreen(io.github.survivatica.companion.gui.DistributionScreen::new);
            context.waitTicks(3);
            context.takeScreenshot("survivatica_distribution_done");
            context.setScreen(() -> null);

            world.getServer().runOnServer(s -> {
                ServerLevel level = s.overworld();
                checkEquals(Map.of("stone", 130L, "glass", 70L, "bricks", 10L, "#boxes", 1L), deep(level, base.offset(0, 0, 4)), "Region_1 output");
                checkEquals(Map.of("oak_planks", 100L, "bricks", 10L, "#boxes", 1L), deep(level, base.offset(2, 0, 4)), "Region_2 output");
                checkEquals(Map.of("stone", 3000L, "dirt", 1L, "#boxes", 2L), deep(level, base.offset(4, 0, 4)), "Region_10 output");
                checkEquals(Items.DIRT, container(level, base.offset(4, 0, 4)).getItem(0).getItem(), "existing output item kept in place");
                checkEquals(Map.of("stone", 70L, "diamond_pickaxe", 1L, "#boxes", 1L), deep(level, base, base.offset(2, 0, 0)), "input after");
            });

            // 4. Same fingerprint again, but the input changed: refused
            DistributionReport again = run(context, true, preview.fingerprint());
            check(!again.executed(), "second execution must not run");
            checkEquals(List.of("changed_since_preview"), again.problems().stream().map(Problem::key).toList(), "second execution problem");

            // 5. Undo: every container is back as before the distribution
            checkEquals("done", undo(context), "undo");
            world.getServer().runOnServer(s -> {
                ServerLevel level = s.overworld();
                checkEquals(inputBefore, deep(level, base, base.offset(2, 0, 0)), "input after undo");
                checkEquals(Map.of(), deep(level, base.offset(0, 0, 4)), "Region_1 output after undo");
                checkEquals(Map.of(), deep(level, base.offset(2, 0, 4)), "Region_2 output after undo");
                checkEquals(Map.of("dirt", 1L), deep(level, base.offset(4, 0, 4)), "Region_10 output after undo");
            });

            // 6. Nothing left to undo
            checkEquals("nothing", undo(context), "second undo");

            // 7. Distribute again, take a box out of an output: the undo is refused and nothing moves
            DistributionReport preview2 = run(context, false, 0);
            check(preview2.ok(), "second preview problems: " + preview2.problems());
            check(run(context, true, preview2.fingerprint()).executed(), "second execution");
            world.getServer().runOnServer(s -> container(s.overworld(), base.offset(0, 0, 4)).setItem(0, ItemStack.EMPTY));
            Map<String, Long> region2 = world.getServer().computeOnServer(s -> deep(s.overworld(), base.offset(2, 0, 4)));
            checkEquals("changed", undo(context), "undo after a chest changed");
            checkEquals(region2, world.getServer().computeOnServer(s -> deep(s.overworld(), base.offset(2, 0, 4))), "Region_2 output untouched by the refused undo");
        }
    }

    /** Asks the server to undo the last distribution, returns its answer key. */
    static String undo(ClientGameTestContext context)
    {
        int before = context.computeOnClient(mc -> DistributionController.INSTANCE.getUndoCount());
        context.runOnClient(mc -> DistributionController.INSTANCE.undo());

        for (int i = 0; i < 200; i++)
        {
            context.waitTick();

            if (context.computeOnClient(mc -> DistributionController.INSTANCE.getUndoCount()) > before)
            {
                return context.computeOnClient(mc -> DistributionController.INSTANCE.getLastUndoKey());
            }
        }

        throw new AssertionError("no undo answer from the server");
    }

    /** Through the real path: client request, server side of the mod, report back to the client. */
    static DistributionReport run(ClientGameTestContext context, boolean execute, int fingerprint)
    {
        int before = context.computeOnClient(mc -> DistributionController.INSTANCE.getReportCount());
        context.runOnClient(mc -> DistributionController.INSTANCE.request(execute, fingerprint));

        for (int i = 0; i < 200; i++)
        {
            context.waitTick();

            if (context.computeOnClient(mc -> DistributionController.INSTANCE.getReportCount()) > before)
            {
                return Objects.requireNonNull(context.computeOnClient(mc -> DistributionController.INSTANCE.getLastReport()));
            }
        }

        throw new AssertionError("no distribution report from the server");
    }

    /** Placement with Region_1 (130 stone, 70 glass, 10 bricks), Region_2 (100 planks, 25 bricks), Region_10 (3000 stone). */
    private static void createPlacement(BlockPos origin)
    {
        AreaSelection area = new AreaSelection();
        area.setName("distribution_build");
        area.addSubRegionBox(new Box(new BlockPos(0, 0, 0), new BlockPos(9, 10, 1), "Region_1"), false);   // 220 blocks
        area.addSubRegionBox(new Box(new BlockPos(20, 0, 0), new BlockPos(24, 4, 4), "Region_2"), false);  // 125 blocks
        area.addSubRegionBox(new Box(new BlockPos(40, 0, 0), new BlockPos(69, 9, 9), "Region_10"), false); // 3000 blocks
        LitematicaSchematic schematic = Objects.requireNonNull(LitematicaSchematic.createEmptySchematic(area, "gametest"));

        fill(schematic.getSubRegionContainer("Region_1"), List.of(Blocks.STONE, Blocks.GLASS, Blocks.BRICKS), List.of(130, 70, 10));
        fill(schematic.getSubRegionContainer("Region_2"), List.of(Blocks.OAK_PLANKS, Blocks.BRICKS), List.of(100, 25));
        fill(schematic.getSubRegionContainer("Region_10"), List.of(Blocks.STONE), List.of(3000));

        SchematicPlacement placement = SchematicPlacement.createFor(schematic, origin, "distribution_build", true, false);
        DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, false);
        DataManager.getSchematicPlacementManager().setSelectedSchematicPlacement(placement);
    }

    static void fill(LitematicaBlockStateContainer container, List<Block> blocks, List<Integer> counts)
    {
        var size = container.getSize();
        List<Block> sequence = new ArrayList<>();
        for (int i = 0; i < blocks.size(); i++) for (int n = 0; n < counts.get(i); n++) sequence.add(blocks.get(i));
        int i = 0;

        for (int y = 0; y < size.getY() && i < sequence.size(); y++)
            for (int z = 0; z < size.getZ() && i < sequence.size(); z++)
                for (int x = 0; x < size.getX() && i < sequence.size(); x++)
                    container.set(x, y, z, sequence.get(i++).defaultBlockState());

        check(i == sequence.size(), "region too small for its blocks");
    }

    static ItemStack shulker(Item item, int fullStacks)
    {
        List<ItemStack> content = new ArrayList<>();
        for (int i = 0; i < fullStacks; i++) content.add(new ItemStack(item, 64));
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(content));
        return box;
    }

    static Container container(ServerLevel level, BlockPos pos)
    {
        return (Container) level.getBlockEntity(pos);
    }

    /** Item counts by id path, shulker contents opened; shulker boxes counted under "#boxes". */
    static Map<String, Long> deep(ServerLevel level, BlockPos... positions)
    {
        Map<String, Long> counts = new LinkedHashMap<>();

        for (BlockPos pos : positions)
        {
            Container c = container(level, pos);

            for (int slot = 0; slot < c.getContainerSize(); slot++)
            {
                ItemStack stack = c.getItem(slot);

                if (stack.isEmpty()) continue;

                if (stack.is(Items.SHULKER_BOX))
                {
                    counts.merge("#boxes", (long) stack.getCount(), Long::sum);
                    for (ItemStack inner : stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems())
                        counts.merge(id(inner), (long) inner.getCount(), Long::sum);
                }
                else
                {
                    counts.merge(id(stack), (long) stack.getCount(), Long::sum);
                }
            }
        }

        return counts;
    }

    static String id(ItemStack stack)
    {
        String name = stack.getItem().builtInRegistryHolder().getRegisteredName();
        return name.substring(name.indexOf(':') + 1);
    }
}
