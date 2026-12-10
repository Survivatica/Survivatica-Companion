package io.github.survivatica.companion.client;

import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

import io.github.survivatica.companion.SurvivaticaMod;
import io.github.survivatica.companion.distribution.DistributionController;
import io.github.survivatica.companion.distribution.ReportJson;
import io.github.survivatica.companion.net.Msg;
import io.github.survivatica.companion.net.Payloads;
import io.github.survivatica.companion.net.Wire;
import io.github.survivatica.companion.storage.StorageTotals;
import io.github.survivatica.companion.util.ItemIds;
import io.github.survivatica.companion.zone.ZoneJson;
import io.github.survivatica.companion.zone.ZoneManager;

/** Client end of the connection with the server side of the mod (integrated or dedicated server). */
public final class ClientNet
{
    private static final Wire.Assembler ASSEMBLER = new Wire.Assembler();

    private ClientNet()
    {
    }

    static void init()
    {
        ClientPlayNetworking.registerGlobalReceiver(Payloads.ToClient.TYPE, (payload, context) -> onChunk(payload.data()));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            ASSEMBLER.reset();

            if (available())
            {
                send(Msg.HELLO, new JsonObject());
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ASSEMBLER.reset());
    }

    /** True when the server we are on has the mod. */
    public static boolean available()
    {
        return Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(Payloads.ToServer.TYPE);
    }

    public static void send(String kind, JsonObject body)
    {
        if (!available())
        {
            return;
        }

        List<byte[]> chunks = Wire.encode(kind, body);

        for (byte[] chunk : chunks)
        {
            ClientPlayNetworking.send(new Payloads.ToServer(chunk));
        }
    }

    private static void onChunk(byte[] chunk)
    {
        Wire.Message message;

        try
        {
            message = ASSEMBLER.accept(chunk);
        }
        catch (Exception e)
        {
            SurvivaticaMod.LOGGER.warn("Bad message from the server: {}", e.toString());
            ASSEMBLER.reset();
            return;
        }

        if (message == null)
        {
            return;
        }

        try
        {
            handle(message.kind(), message.body());
        }
        catch (Exception e)
        {
            SurvivaticaMod.LOGGER.error("Failed to handle '{}' from the server", message.kind(), e);
        }
    }

    private static void handle(String kind, JsonObject body)
    {
        switch (kind)
        {
            case Msg.ZONES -> ZoneManager.getInstance().onSynced(ZoneJson.read(body));
            case Msg.STORAGE ->
            {
                Object2IntOpenHashMap<Item> totals = new Object2IntOpenHashMap<>();

                for (var e : body.getAsJsonObject("items").entrySet())
                {
                    Item item = ItemIds.item(e.getKey());
                    if (item != null) totals.addTo(item, e.getValue().getAsInt());
                }

                StorageTotals.set(totals);
            }
            case Msg.REPORT -> DistributionController.INSTANCE.onReport(ReportJson.read(body));
            case Msg.UNDONE ->
            {
                List<Object> args = new java.util.ArrayList<>();
                for (JsonElement arg : body.getAsJsonArray("args")) args.add(arg.getAsJsonPrimitive().isNumber() ? arg.getAsLong() : arg.getAsString());
                DistributionController.INSTANCE.onUndone(body.get("ok").getAsBoolean(), body.get("key").getAsString(), args.toArray());
            }
            case Msg.NOTICE ->
            {
                List<Object> args = new java.util.ArrayList<>();
                for (JsonElement arg : body.getAsJsonArray("args")) args.add(arg.getAsJsonPrimitive().isNumber() ? arg.getAsLong() : arg.getAsString());
                Notify.show(body.get("error").getAsBoolean() ? Notify.Kind.ERROR : Notify.Kind.INFO, body.get("key").getAsString(), args.toArray());
            }
            default -> SurvivaticaMod.LOGGER.warn("Unknown message '{}' from the server", kind);
        }
    }
}
