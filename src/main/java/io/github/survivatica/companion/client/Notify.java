package io.github.survivatica.companion.client;

import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.util.InfoUtils;

/** Short messages to the player. One place, so their look can change without touching the callers. */
public final class Notify
{
    public enum Kind { SUCCESS, INFO, WARNING, ERROR }

    private Notify()
    {
    }

    public static void show(Kind kind, String key, Object... args)
    {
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
