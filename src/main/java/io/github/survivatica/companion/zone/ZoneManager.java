package io.github.survivatica.companion.zone;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import io.github.survivatica.companion.util.Dimensions;
import io.github.survivatica.companion.util.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.LevelResource;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.util.InfoUtils;

import io.github.survivatica.companion.SurvivaticaCompanion;

/**
 * Holds the zones of the current world, saved in {@code <world save>/survivatica/zones.json}
 * (singleplayer only), and implements the hotkey actions that edit them from Litematica's area selection.
 */
public final class ZoneManager
{
    private static final ZoneManager INSTANCE = new ZoneManager();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String MSG = "survivatica.message.";

    @Nullable private Path file;
    /** Read from the server thread by the storage scanner. */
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

    // ---------------------------------------------------------------- world lifecycle

    /** Called after every world change (join, leave, dimension change). */
    public void onWorldChanged(Minecraft mc)
    {
        Path newFile = mc.level != null ? zonesFile(mc) : null;

        if (newFile == null)
        {
            this.file = null;
            this.data = null;
            this.currentRegion = null;
            return;
        }

        if (!newFile.equals(this.file))
        {
            this.file = newFile;
            this.data = load(newFile);
            this.currentRegion = null;
        }
    }

    @Nullable
    private static Path zonesFile(Minecraft mc)
    {
        IntegratedServer server = mc.getSingleplayerServer();

        if (server == null)
        {
            return null; // multiplayer: out of scope for now
        }

        return server.getWorldPath(LevelResource.ROOT).resolve("survivatica").resolve("zones.json").normalize();
    }

    private static ZoneData load(Path file)
    {
        if (!Files.isReadable(file))
        {
            return new ZoneData();
        }

        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8))
        {
            return ZoneJson.read(JsonParser.parseReader(reader).getAsJsonObject());
        }
        catch (Exception e)
        {
            SurvivaticaCompanion.LOGGER.error("Failed to read zones from '{}', starting empty", file, e);
            return new ZoneData();
        }
    }

    private void save()
    {
        if (this.file == null || this.data == null)
        {
            return;
        }

        try
        {
            Files.createDirectories(this.file.getParent());
            Path tmp = this.file.resolveSibling("zones.json.tmp");

            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8))
            {
                GSON.toJson(ZoneJson.write(this.data), JsonObject.class, writer);
            }

            Files.move(tmp, this.file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (IOException e)
        {
            SurvivaticaCompanion.LOGGER.error("Failed to save zones to '{}'", this.file, e);
            InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, MSG + "error.save_failed");
        }
    }

    // ---------------------------------------------------------------- hotkey actions

    public boolean setStorageFromSelection()
    {
        Zone zone = this.zoneFromSelection();

        if (zone != null)
        {
            this.data.setStorage(zone);
            this.save();
            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, MSG + "storage_set", zone.boxes().size(), zone.volume());
        }

        return true;
    }

    public boolean setInputFromSelection()
    {
        Zone zone = this.zoneFromSelection();

        if (zone != null)
        {
            this.data.setInput(zone);
            this.save();
            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, MSG + "input_set", zone.boxes().size(), zone.volume());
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
            InfoUtils.showGuiOrInGameMessage(MessageType.INFO, MSG + "all_outputs_assigned", regions.size());
            return true;
        }

        Zone zone = this.zoneFromSelection();

        if (zone == null)
        {
            return true;
        }

        this.data.setOutput(region, zone);
        this.save();

        String next = RegionOrder.nextUnassignedAfter(regions, this.data.getOutputs().keySet(), region);

        if (next == null)
        {
            next = RegionOrder.firstUnassigned(regions, this.data.getOutputs().keySet());
        }

        this.currentRegion = next;
        int done = this.countAssigned(regions);

        if (next != null)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, MSG + "output_set_next",
                    region, zone.boxes().size(), done, regions.size(), next);
        }
        else
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, MSG + "output_set_last",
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
                this.save();
                this.currentRegion = region;
                InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, MSG + "output_cleared", region);
            }
            else
            {
                this.showCurrentRegion(regions);
            }
        }

        return true;
    }

    public boolean showSummary()
    {
        if (!this.checkWorld())
        {
            return true;
        }

        Zone storage = this.data.getStorage();
        Zone input = this.data.getInput();
        InfoUtils.showGuiOrInGameMessage(MessageType.INFO, MSG + "summary_storage",
                storage != null ? storage.boxes().size() : 0, storage != null ? storage.volume() : 0);
        InfoUtils.showGuiOrInGameMessage(MessageType.INFO, MSG + "summary_input",
                input != null ? input.boxes().size() : 0, input != null ? input.volume() : 0);

        List<String> regions = this.regionsOf(DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement());

        if (regions != null)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.INFO, MSG + "summary_outputs",
                    this.countAssigned(regions), regions.size());
            this.showCurrentRegion(regions);
        }
        else
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.INFO, MSG + "summary_outputs_saved", this.data.getOutputs().size());
        }

        return true;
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
        InfoUtils.showGuiOrInGameMessage(MessageType.INFO, zone != null ? MSG + "region_assigned" : MSG + "region_unassigned",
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
        if (this.data == null)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, MSG + "error.singleplayer_only");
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
            InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, MSG + "error.no_placement");
            return null;
        }

        if (!placement.getName().equals(this.data.getPlacementName()))
        {
            this.data.setPlacementName(placement.getName());
            this.save();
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
            InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, MSG + "error.no_selection");
            return null;
        }

        for (ZoneBox box : boxes)
        {
            if (box.volume() > ZoneBox.MAX_VOLUME)
            {
                InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, MSG + "error.box_too_big", box.volume(), ZoneBox.MAX_VOLUME);
                return null;
            }
        }

        return new Zone(Dimensions.id(mc.level), boxes);
    }
}
