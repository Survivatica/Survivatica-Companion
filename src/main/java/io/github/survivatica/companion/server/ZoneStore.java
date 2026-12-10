package io.github.survivatica.companion.server;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import io.github.survivatica.companion.SurvivaticaMod;
import io.github.survivatica.companion.zone.ZoneData;
import io.github.survivatica.companion.zone.ZoneJson;

/**
 * Zones of each player, saved in {@code <world>/survivatica/players/<uuid>.json}. Each player has their own zones,
 * so players of a server do not overwrite each other's.
 * <p>
 * Worlds made with 0.1 have a single {@code <world>/survivatica/zones.json}: in singleplayer it becomes the zones
 * of the first player to join (the owner).
 */
public final class ZoneStore
{
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final MinecraftServer server;
    private final Path dir;
    private final Map<UUID, ZoneData> cache = new HashMap<>();

    public ZoneStore(MinecraftServer server)
    {
        this.server = server;
        this.dir = server.getWorldPath(LevelResource.ROOT).resolve("survivatica").normalize();
    }

    public Path file(UUID player)
    {
        return this.dir.resolve("players").resolve(player + ".json");
    }

    public ZoneData get(UUID player)
    {
        return this.cache.computeIfAbsent(player, this::load);
    }

    public void forget(UUID player)
    {
        this.cache.remove(player);
    }

    private ZoneData load(UUID player)
    {
        Path file = this.file(player);
        Path legacy = this.dir.resolve("zones.json");

        if (!Files.exists(file) && Files.isReadable(legacy) && !this.server.isDedicatedServer())
        {
            ZoneData data = read(legacy);
            this.write(player, data);

            try
            {
                Files.move(legacy, legacy.resolveSibling("zones.json.migrated"), StandardCopyOption.REPLACE_EXISTING);
            }
            catch (IOException e)
            {
                SurvivaticaMod.LOGGER.warn("Could not rename the old zones file '{}'", legacy, e);
            }

            SurvivaticaMod.LOGGER.info("Zones of this world moved to '{}'", file);
            return data;
        }

        return read(file);
    }

    private static ZoneData read(Path file)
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
            SurvivaticaMod.LOGGER.error("Failed to read zones from '{}', starting empty", file, e);
            return new ZoneData();
        }
    }

    /** @return false if the file could not be written */
    public boolean save(UUID player)
    {
        ZoneData data = this.cache.get(player);
        return data == null || this.write(player, data);
    }

    private boolean write(UUID player, ZoneData data)
    {
        Path file = this.file(player);

        try
        {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");

            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8))
            {
                GSON.toJson(ZoneJson.write(data), JsonObject.class, writer);
            }

            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        }
        catch (IOException e)
        {
            SurvivaticaMod.LOGGER.error("Failed to save zones to '{}'", file, e);
            return false;
        }
    }
}
