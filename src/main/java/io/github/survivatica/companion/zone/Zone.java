package io.github.survivatica.companion.zone;

import java.util.List;

/**
 * A set of boxes in one dimension. A container counts as part of the zone when its position is inside any box.
 *
 * @param dimension dimension id, e.g. {@code minecraft:overworld}
 */
public record Zone(String dimension, List<ZoneBox> boxes)
{
    public Zone
    {
        boxes = List.copyOf(boxes);
    }

    public boolean contains(String dimension, int x, int y, int z)
    {
        if (!this.dimension.equals(dimension))
        {
            return false;
        }

        for (ZoneBox box : this.boxes)
        {
            if (box.contains(x, y, z))
            {
                return true;
            }
        }

        return false;
    }

    public long volume()
    {
        return this.boxes.stream().mapToLong(ZoneBox::volume).sum();
    }
}
