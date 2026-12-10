package io.github.survivatica.companion.render;

import java.lang.reflect.Method;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import fi.dy.masa.malilib.render.RenderUtils;

import io.github.survivatica.companion.SurvivaticaCompanion;

/**
 * MaLiLib's {@code RenderUtils.renderAreaOutline} takes a trailing {@code Minecraft} argument up to 1.21.4 and
 * not from 1.21.5 on; the overload is picked once at runtime so one source builds for every version.
 */
public final class RenderCompat
{
    private static final Method AREA_OUTLINE;
    private static final boolean WITH_MINECRAFT;

    static
    {
        Method six = null;
        Method withMc = null;

        for (Method m : RenderUtils.class.getMethods())
        {
            if (!m.getName().equals("renderAreaOutline"))
            {
                continue;
            }

            Class<?>[] p = m.getParameterTypes();

            if (p.length == 6 && p[0] == BlockPos.class && p[2] == float.class)
            {
                six = m;
            }
            else if (p.length == 7 && p[0] == BlockPos.class && p[6] == Minecraft.class)
            {
                withMc = m;
            }
        }

        AREA_OUTLINE = six != null ? six : withMc;
        WITH_MINECRAFT = six == null && withMc != null;

        if (AREA_OUTLINE == null)
        {
            SurvivaticaCompanion.LOGGER.error("MaLiLib RenderUtils.renderAreaOutline not found: zones will not be drawn");
        }
    }

    private static boolean failed;

    private RenderCompat()
    {
    }

    /** Outline of the block box between two corners (inclusive). {@code color} is a MaLiLib Color4f. */
    public static void areaOutline(BlockPos pos1, BlockPos pos2, float lineWidth, Object color)
    {
        if (AREA_OUTLINE == null || failed)
        {
            return;
        }

        try
        {
            if (WITH_MINECRAFT)
            {
                AREA_OUTLINE.invoke(null, pos1, pos2, lineWidth, color, color, color, Minecraft.getInstance());
            }
            else
            {
                AREA_OUTLINE.invoke(null, pos1, pos2, lineWidth, color, color, color);
            }
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            failed = true; // log once, then stop trying every frame
            SurvivaticaCompanion.LOGGER.error("Drawing zone outlines failed, disabling it", e);
        }
    }
}
