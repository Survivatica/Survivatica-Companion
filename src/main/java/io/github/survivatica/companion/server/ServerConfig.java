package io.github.survivatica.companion.server;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;

import io.github.survivatica.companion.SurvivaticaMod;

/**
 * Server options, in {@code config/survivatica-server.json} of the server (in singleplayer: of the game).
 * Written with the defaults on first start.
 */
public final class ServerConfig
{
    /** Permission level needed to set zones and distribute (0 = everyone, 2 = operators). */
    public int requiredPermissionLevel = 0;
    /** A zone must be within this many blocks of the player who sets or uses it (and in the same dimension). */
    public int maxDistance = 512;
    /** Ticks between two scans of the storage zones (20 = 1 second). */
    public int storageScanInterval = 20;
    /** Above this many chunks, the unloaded chunks of a storage zone are not read from the save. */
    public int maxForceLoadedChunks = 64;
    /** Boxes per zone. */
    public int maxBoxesPerZone = 64;
    public boolean debugLogging = false;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static ServerConfig load()
    {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("survivatica-server.json");
        ServerConfig config = new ServerConfig();

        if (Files.isReadable(file))
        {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8))
            {
                ServerConfig read = GSON.fromJson(reader, ServerConfig.class);
                if (read != null) config = read;
            }
            catch (Exception e)
            {
                SurvivaticaMod.LOGGER.error("Bad server config '{}', using the defaults", file, e);
            }
        }

        config.clamp();

        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8))
        {
            GSON.toJson(config, writer); // adds options introduced by newer versions
        }
        catch (Exception e)
        {
            SurvivaticaMod.LOGGER.warn("Could not write the server config '{}'", file, e);
        }

        return config;
    }

    private void clamp()
    {
        this.requiredPermissionLevel = Math.max(0, Math.min(4, this.requiredPermissionLevel));
        this.maxDistance = Math.max(16, this.maxDistance);
        this.storageScanInterval = Math.max(5, Math.min(1200, this.storageScanInterval));
        this.maxForceLoadedChunks = Math.max(0, Math.min(1024, this.maxForceLoadedChunks));
        this.maxBoxesPerZone = Math.max(1, Math.min(1024, this.maxBoxesPerZone));
    }
}
