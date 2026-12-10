package io.github.survivatica.companion.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import io.github.survivatica.companion.SurvivaticaMod;
import io.github.survivatica.companion.compat.Compat;
import io.github.survivatica.companion.distribution.DistributionExecutor;
import io.github.survivatica.companion.distribution.DistributionPlanner.Problem;
import io.github.survivatica.companion.distribution.DistributionReport;
import io.github.survivatica.companion.distribution.DistributionRequest;
import io.github.survivatica.companion.distribution.DistributionRequest.RegionRequest;
import io.github.survivatica.companion.distribution.ReportJson;
import io.github.survivatica.companion.distribution.UndoRecord;
import io.github.survivatica.companion.net.Msg;
import io.github.survivatica.companion.net.Payloads;
import io.github.survivatica.companion.net.Wire;
import io.github.survivatica.companion.util.Dimensions;
import io.github.survivatica.companion.util.ItemIds;
import io.github.survivatica.companion.util.Nullable;
import io.github.survivatica.companion.zone.Zone;
import io.github.survivatica.companion.zone.ZoneBox;
import io.github.survivatica.companion.zone.ZoneData;
import io.github.survivatica.companion.zone.ZoneJson;

/**
 * Server side of the mod, one instance per running server (integrated or dedicated). It owns the players' zones,
 * scans their storage zones and runs the distributions, on the server thread. Every request from a client is
 * checked: permission level, zone size, same dimension and distance to the player.
 */
public final class CompanionServer
{
    private static final int MAX_REGIONS = 4096;
    private static final int MAX_ITEMS_PER_REGION = 4096;

    @Nullable private static volatile CompanionServer current;

    private final MinecraftServer server;
    private final ServerConfig config;
    private final ZoneStore zones;
    private final StorageService storage;
    private final Map<UUID, Wire.Assembler> assemblers = new HashMap<>();
    /** Last distribution of each player, to undo it (kept while the server runs, across reconnections). */
    private final Map<UUID, UndoRecord> undos = new HashMap<>();
    /** Players whose client has this mod (they said hello). */
    private final Set<UUID> clients = new HashSet<>();

    private CompanionServer(MinecraftServer server)
    {
        this.server = server;
        this.config = ServerConfig.load();
        this.zones = new ZoneStore(server);
        this.storage = new StorageService(this);
    }

    public static void init()
    {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> current = new CompanionServer(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> current = null);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            CompanionServer cs = current;
            if (cs != null && cs.server == server) cs.storage.tick();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CompanionServer cs = current;
            if (cs != null) cs.onLeave(handler.getPlayer());
        });
        ServerPlayNetworking.registerGlobalReceiver(Payloads.ToServer.TYPE, (payload, context) -> {
            CompanionServer cs = current;
            if (cs != null) cs.onChunk(context.player(), payload.data());
        });
    }

    /** The running server's instance, null when no server runs in this JVM. */
    @Nullable
    public static CompanionServer get()
    {
        return current;
    }

    public MinecraftServer server()
    {
        return this.server;
    }

    public ServerConfig config()
    {
        return this.config;
    }

    public ZoneStore zones()
    {
        return this.zones;
    }

    public StorageService storage()
    {
        return this.storage;
    }

    boolean hasClient(ServerPlayer player)
    {
        return this.clients.contains(player.getUUID());
    }

    @Nullable
    ServerLevel level(String dimension)
    {
        for (ServerLevel level : this.server.getAllLevels())
        {
            if (Dimensions.id(level).equals(dimension)) return level;
        }

        return null;
    }

    // ---------------------------------------------------------------- transport

    public void send(ServerPlayer player, String kind, JsonObject body)
    {
        if (!ServerPlayNetworking.canSend(player, Payloads.ToClient.TYPE))
        {
            return;
        }

        for (byte[] chunk : Wire.encode(kind, body))
        {
            ServerPlayNetworking.send(player, new Payloads.ToClient(chunk));
        }
    }

    private void onChunk(ServerPlayer player, byte[] chunk)
    {
        Wire.Message message;

        try
        {
            message = this.assemblers.computeIfAbsent(player.getUUID(), u -> new Wire.Assembler()).accept(chunk);
        }
        catch (Exception e)
        {
            SurvivaticaMod.LOGGER.warn("Bad message from {}: {}", player.getName().getString(), e.toString());
            this.assemblers.remove(player.getUUID());
            return;
        }

        if (message == null)
        {
            return;
        }

        try
        {
            this.handle(player, message.kind(), message.body());
        }
        catch (Exception e)
        {
            SurvivaticaMod.LOGGER.error("Failed to handle '{}' from {}", message.kind(), player.getName().getString(), e);
            this.notice(player, "survivatica.server.error.internal", true);
        }
    }

    private void onLeave(ServerPlayer player)
    {
        UUID id = player.getUUID();
        this.assemblers.remove(id);
        this.clients.remove(id);
        this.storage.reset(id);
        this.zones.save(id);
        this.zones.forget(id);
    }

    private void notice(ServerPlayer player, String key, boolean error, Object... args)
    {
        JsonObject body = new JsonObject();
        body.addProperty("key", key);
        body.addProperty("error", error);
        body.add("args", ReportJson.writeProblems(List.of(new Problem(key, args))).get(0).getAsJsonObject().get("args"));
        this.send(player, Msg.NOTICE, body);
    }

    private void sendZones(ServerPlayer player)
    {
        this.send(player, Msg.ZONES, ZoneJson.write(this.zones.get(player.getUUID())));
    }

    // ---------------------------------------------------------------- requests

    private void handle(ServerPlayer player, String kind, JsonObject body)
    {
        switch (kind)
        {
            case Msg.HELLO ->
            {
                this.clients.add(player.getUUID());
                this.storage.reset(player.getUUID());
                this.sendZones(player);
                this.storage.scan(player);
            }
            case Msg.SET_ZONE -> this.setZone(player, body);
            case Msg.SET_PLACEMENT ->
            {
                ZoneData data = this.zones.get(player.getUUID());
                data.setPlacementName(body.has("name") ? body.get("name").getAsString() : null);
                this.zones.save(player.getUUID());
            }
            case Msg.DISTRIBUTE -> this.distribute(player, body);
            case Msg.UNDO -> this.undo(player);
            default -> SurvivaticaMod.LOGGER.warn("Unknown message '{}' from {}", kind, player.getName().getString());
        }
    }

    private boolean allowed(ServerPlayer player)
    {
        if (Compat.hasPermission(player, this.config.requiredPermissionLevel))
        {
            return true;
        }

        this.notice(player, "survivatica.server.error.permission", true, this.config.requiredPermissionLevel);
        return false;
    }

    private void setZone(ServerPlayer player, JsonObject body)
    {
        if (!this.allowed(player))
        {
            this.sendZones(player); // undo the client's optimistic change
            return;
        }

        String role = body.get("role").getAsString();
        Zone zone = body.has("zone") ? ZoneJson.readZone(body.get("zone")) : null;
        String problem = zone != null ? this.checkZone(player, zone) : null;

        if (problem != null)
        {
            this.notice(player, problem, true, this.config.maxBoxesPerZone, ZoneBox.MAX_VOLUME, this.config.maxDistance);
            this.sendZones(player);
            return;
        }

        ZoneData data = this.zones.get(player.getUUID());

        switch (role)
        {
            case "storage" -> data.setStorage(zone);
            case "input" -> data.setInput(zone);
            case "output" -> data.setOutput(body.get("region").getAsString(), zone);
            default -> throw new IllegalArgumentException("role " + role);
        }

        if (!this.zones.save(player.getUUID()))
        {
            this.notice(player, "survivatica.server.error.save_failed", true);
        }

        if (role.equals("storage"))
        {
            this.storage.scan(player);
        }
    }

    /** @return a message key if the zone is refused */
    @Nullable
    private String checkZone(ServerPlayer player, Zone zone)
    {
        if (zone.boxes().isEmpty() || zone.boxes().size() > this.config.maxBoxesPerZone)
        {
            return "survivatica.server.error.too_many_boxes";
        }

        for (ZoneBox box : zone.boxes())
        {
            if (box.volume() > ZoneBox.MAX_VOLUME)
            {
                return "survivatica.server.error.box_too_big";
            }
        }

        return this.isNear(player, zone) ? null : "survivatica.server.error.too_far";
    }

    /** Same dimension as the player, every box within maxDistance blocks (horizontally) of them. */
    private boolean isNear(ServerPlayer player, Zone zone)
    {
        if (!zone.dimension().equals(Dimensions.id(player.level())))
        {
            return false;
        }

        double max = this.config.maxDistance;

        for (ZoneBox box : zone.boxes())
        {
            double dx = Math.max(0, Math.max(box.minX() - player.getX(), player.getX() - (box.maxX() + 1)));
            double dz = Math.max(0, Math.max(box.minZ() - player.getZ(), player.getZ() - (box.maxZ() + 1)));

            if (dx * dx + dz * dz > max * max)
            {
                return false;
            }
        }

        return true;
    }

    private void distribute(ServerPlayer player, JsonObject body)
    {
        boolean execute = body.get("execute").getAsBoolean();
        String placement = body.get("placement").getAsString();

        if (!Compat.hasPermission(player, this.config.requiredPermissionLevel))
        {
            this.send(player, Msg.REPORT, ReportJson.write(refused(placement, new Problem("permission", this.config.requiredPermissionLevel))));
            return;
        }

        ZoneData data = this.zones.get(player.getUUID());
        List<RegionRequest> regions = new ArrayList<>();
        JsonArray array = body.getAsJsonArray("regions");

        if (array.size() > MAX_REGIONS)
        {
            this.notice(player, "survivatica.server.error.request_too_large", true);
            return;
        }

        for (JsonElement e : array)
        {
            JsonObject r = e.getAsJsonObject();
            JsonObject demand = r.getAsJsonObject("demand");

            if (demand.size() > MAX_ITEMS_PER_REGION)
            {
                this.notice(player, "survivatica.server.error.request_too_large", true);
                return;
            }

            String name = r.get("name").getAsString();
            regions.add(new RegionRequest(name, ItemIds.read(demand), data.getOutputs().get(name)));
        }

        DistributionRequest request = new DistributionRequest(placement, data.getInput(), regions);
        DistributionReport report = null;

        // The player must stand near every zone used
        if (data.getInput() != null && !this.isNear(player, data.getInput()))
        {
            report = refused(placement, new Problem("too_far", "input", this.config.maxDistance));
        }

        for (RegionRequest region : regions)
        {
            if (report == null && region.output() != null && !this.isNear(player, region.output()))
            {
                report = refused(placement, new Problem("too_far", region.name(), this.config.maxDistance));
            }
        }

        if (report == null)
        {
            long start = System.nanoTime();
            report = DistributionExecutor.run(this.server, request, execute, body.get("fingerprint").getAsInt());
            report = report.withMillis((System.nanoTime() - start) / 1_000_000);

            if (report.executed())
            {
                UndoRecord undo = DistributionExecutor.takeLastUndo();
                if (undo != null) this.undos.put(player.getUUID(), undo);

                SurvivaticaMod.LOGGER.info("{} distributed '{}' ({} regions) in {} ms", player.getName().getString(), placement, regions.size(), report.millis());
            }
        }

        this.send(player, Msg.REPORT, ReportJson.write(report));
    }

    private void undo(ServerPlayer player)
    {
        UndoRecord undo = this.undos.get(player.getUUID());
        String key;
        Object[] args = {};

        if (!Compat.hasPermission(player, this.config.requiredPermissionLevel))
        {
            key = "permission";
            args = new Object[] { this.config.requiredPermissionLevel };
        }
        else if (undo == null)
        {
            key = "nothing";
        }
        else if (!this.isNear(player, undo))
        {
            key = "too_far";
            args = new Object[] { this.config.maxDistance };
        }
        else
        {
            ServerLevel level = this.level(undo.dimension());
            UndoRecord.Result result = level != null ? undo.undo(level) : UndoRecord.Result.NOT_LOADED;
            key = switch (result)
            {
                case DONE -> "done";
                case NOT_LOADED -> "not_loaded";
                case CHANGED -> "changed";
            };

            if (result == UndoRecord.Result.DONE)
            {
                this.undos.remove(player.getUUID());
                this.storage.scan(player);
                SurvivaticaMod.LOGGER.info("{} undid the distribution of '{}' ({} containers)", player.getName().getString(), undo.placementName(), undo.entries().size());
            }
        }

        JsonObject body = new JsonObject();
        body.addProperty("ok", key.equals("done"));
        body.addProperty("key", key);
        body.add("args", ReportJson.writeProblems(List.of(new Problem(key, args))).get(0).getAsJsonObject().get("args"));
        this.send(player, Msg.UNDONE, body);
    }

    /** The player is in the undo's dimension and near every container it touches. */
    private boolean isNear(ServerPlayer player, UndoRecord undo)
    {
        List<ZoneBox> boxes = new ArrayList<>();
        for (UndoRecord.Entry e : undo.entries()) boxes.add(ZoneBox.of(e.pos().getX(), e.pos().getY(), e.pos().getZ(), e.pos().getX(), e.pos().getY(), e.pos().getZ()));
        return boxes.isEmpty() || this.isNear(player, new Zone(undo.dimension(), boxes));
    }

    private static DistributionReport refused(String placement, Problem problem)
    {
        return new DistributionReport(placement, null, List.of(problem), false, 0, Map.of(), 0);
    }
}
