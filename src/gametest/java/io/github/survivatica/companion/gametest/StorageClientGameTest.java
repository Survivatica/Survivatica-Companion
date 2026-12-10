package io.github.survivatica.companion.gametest;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;

import fi.dy.masa.litematica.materials.MaterialListEntry;
import fi.dy.masa.litematica.materials.MaterialListUtils;
import fi.dy.masa.litematica.selection.Box;

import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.server.CompanionServer;
import io.github.survivatica.companion.storage.StorageTotals;
import io.github.survivatica.companion.zone.ZoneManager;

import static io.github.survivatica.companion.gametest.TestUtil.*;

/**
 * Storage zone counting: chests, a double chest, a barrel, a placed shulker box and a shulker box item inside
 * a chest are counted; a chest outside the zone is not; Litematica's "available" becomes inventory + zone.
 */
public class StorageClientGameTest implements FabricClientGameTest
{
    @Override
    public void runTest(ClientGameTestContext context)
    {
        try (TestSingleplayerContext world = context.worldBuilder().create())
        {
            world.getClientWorld().waitForChunksRender();
            waitForZones(context);

            // Away from spawn: spawn chunks stay loaded forever on some versions, and the test unloads the storage
            world.getServer().runCommand("tp @a ~320 ~ ~320");
            context.waitTicks(20);
            world.getClientWorld().waitForChunksRender();

            // Build the storage next to the player
            BlockPos base = world.getServer().computeOnServer(server -> {
                ServerLevel level = server.overworld();
                BlockPos b = server.getPlayerList().getPlayers().get(0).blockPosition().offset(3, 0, 3);

                BlockPos chest = b;
                level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
                container(level, chest).setItem(0, new ItemStack(Items.STONE, 64));

                ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
                shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(
                        new ItemStack(Items.STONE, 64), new ItemStack(Items.STONE, 64), new ItemStack(Items.GLASS, 5))));
                container(level, chest).setItem(1, shulker);
                container(level, chest).setItem(2, new ItemStack(Items.SHULKER_BOX)); // empty box: counts as one item

                // Double chest (two block entities, each counted once)
                BlockPos left = b.offset(0, 0, 2);
                BlockPos right = left.east();
                level.setBlockAndUpdate(left, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT));
                level.setBlockAndUpdate(right, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT));
                container(level, left).setItem(0, new ItemStack(Items.STONE, 32));
                container(level, right).setItem(26, new ItemStack(Items.OAK_PLANKS, 10));

                BlockPos barrel = b.offset(2, 0, 0);
                level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
                container(level, barrel).setItem(0, new ItemStack(Items.BRICKS, 3));

                BlockPos placedShulker = b.offset(2, 1, 0);
                level.setBlockAndUpdate(placedShulker, Blocks.SHULKER_BOX.defaultBlockState());
                container(level, placedShulker).setItem(0, new ItemStack(Items.GLASS, 7));

                // Outside the zone: must not count
                BlockPos outside = b.offset(6, 0, 0);
                level.setBlockAndUpdate(outside, Blocks.CHEST.defaultBlockState());
                container(level, outside).setItem(0, new ItemStack(Items.STONE, 64));

                return b;
            });

            // Storage zone = a box around everything but the outside chest
            context.runOnClient(mc -> {
                select(new Box(base.offset(-1, -1, -1), base.offset(3, 2, 3), "storage"));
                ZoneManager.getInstance().setStorageFromSelection();
            });
            roundTrip(context);
            scan(context, world);

            checkCount(Items.STONE, 64 + 128 + 32, "stone in zone");
            checkCount(Items.GLASS, 5 + 7, "glass in zone");
            checkCount(Items.OAK_PLANKS, 10, "planks in double chest");
            checkCount(Items.BRICKS, 3, "bricks in barrel");
            checkCount(Items.SHULKER_BOX, 1, "empty shulker box item");

            // Litematica's available = inventory + zone
            world.getServer().runCommand("give @a minecraft:stone 5");
            context.waitTicks(5);
            checkEquals(5 + 224, available(context, Items.STONE), "available stone (inventory + zone)");

            context.runOnClient(mc -> Configs.Generic.COUNT_STORAGE_ZONE.setBooleanValue(false));
            checkEquals(5, available(context, Items.STONE), "available stone with zone counting off");
            context.runOnClient(mc -> Configs.Generic.COUNT_STORAGE_ZONE.setBooleanValue(true));

            // Taking items out lowers the count after the next scan
            world.getServer().runOnServer(server -> container(server.overworld(), base).setItem(0, ItemStack.EMPTY));
            scan(context, world);
            checkCount(Items.STONE, 128 + 32, "stone after emptying a slot");
            checkEquals(5 + 160, available(context, Items.STONE), "available stone after emptying a slot");

            // Far away, the storage chunk unloads: its last known content still counts
            world.getServer().runCommand("tp @a ~4000 ~ ~4000");
            int waited = 0;

            while (world.getServer().computeOnServer(server -> server.overworld().getChunkSource().getChunkNow(base.getX() >> 4, base.getZ() >> 4) != null))
            {
                check(++waited < 60, "storage chunk never unloaded");
                context.waitTicks(20);
            }

            scan(context, world);
            checkCount(Items.STONE, 160, "stone while the chunk is unloaded (cached)");

            // Fresh start (as after a restart): the unloaded chunk is read from the save once
            world.getServer().runOnServer(server -> CompanionServer.get().storage().reset(server.getPlayerList().getPlayers().get(0).getUUID()));
            scan(context, world);
            checkCount(Items.STONE, 160, "stone after reset, chunk read from the save");
            checkCount(Items.OAK_PLANKS, 10, "planks after reset, chunk read from the save");
        }

        context.runOnClient(mc -> check(StorageTotals.get().isEmpty(), "storage totals cleared when leaving the world"));
    }

    private static Container container(ServerLevel level, BlockPos pos)
    {
        return (Container) level.getBlockEntity(pos);
    }

    /** One scan on the server, then the totals travel to the client. */
    private static void scan(ClientGameTestContext context, TestSingleplayerContext world)
    {
        world.getServer().runOnServer(server -> CompanionServer.get().storage().scan(server.getPlayerList().getPlayers().get(0)));
        roundTrip(context);
    }

    private static void checkCount(Item item, int expected, String what)
    {
        checkEquals(expected, StorageTotals.get().getInt(item), what);
    }

    private static int available(ClientGameTestContext context, Item item)
    {
        return context.computeOnClient(mc -> {
            MaterialListEntry entry = new MaterialListEntry(new ItemStack(item), 1000, 1000, 0, 0);
            MaterialListUtils.updateAvailableCounts(List.of(entry), mc.player);
            return entry.getCountAvailable();
        });
    }
}
