package io.github.survivatica.companion.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.util.InfoUtils;

/**
 * Short messages to the player, one line in the action bar above the hotbar (each replaces the previous one,
 * nothing piles up). While a screen is open the action bar is hidden: MaLiLib's on-screen message is used.
 */
public final class Notify
{
    public enum Kind
    {
        SUCCESS("✔", ChatFormatting.GREEN),
        INFO("•", ChatFormatting.AQUA),
        WARNING("⚠", ChatFormatting.GOLD),
        ERROR("✖", ChatFormatting.RED);

        final String symbol;
        final ChatFormatting color;

        Kind(String symbol, ChatFormatting color)
        {
            this.symbol = symbol;
            this.color = color;
        }
    }

    private Notify()
    {
    }

    public static void show(Kind kind, String key, Object... args)
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc.screen == null && mc.player != null)
        {
            MutableComponent line = Component.literal(kind.symbol + " ").withStyle(kind.color)
                    .append(Component.translatable(key, args).withStyle(kind == Kind.ERROR ? ChatFormatting.RED : ChatFormatting.WHITE));
            mc.gui.setOverlayMessage(line, false);
            return;
        }

        MessageType type = switch (kind)
        {
            case SUCCESS -> MessageType.SUCCESS;
            case INFO -> MessageType.INFO;
            case WARNING -> MessageType.WARNING;
            case ERROR -> MessageType.ERROR;
        };

        InfoUtils.showGuiOrInGameMessage(type, key, args);
    }
}
