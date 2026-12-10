package io.github.survivatica.companion.gametest;

import java.nio.file.Path;
import java.util.Objects;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.malilib.registry.Registry;

import io.github.survivatica.companion.Reference;
import io.github.survivatica.companion.SurvivaticaMod;
import io.github.survivatica.companion.compat.ModMenuImpl;
import io.github.survivatica.companion.gui.GuiConfigs;
import io.github.survivatica.companion.zone.ZoneManager;

import static io.github.survivatica.companion.gametest.TestUtil.*;

/**
 * UI: zones drawn in the world, config screen tabs, entry in MaLiLib's mod switcher (Litematica's config
 * screen), Mod Menu factory. Screenshots are written to the run directory's screenshots/ folder.
 */
public class UiClientGameTest implements FabricClientGameTest
{
    @Override
    public void runTest(ClientGameTestContext context)
    {
        try (TestSingleplayerContext world = context.worldBuilder().create())
        {
            world.getClientWorld().waitForChunksRender();
            waitForZones(context);
            world.getServer().runCommand("time set day");
            world.getServer().runCommand("weather clear");

            BlockPos base = world.getServer().computeOnServer(server -> {
                BlockPos b = server.getPlayerList().getPlayers().get(0).blockPosition().offset(0, 0, 8);
                for (int i = 0; i < 4; i++) server.overworld().setBlockAndUpdate(b.offset(i * 3, 0, 0), Blocks.CHEST.defaultBlockState());
                return b;
            });

            context.runOnClient(mc -> {
                AreaSelection area = new AreaSelection();
                area.setName("ui_build");
                area.addSubRegionBox(new Box(new BlockPos(0, 0, 0), new BlockPos(1, 1, 1), "Region_1"), false);
                area.addSubRegionBox(new Box(new BlockPos(5, 0, 0), new BlockPos(6, 1, 1), "Region_2"), false);
                LitematicaSchematic schematic = Objects.requireNonNull(LitematicaSchematic.createEmptySchematic(area, "gametest"));
                SchematicPlacement placement = SchematicPlacement.createFor(schematic, base.offset(0, 30, 30), "ui_build", true, false);
                DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, false);
                DataManager.getSchematicPlacementManager().setSelectedSchematicPlacement(placement);

                ZoneManager zones = ZoneManager.getInstance();
                select(new Box(base.offset(0, 0, 0), base.offset(1, 1, 0), "storage"));
                zones.setStorageFromSelection();
                select(new Box(base.offset(3, 0, 0), base.offset(3, 0, 0), "input"));
                zones.setInputFromSelection();
                select(new Box(base.offset(6, 0, 0), base.offset(6, 0, 0), "o1"));
                zones.assignOutputFromSelection(); // Region_1, current becomes Region_2
                select(new Box(base.offset(9, 0, 0), base.offset(9, 1, 0), "o2"));
                zones.assignOutputFromSelection(); // Region_2
                zones.stepRegion(-1);               // current = Region_2 (last)
                DataManager.getSelectionManager().getCurrentSelection().removeAllSubRegionBoxes(); // only our zones on screen
            });

            context.waitTicks(3);
            log(context.takeScreenshot("survivatica_actionbar"));

            context.setScreen(io.github.survivatica.companion.gui.ZonesScreen::new);
            context.waitTicks(3);
            log(context.takeScreenshot("survivatica_zones_screen"));
            context.setScreen(() -> null);

            // Look at the zones from a few blocks away
            world.getServer().runCommand(String.format("tp @a %d %d %d 0 30", base.getX() + 5, base.getY() + 3, base.getZ() - 6));
            world.getClientWorld().waitForChunksRender();
            context.waitTicks(140); // let MaLiLib's on-screen messages (5 s) fade out
            log(context.takeScreenshot("survivatica_zones"));

            // Config screen, every tab
            for (GuiConfigs.Tab tab : GuiConfigs.Tab.values())
            {
                context.runOnClient(mc -> GuiConfigs.setCurrentTab(tab));
                context.setScreen(GuiConfigs::new);
                context.waitTicks(5);
                log(context.takeScreenshot("survivatica_config_" + tab.name().toLowerCase()));
            }

            // Reachable from MaLiLib's mod switcher (shown on Litematica's config screen)
            context.runOnClient(mc -> check(Registry.CONFIG_SCREEN.getAllModsWithConfigScreens().stream()
                    .anyMatch(info -> Reference.MOD_ID.equals(modId(info))), "not listed in MaLiLib's config switcher"));
            context.setScreen(fi.dy.masa.litematica.gui.GuiConfigs::new);
            context.waitTicks(5);
            log(context.takeScreenshot("survivatica_litematica_config"));

            // Mod Menu's "Configure" button
            context.runOnClient(mc -> check(new ModMenuImpl().getModConfigScreenFactory().create(null) instanceof GuiConfigs,
                    "Mod Menu factory must open our config screen"));
            context.setScreen(() -> null);
        }
    }

    /** ModInfo is a class with getModId() before 1.21.11, a record with modId() after. */
    private static Object modId(Object info)
    {
        for (String name : new String[] { "modId", "getModId" })
        {
            try
            {
                return info.getClass().getMethod(name).invoke(info);
            }
            catch (ReflectiveOperationException ignored)
            {
            }
        }

        throw new AssertionError("ModInfo has no mod id accessor");
    }

    private static void log(Path screenshot)
    {
        SurvivaticaMod.LOGGER.info("Screenshot: {}", screenshot.toAbsolutePath());
    }
}
