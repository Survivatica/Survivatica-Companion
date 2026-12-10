package io.github.survivatica.companion.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import io.github.survivatica.companion.compat.ClientCompat;

/** Drawing helpers shared by the screens: panels, chips, progress bars, item icons with counts. */
public final class Ui
{
    public static final int PANEL = 0xEC12161C;
    public static final int PANEL_LIGHT = 0xF01B212A;
    public static final int BORDER = 0xFF2C3541;
    public static final int TEXT = 0xFFF2F4F7;
    public static final int MUTED = 0xFF98A2B3;
    public static final int GREEN = 0xFF4ADE80;
    public static final int RED = 0xFFF87171;
    public static final int ORANGE = 0xFFFBBF24;
    public static final int BLUE = 0xFF60A5FA;
    public static final int TRACK = 0xFF2A313B;

    private Ui()
    {
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h, int fill)
    {
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w, y + 1, BORDER);
        g.fill(x, y + h - 1, x + w, y + h, BORDER);
        g.fill(x, y, x + 1, y + h, BORDER);
        g.fill(x + w - 1, y, x + w, y + h, BORDER);
    }

    /** Panel with a colored stripe on its left edge. */
    public static void card(GuiGraphics g, int x, int y, int w, int h, int accent)
    {
        panel(g, x, y, w, h, PANEL_LIGHT);
        g.fill(x, y, x + 3, y + h, accent);
    }

    public static void bar(GuiGraphics g, int x, int y, int w, int h, double ratio, int color)
    {
        g.fill(x, y, x + w, y + h, TRACK);
        int filled = (int) Math.round(w * Math.max(0, Math.min(1, ratio)));
        if (filled > 0) g.fill(x, y, x + filled, y + h, color);
    }

    /** Rounded-looking pill with centered text, returns its width. */
    public static int chip(GuiGraphics g, Font font, Component text, int rightX, int y, int color)
    {
        int w = font.width(text) + 10;
        int x = rightX - w;
        g.fill(x + 1, y, x + w - 1, y + 13, color);
        g.fill(x, y + 1, x + w, y + 12, color);
        g.drawString(font, text, x + 5, y + 3, 0xFF0B0E12, false);
        return w;
    }

    public static void dot(GuiGraphics g, int x, int y, int color)
    {
        g.fill(x + 1, y, x + 5, y + 6, color);
        g.fill(x, y + 1, x + 6, y + 5, color);
    }

    /** Item icon with a compact count; shows the name and exact count when hovered. */
    public static void item(GuiGraphics g, Font font, Item item, long count, int x, int y, int mouseX, int mouseY, boolean warn)
    {
        ItemStack stack = new ItemStack(item);
        g.renderItem(stack, x, y);
        String text = compact(count);
        g.renderItemDecorations(font, stack, x, y, warn ? "§c" + text : text);

        if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16)
        {
            ClientCompat.tooltip(g, font, Component.empty().append(stack.getHoverName()).append(" × " + String.format("%,d", count)), mouseX, mouseY);
        }
    }

    public static String compact(long n)
    {
        if (n < 1000) return Long.toString(n);
        if (n < 10_000) return String.format("%.1fk", n / 1000.0).replace(".0k", "k");
        if (n < 1_000_000) return (n / 1000) + "k";
        return String.format("%.1fM", n / 1_000_000.0);
    }

    /** ARGB with full alpha, from a MaLiLib config color. */
    public static int opaque(int argb)
    {
        return 0xFF000000 | argb;
    }
}
