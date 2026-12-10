package io.github.survivatica.companion.gui;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import it.unimi.dsi.fastutil.objects.Object2IntMap;

import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.config.Hotkeys;
import io.github.survivatica.companion.distribution.DistributionController;
import io.github.survivatica.companion.storage.StorageTotals;
import io.github.survivatica.companion.zone.Zone;
import io.github.survivatica.companion.zone.ZoneData;
import io.github.survivatica.companion.zone.ZoneManager;

/**
 * The zones of the player: storage and input cards, then every sub-region of the selected placement with its
 * output (target it for the next K+O, or clear it).
 */
public class ZonesScreen extends Screen
{
    private static final String K = "survivatica.gui.zones.";
    private static final int ROW = 24;

    private int page;
    private int pages = 1;
    private int rowsPerPage = 1;

    public ZonesScreen()
    {
        super(Component.translatable(K + "title"));
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    private int panelWidth()
    {
        return Math.min(420, this.width - 24);
    }

    private int left()
    {
        return (this.width - this.panelWidth()) / 2;
    }

    private int listTop()
    {
        return 10 + 30 + 6 + 44 + 6 + 22;
    }

    @Override
    protected void init()
    {
        ZoneManager zones = ZoneManager.getInstance();
        ZoneData data = zones.getData();
        List<String> regions = zones.listRegions();
        this.rowsPerPage = Math.max(1, (this.height - 34 - this.listTop()) / ROW);
        this.pages = Math.max(1, (regions.size() + this.rowsPerPage - 1) / this.rowsPerPage);
        this.page = Math.min(this.page, this.pages - 1);

        int x = this.left();
        int w = this.panelWidth();
        int top = this.listTop();
        int from = this.page * this.rowsPerPage;

        for (int i = from; i < Math.min(regions.size(), from + this.rowsPerPage); i++)
        {
            String region = regions.get(i);
            int y = top + (i - from) * ROW;
            boolean assigned = data != null && data.getOutputs().containsKey(region);
            boolean current = region.equals(zones.getCurrentRegion());

            Button target = Button.builder(Component.translatable(K + "target"), b -> { zones.setCurrentRegion(region); this.rebuildWidgets(); })
                    .bounds(x + w - 112, y + 1, 54, 18).build();
            target.active = !current;
            this.addRenderableWidget(target);

            Button clear = Button.builder(Component.translatable(K + "clear"), b -> { zones.clearOutput(region); this.rebuildWidgets(); })
                    .bounds(x + w - 56, y + 1, 52, 18).build();
            clear.active = assigned;
            this.addRenderableWidget(clear);
        }

        int y = this.height - 28;
        Button prev = Button.builder(Component.literal("◀"), b -> { this.page--; this.rebuildWidgets(); }).bounds(x, y, 20, 20).build();
        Button next = Button.builder(Component.literal("▶"), b -> { this.page++; this.rebuildWidgets(); }).bounds(x + 74, y, 20, 20).build();
        prev.active = this.page > 0;
        next.active = this.page < this.pages - 1;
        this.addRenderableWidget(prev);
        this.addRenderableWidget(next);

        int bw = 100;
        this.addRenderableWidget(Button.builder(Component.translatable(K + "close"), b -> this.onClose()).bounds(x + w - bw, y, bw, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable(K + "settings"), b -> GuiBase.openGui(new GuiConfigs()))
                .bounds(x + w - 2 * bw - 4, y, bw, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable(K + "preview"), b -> DistributionController.INSTANCE.preview())
                .bounds(x + w - 3 * bw - 8, y, bw, 20).build());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY)
    {
        int newPage = Math.max(0, Math.min(this.pages - 1, this.page + (scrollY < 0 ? 1 : -1)));

        if (newPage != this.page)
        {
            this.page = newPage;
            this.rebuildWidgets();
        }

        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick)
    {
        super.render(g, mouseX, mouseY, partialTick);

        ZoneManager zones = ZoneManager.getInstance();
        ZoneData data = zones.getData();
        int x = this.left();
        int w = this.panelWidth();
        int y = 10;

        Ui.panel(g, x, y, w, 30, Ui.PANEL);
        g.drawString(this.font, this.title, x + 10, y + 7, Ui.TEXT, true);
        String placement = data != null && data.getPlacementName() != null ? data.getPlacementName() : "";
        g.drawString(this.font, placement, x + 10, y + 18, Ui.MUTED, false);

        if (data == null)
        {
            g.drawCenteredString(this.font, Component.translatable("survivatica.message.error.not_synced"), this.width / 2, y + 60, Ui.MUTED);
            return;
        }

        y += 36;

        // Storage and input cards
        int cw = (w - 6) / 2;
        Object2IntMap<Item> totals = StorageTotals.get();
        long items = 0;
        for (int n : totals.values()) items += n;
        this.zoneCard(g, x, y, cw, K + "storage", data.getStorage(), Configs.Colors.STORAGE, Hotkeys.SET_STORAGE_ZONE,
                data.getStorage() != null ? Component.translatable(K + "storage_items", String.format("%,d", items), totals.size()) : null);
        this.zoneCard(g, x + cw + 6, y, cw, K + "input", data.getInput(), Configs.Colors.INPUT, Hotkeys.SET_INPUT_ZONE, null);
        y += 44 + 6;

        // Outputs progress
        List<String> regions = zones.listRegions();
        int assigned = 0;
        for (String r : regions) if (data.getOutputs().containsKey(r)) assigned++;
        Component progress = Component.translatable(K + "outputs", assigned, regions.size(), Hotkeys.ASSIGN_OUTPUT_ZONE.getKeybind().getKeysDisplayString());
        g.drawString(this.font, progress, x + 2, y + 2, Ui.TEXT, false);
        Ui.bar(g, x + 2, y + 13, w - 4, 4, regions.isEmpty() ? 0 : (double) assigned / regions.size(),
                assigned == regions.size() && !regions.isEmpty() ? Ui.GREEN : Ui.opaque(Configs.Colors.OUTPUT.getIntegerValue()));

        if (regions.isEmpty())
        {
            g.drawCenteredString(this.font, Component.translatable("survivatica.message.error.no_placement"), this.width / 2, this.listTop() + 10, Ui.MUTED);
        }

        // Region rows
        int top = this.listTop();
        int from = this.page * this.rowsPerPage;

        for (int i = from; i < Math.min(regions.size(), from + this.rowsPerPage); i++)
        {
            String region = regions.get(i);
            int ry = top + (i - from) * ROW;
            Zone out = data.getOutputs().get(region);
            boolean current = region.equals(zones.getCurrentRegion());
            boolean tooSmall = DistributionController.INSTANCE.getRegionsWithTooSmallOutput().contains(region);
            int color = rowColor(data, region);

            g.drawString(this.font, (i + 1) + ".", x + 9, ry + 6, Ui.MUTED, false);
            g.drawString(this.font, region, x + 30, ry + 6, current ? Ui.TEXT : 0xFFD8DEE6, current);

            Component state = tooSmall ? Component.translatable(K + "row.too_small")
                            : out != null ? Component.translatable(K + "row.assigned", out.boxes().size(), out.volume())
                            : Component.translatable(K + "row.unassigned");
            int stateColor = tooSmall ? Ui.RED : out != null ? Ui.MUTED : Ui.ORANGE;
            g.drawString(this.font, state, x + 40 + Math.max(90, this.font.width(region)), ry + 6, stateColor, false);

            if (current)
            {
                Ui.chip(g, this.font, Component.translatable(K + "row.current"), x + w - 118, ry + 4, color);
            }
        }

        g.drawCenteredString(this.font, (this.page + 1) + " / " + this.pages, x + 47, this.height - 22, Ui.MUTED);
    }

    /** Row cards go under the buttons. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick)
    {
        super.renderBackground(g, mouseX, mouseY, partialTick);

        ZoneManager zones = ZoneManager.getInstance();
        ZoneData data = zones.getData();

        if (data == null)
        {
            return;
        }

        List<String> regions = zones.listRegions();
        int from = this.page * this.rowsPerPage;

        for (int i = from; i < Math.min(regions.size(), from + this.rowsPerPage); i++)
        {
            Ui.card(g, this.left(), this.listTop() + (i - from) * ROW, this.panelWidth(), ROW - 3, rowColor(data, regions.get(i)));
        }
    }

    private static int rowColor(ZoneData data, String region)
    {
        boolean current = region.equals(ZoneManager.getInstance().getCurrentRegion());
        boolean tooSmall = DistributionController.INSTANCE.getRegionsWithTooSmallOutput().contains(region);
        return tooSmall ? Ui.opaque(Configs.Colors.OUTPUT_TOO_SMALL.getIntegerValue())
             : current ? Ui.opaque(Configs.Colors.CURRENT_REGION.getIntegerValue())
             : data.getOutputs().containsKey(region) ? Ui.opaque(Configs.Colors.OUTPUT.getIntegerValue())
             : Ui.TRACK;
    }

    private void zoneCard(GuiGraphics g, int x, int y, int w, String titleKey, Zone zone, ConfigColor color, IHotkey hotkey, Component extra)
    {
        int accent = Ui.opaque(color.getIntegerValue());
        Ui.card(g, x, y, w, 44, zone != null ? accent : Ui.TRACK);
        g.drawString(this.font, Component.translatable(titleKey), x + 10, y + 6, Ui.TEXT, true);

        if (zone != null)
        {
            Ui.dot(g, x + w - 14, y + 7, accent);
            g.drawString(this.font, Component.translatable(K + "boxes", zone.boxes().size(), String.format("%,d", zone.volume())), x + 10, y + 18, Ui.MUTED, false);
            if (extra != null) g.drawString(this.font, extra, x + 10, y + 29, Ui.MUTED, false);
        }
        else
        {
            g.drawString(this.font, Component.translatable(K + "undefined", hotkey.getKeybind().getKeysDisplayString()), x + 10, y + 18, Ui.ORANGE, false);
        }
    }
}
