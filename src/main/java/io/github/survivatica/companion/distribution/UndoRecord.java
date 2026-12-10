package io.github.survivatica.companion.distribution;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * What a distribution changed: for every container it wrote, the contents before and after. Undoing writes
 * "before" back, only if every container still holds exactly "after" (otherwise items would be created or lost).
 */
public record UndoRecord(String dimension, String placementName, long time, List<Entry> entries)
{
    public record Entry(BlockPos pos, ItemStack[] before, ItemStack[] after) {}

    public enum Result { DONE, NOT_LOADED, CHANGED }

    /** Server thread. Checks everything first, then writes: all containers or none. */
    public Result undo(ServerLevel level)
    {
        Container[] containers = new Container[this.entries.size()];

        for (int i = 0; i < this.entries.size(); i++)
        {
            Entry e = this.entries.get(i);

            if (level.getChunkSource().getChunkNow(e.pos().getX() >> 4, e.pos().getZ() >> 4) == null)
            {
                return Result.NOT_LOADED;
            }

            if (!(level.getBlockEntity(e.pos()) instanceof Container c) || c.getContainerSize() != e.after().length)
            {
                return Result.CHANGED;
            }

            for (int slot = 0; slot < e.after().length; slot++)
            {
                if (!ItemStack.matches(c.getItem(slot), e.after()[slot]))
                {
                    return Result.CHANGED;
                }
            }

            containers[i] = c;
        }

        for (int i = 0; i < containers.length; i++)
        {
            ItemStack[] before = this.entries.get(i).before();

            for (int slot = 0; slot < before.length; slot++)
            {
                containers[i].setItem(slot, before[slot].copy());
            }

            ((BlockEntity) containers[i]).setChanged();
        }

        return Result.DONE;
    }
}
