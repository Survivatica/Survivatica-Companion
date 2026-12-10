package io.github.survivatica.companion.zone;

/**
 * An axis-aligned block box, corners inclusive. Pure data (no Minecraft types) so it can be unit tested.
 */
public record ZoneBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ)
{
    /** Largest box accepted, in blocks: a storage zone is a few rooms, not a chunk column. */
    public static final long MAX_VOLUME = 1_000_000L;

    public ZoneBox
    {
        if (minX > maxX || minY > maxY || minZ > maxZ)
        {
            throw new IllegalArgumentException("min corner must not exceed max corner");
        }
    }

    /** Box spanning two corners given in any order. */
    public static ZoneBox of(int x1, int y1, int z1, int x2, int y2, int z2)
    {
        return new ZoneBox(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                           Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2));
    }

    public long volume()
    {
        return (long) (this.maxX - this.minX + 1) * (this.maxY - this.minY + 1) * (this.maxZ - this.minZ + 1);
    }

    public boolean contains(int x, int y, int z)
    {
        return x >= this.minX && x <= this.maxX
            && y >= this.minY && y <= this.maxY
            && z >= this.minZ && z <= this.maxZ;
    }

    public int[] toArray()
    {
        return new int[] { this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ };
    }

    @Override
    public String toString()
    {
        return "[" + this.minX + " " + this.minY + " " + this.minZ + " -> " + this.maxX + " " + this.maxY + " " + this.maxZ + "]";
    }
}
