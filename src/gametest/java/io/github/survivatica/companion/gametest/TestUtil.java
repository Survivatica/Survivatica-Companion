package io.github.survivatica.companion.gametest;

import java.util.Objects;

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
