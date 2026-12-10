package io.github.survivatica.companion.gametest;

import java.util.Objects;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.litematica.selection.SelectionManager;
import fi.dy.masa.litematica.selection.SelectionMode;

final class TestUtil
{
    private TestUtil()
    {
    }

    /** Replaces the boxes of Litematica's current (normal mode) area selection. Client thread. */
    static void select(Box... boxes)
    {
        SelectionManager sm = DataManager.getSelectionManager();

        if (sm.getSelectionMode() != SelectionMode.NORMAL)
        {
            sm.switchSelectionMode();
        }

        if (sm.getCurrentSelection() == null)
        {
            sm.createNewSelection(DataManager.getAreaSelectionsBaseDirectory(), "gametest");
        }

        AreaSelection selection = Objects.requireNonNull(sm.getCurrentSelection(), "selection");
        selection.removeAllSubRegionBoxes();

        for (Box box : boxes)
        {
            selection.addSubRegionBox(box, false);
        }
    }

    /** Waits until the server side of the mod sent the zones (round trip after joining). */
    static void waitForZones(ClientGameTestContext context)
    {
        for (int i = 0; i < 200; i++)
        {
            if (context.computeOnClient(mc -> io.github.survivatica.companion.zone.ZoneManager.getInstance().getData() != null))
            {
                return;
            }

            context.waitTick();
        }

        throw new AssertionError("zones never received from the server");
    }

    /** Lets client to server to client messages go through. */
    static void roundTrip(ClientGameTestContext context)
    {
        context.waitTicks(5);
    }

    static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    static void checkEquals(Object expected, Object actual, String what)
    {
        if (!Objects.equals(expected, actual))
        {
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
        }
    }
}
