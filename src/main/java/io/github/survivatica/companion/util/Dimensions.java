package io.github.survivatica.companion.util;

import net.minecraft.world.level.Level;

/**
 * Dimension id ("minecraft:overworld") without naming ResourceLocation/Identifier, whose name and accessor
 * changed in 1.21.11; ResourceKey's toString ("ResourceKey[minecraft:dimension / minecraft:overworld]") did not.
 */
public final class Dimensions
{
    private Dimensions()
    {
    }

    public static String id(Level level)
    {
        String text = level.dimension().toString();
        int slash = text.lastIndexOf(" / ");
        int end = text.lastIndexOf(']');
        return slash >= 0 && end > slash ? text.substring(slash + 3, end) : text;
    }
}
