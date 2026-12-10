package io.github.survivatica.companion.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Client-only shims for Minecraft 1.21.6 to 1.21.10. Same API in every src/compat folder. */
public final class ClientCompat
{
    private ClientCompat()
    {
    }

    public static void tooltip(GuiGraphics g, Font font, Component text, int x, int y)
    {
        g.setTooltipForNextFrame(font, text, x, y);
    }
}
