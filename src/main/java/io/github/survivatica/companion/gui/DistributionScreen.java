package io.github.survivatica.companion.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import io.github.survivatica.companion.config.Configs;
import io.github.survivatica.companion.distribution.DistributionController;
import io.github.survivatica.companion.distribution.DistributionPlanner.Plan;
import io.github.survivatica.companion.distribution.DistributionPlanner.Problem;
import io.github.survivatica.companion.distribution.DistributionPlanner.RegionPlan;
import io.github.survivatica.companion.distribution.DistributionReport;

/**
 * The distribution plan, at a glance: totals in tiles, then one card per region (status color, progress,
 * boxes, and the items it lacks), the problems, and the buttons to refresh or run it.
 */
public class DistributionScreen extends Screen
{
    private static final String K = "survivatica.gui.distribution.";
    private static final int ROW = 34;

    private int page;
    private int pages = 1;
    private int rowsPerPage = 1;

    public DistributionScreen()
    {
        super(Component.translatable(K + "title"));
    }

    /** Rebuilds the open distribution screen, if any. @return true if one is open */
    public static boolean refreshIfOpen()
    {
        if (Minecraft.getInstance().screen instanceof DistributionScreen screen)
        {
            screen.rebuildWidgets();
            return true;
        }

        return false;
    }

    @Override
    public boolean isPauseScreen()
    {
        return false; // the integrated server must keep running to answer
    }

    private int panelWidth()
    {
        return Math.min(460, this.width - 24);
    }

    private int left()
    {
        return (this.width - this.panelWidth()) / 2;
    }

    private int listTop()
    {
        return 10 + 30 + 6 + 38 + 6 + this.problemsHeight();
    }

    private int listBottom()
    {
        return this.height - 34 - (this.others().isEmpty() ? 0 : 24);
    }

    @Override
    protected void init()
    {
        DistributionController c = DistributionController.INSTANCE;
        Plan<Item> plan = this.plan();
        int regions = plan != null ? plan.regions().size() : 0;
        this.rowsPerPage = Math.max(1, (this.listBottom() - this.listTop()) / ROW);
        this.pages = Math.max(1, (regions + this.rowsPerPage - 1) / this.rowsPerPage);
        this.page = Math.min(this.page, this.pages - 1);

        int x = this.left();
        int w = this.panelWidth();
        int y = this.height - 28;

        Button prev = Button.builder(Component.literal("◀"), b -> { this.page--; this.rebuildWidgets(); }).bounds(x, y, 20, 20).build();
        Button next = Button.builder(Component.literal("▶"), b -> { this.page++; this.rebuildWidgets(); }).bounds(x + 74, y, 20, 20).build();
        prev.active = this.page > 0;
        next.active = this.page < this.pages - 1;
        this.addRenderableWidget(prev);
        this.addRenderableWidget(next);

        int bw = 96;
        this.addRenderableWidget(Button.builder(Component.translatable(K + "close"), b -> this.onClose())
                .bounds(x + w - bw, y, bw, 20).build());
        Button refresh = Button.builder(Component.translatable(K + "refresh"), b -> c.request(false, 0))
                .bounds(x + w - 2 * bw - 4, y, bw, 20).build();
        refresh.active = !c.isLoading();
        this.addRenderableWidget(refresh);
        DistributionReport report = this.report();

        if (report != null && report.executed() && !c.isLastUndone())
        {
            Button undo = Button.builder(Component.translatable(K + "undo"), b -> c.undo())
                    .bounds(x + w - 3 * bw - 8, y, bw, 20).build();
            undo.active = c.isUndoAvailable();
            this.addRenderableWidget(undo);
        }
        else
        {
            Button run = Button.builder(Component.translatable(K + "run"), b -> c.execute())
                    .bounds(x + w - 3 * bw - 8, y, bw, 20).build();
            run.active = c.canExecute() && report != null && report.ok() && !report.executed();
            this.addRenderableWidget(run);
        }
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

    private DistributionReport report()
    {
        return DistributionController.INSTANCE.getLastReport();
    }

    private Plan<Item> plan()
    {
        DistributionReport r = this.report();
        return r != null ? r.plan() : null;
    }

    private Map<Item, Long> others()
    {
        DistributionReport r = this.report();
        return r != null ? r.others() : Map.of();
    }

    /** Problems not tied to one region's card. */
    private List<Problem> generalProblems()
    {
        DistributionReport r = this.report();
        List<Problem> list = new ArrayList<>();

        if (r != null)
        {
            for (Problem p : r.problems())
            {
                if (!isRegionProblem(p)) list.add(p);
            }
        }

        return list;
    }

    private static boolean isRegionProblem(Problem p)
    {
        return p.key().equals("no_output") || p.key().equals("output_too_small");
    }

    private int problemsHeight()
    {
        int n = Math.min(3, this.generalProblems().size());
        return n == 0 ? 0 : n * 11 + 10;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick)
    {
        super.render(g, mouseX, mouseY, partialTick);

        DistributionController c = DistributionController.INSTANCE;
        DistributionReport report = this.report();
        Plan<Item> plan = this.plan();
        int x = this.left();
        int w = this.panelWidth();
        int y = 10;

        // Header
        Ui.panel(g, x, y, w, 30, Ui.PANEL);
        g.drawString(this.font, this.title, x + 10, y + 7, Ui.TEXT, true);
        if (report != null) g.drawString(this.font, Component.literal(report.placementName()), x + 10, y + 18, Ui.MUTED, false);

        Component state;
        int stateColor;

        if (c.isLoading())
        {
            state = Component.translatable(c.wasExecution() ? K + "state.running" : K + "state.planning");
            stateColor = Ui.BLUE;
        }
        else if (report == null)
        {
            state = Component.translatable(K + "state.none");
            stateColor = Ui.MUTED;
        }
        else if (report.executed() && c.isLastUndone())
        {
            state = Component.translatable(K + "state.undone");
            stateColor = Ui.ORANGE;
        }
        else if (report.executed())
        {
            state = Component.translatable(K + "state.done");
            stateColor = Ui.GREEN;
        }
        else if (report.ok())
        {
            state = Component.translatable(K + "state.ready");
            stateColor = Ui.GREEN;
        }
        else
        {
            state = Component.translatable(K + "state.problems", report.problems().size());
            stateColor = Ui.RED;
        }

        Ui.chip(g, this.font, state, x + w - 8, y + 9, stateColor);
        y += 36;

        // Tiles
        int tileW = (w - 3 * 6) / 4;
        long missing = 0;
        if (plan != null) for (long n : plan.totalMissing().values()) missing += n;

        this.tile(g, x, y, tileW, K + "tile.regions", plan != null ? Integer.toString(plan.regions().size()) : "-", Ui.TEXT);
        this.tile(g, x + (tileW + 6), y, tileW, K + "tile.boxes",
                plan != null ? plan.boxesForRegions() + " / " + plan.boxesAvailable() : "-",
                plan != null && plan.boxesForRegions() > plan.boxesAvailable() ? Ui.RED : Ui.TEXT);
        this.tile(g, x + 2 * (tileW + 6), y, tileW, K + "tile.missing", plan != null ? Ui.compact(missing) : "-", missing > 0 ? Ui.ORANGE : Ui.GREEN);
        this.tile(g, x + 3 * (tileW + 6), y, tileW, K + "tile.leftover", plan != null ? plan.leftoverStacks() + " stacks" : "-", Ui.TEXT);
        y += 38 + 6;

        // General problems
        List<Problem> problems = this.generalProblems();

        if (!problems.isEmpty())
        {
            int h = this.problemsHeight();
            Ui.card(g, x, y, w, h - 4, Ui.RED);

            for (int i = 0; i < Math.min(3, problems.size()); i++)
            {
                Problem p = problems.get(i);
                g.drawString(this.font, Component.translatable("survivatica.distribution.problem." + p.key(), p.args().toArray()), x + 9, y + 5 + i * 11, Ui.RED, false);
            }
        }

        // Regions
        int top = this.listTop();

        if (c.isLoading() && plan == null)
        {
            g.drawCenteredString(this.font, Component.translatable(K + "loading"), this.width / 2, top + 20, Ui.MUTED);
        }
        else if (plan != null)
        {
            Map<String, String> regionProblems = new HashMap<>();
            for (Problem p : report.problems()) if (isRegionProblem(p) && !p.args().isEmpty()) regionProblems.put(String.valueOf(p.args().get(0)), p.key());

            List<RegionPlan<Item>> regions = plan.regions();
            int from = this.page * this.rowsPerPage;

            for (int i = from; i < Math.min(regions.size(), from + this.rowsPerPage); i++)
            {
                this.region(g, x, top + (i - from) * ROW, w, regions.get(i), regionProblems.get(regions.get(i).name()), mouseX, mouseY);
            }

            String pageText = (this.page + 1) + " / " + this.pages;
            g.drawCenteredString(this.font, pageText, x + 47, this.height - 22, Ui.MUTED);
        }

        // Items that stay in the input
        Map<Item, Long> others = this.others();

        if (!others.isEmpty())
        {
            int oy = this.listBottom() + 2;
            Component label = Component.translatable(K + "others");
            g.drawString(this.font, label, x + 2, oy + 5, Ui.MUTED, false);
            int ix = x + 8 + this.font.width(label);

            for (Map.Entry<Item, Long> e : others.entrySet())
            {
                if (ix + 16 > x + w) break;
                Ui.item(g, this.font, e.getKey(), e.getValue(), ix, oy, mouseX, mouseY, false);
                ix += 19;
            }
        }
    }

    private void tile(GuiGraphics g, int x, int y, int w, String labelKey, String value, int color)
    {
        Ui.panel(g, x, y, w, 38, Ui.PANEL);
        g.drawString(this.font, Component.translatable(labelKey), x + 8, y + 7, Ui.MUTED, false);
        g.drawString(this.font, value, x + 8, y + 21, color, true);
    }

    private void region(GuiGraphics g, int x, int y, int w, RegionPlan<Item> r, String problem, int mouseX, int mouseY)
    {
        long allocated = 0, missing = 0;
        for (long n : r.allocated().values()) allocated += n;
        for (long n : r.missing().values()) missing += n;

        int color;
        Component status;

        if (problem != null)
        {
            color = Ui.RED;
            status = Component.translatable(K + "region." + problem);
        }
        else if (missing > 0)
        {
            color = Ui.ORANGE;
            status = Component.translatable(K + "region.missing", Ui.compact(missing));
        }
        else
        {
            color = Ui.GREEN;
            status = Component.translatable(K + "region.complete");
        }

        if (r.name().equals(io.github.survivatica.companion.zone.ZoneManager.getInstance().getCurrentRegion()))
        {
            Ui.card(g, x, y, w, ROW - 4, Ui.opaque(Configs.Colors.CURRENT_REGION.getIntegerValue()));
            g.fill(x + 3, y, x + 6, y + ROW - 4, color);
        }
        else
        {
            Ui.card(g, x, y, w, ROW - 4, color);
        }

        g.drawString(this.font, r.name(), x + 10, y + 5, Ui.TEXT, true);
        g.drawString(this.font, status, x + 16 + this.font.width(r.name()), y + 5, color, false);

        Component boxes = Component.translatable(K + "region.boxes", r.boxes(), r.stacks(), r.outputSlots());
        int textRight = x + w - 8;
        int barW = Math.max(60, w / 3);
        Ui.bar(g, x + 10, y + 19, barW, 4, allocated + missing == 0 ? 1 : (double) allocated / (allocated + missing), color);

        // Missing items first (in red), else the largest allocated ones
        List<Map.Entry<Item, Long>> icons = new ArrayList<>(missing > 0 ? r.missing().entrySet() : r.allocated().entrySet());
        icons.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        int ix = x + 18 + barW;
        int maxX = textRight - this.font.width(boxes) - 8;

        for (Map.Entry<Item, Long> e : icons)
        {
            if (ix + 16 > maxX) break;
            Ui.item(g, this.font, e.getKey(), e.getValue(), ix, y + 7, mouseX, mouseY, missing > 0);
            ix += 19;
        }

        g.drawString(this.font, boxes, textRight - this.font.width(boxes), y + 11, Ui.MUTED, false);
    }
}
