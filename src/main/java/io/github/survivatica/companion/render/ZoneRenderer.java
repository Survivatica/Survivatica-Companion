package io.github.survivatica.companion.render;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.interfaces.IRenderer;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.StringUtils;

import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.distribution.DistributionController;
import io.github.survivatica.companion.util.Dimensions;
import io.github.survivatica.companion.zone.Zone;
import io.github.survivatica.companion.zone.ZoneBox;
import io.github.survivatica.companion.zone.ZoneData;
import io.github.survivatica.companion.zone.ZoneManager;

/**
 * Draws the zones of the current world: outlines colored by role, and a label above each box
 * (storage, input, or the region name; the current region is highlighted, an output found too small
 * by the last preview is drawn in the warning color).
 */
public class ZoneRenderer implements IRenderer
{
    @Override
    public void onRenderWorldLast(Matrix4f posMatrix, Matrix4f projMatrix)
    {
        Minecraft mc = Minecraft.getInstance();
        ZoneData data = ZoneManager.getInstance().getData();

        if (!Configs.Rendering.RENDER_ZONES.getBooleanValue() || data == null || mc.level == null || mc.getCameraEntity() == null)
        {
            return;
        }

        String dimension = Dimensions.id(mc.level);
        Entity camera = mc.getCameraEntity();
        boolean labels = Configs.Rendering.RENDER_LABELS.getBooleanValue();

        if (Configs.Rendering.RENDER_STORAGE.getBooleanValue())
        {
            draw(data.getStorage(), dimension, camera, Configs.Colors.STORAGE, labels ? StringUtils.translate("survivatica.render.label.storage") : null);
        }

        if (Configs.Rendering.RENDER_INPUT.getBooleanValue())
        {
            draw(data.getInput(), dimension, camera, Configs.Colors.INPUT, labels ? StringUtils.translate("survivatica.render.label.input") : null);
        }

        if (Configs.Rendering.RENDER_OUTPUTS.getBooleanValue())
        {
            String current = ZoneManager.getInstance().getCurrentRegion();
            Set<String> tooSmall = DistributionController.INSTANCE.getRegionsWithTooSmallOutput();

            for (Map.Entry<String, Zone> e : data.getOutputs().entrySet())
            {
                String region = e.getKey();
                ConfigColor color = tooSmall.contains(region) ? Configs.Colors.OUTPUT_TOO_SMALL
                                  : region.equals(current) ? Configs.Colors.CURRENT_REGION
                                  : Configs.Colors.OUTPUT;
                String label = !labels ? null : region.equals(current) ? "> " + region + " <" : region;
                draw(e.getValue(), dimension, camera, color, label);
            }
        }
    }

    private static void draw(Zone zone, String dimension, Entity camera, ConfigColor color, String label)
    {
        if (zone == null || !zone.dimension().equals(dimension))
        {
            return;
        }

        double maxDistance = Configs.Rendering.RENDER_DISTANCE.getIntegerValue();
        float lineWidth = (float) Configs.Rendering.LINE_WIDTH.getDoubleValue();

        for (ZoneBox box : zone.boxes())
        {
            double cx = (box.minX() + box.maxX() + 1) / 2.0;
            double cz = (box.minZ() + box.maxZ() + 1) / 2.0;

            if (Math.abs(camera.getX() - cx) > maxDistance || Math.abs(camera.getZ() - cz) > maxDistance)
            {
                continue;
            }

            RenderCompat.areaOutline(new BlockPos(box.minX(), box.minY(), box.minZ()),
                                     new BlockPos(box.maxX(), box.maxY(), box.maxZ()),
                                     lineWidth, color.getColor());

            if (label != null)
            {
                RenderUtils.drawTextPlate(List.of(label), cx, box.maxY() + 1.6, cz, (float) Configs.Rendering.LABEL_SCALE.getDoubleValue());
            }
        }
    }
}
