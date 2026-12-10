package io.github.survivatica.companion.zone;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Build order of sub-regions, and the "next region to assign" cursor.
 * Survivatica names regions Region_01, Region_02… in build order; a natural sort
 * (numbers compared as numbers) also handles names without zero padding.
 */
public final class RegionOrder
{
    public static final Comparator<String> NATURAL = RegionOrder::compareNatural;

    private RegionOrder()
    {
    }

    public static List<String> sorted(Collection<String> names)
    {
        List<String> list = new ArrayList<>(names);
        list.sort(NATURAL);
        return list;
    }

    /** First region of {@code ordered} that is not in {@code assigned}, or null if all are. */
    public static String firstUnassigned(List<String> ordered, Set<String> assigned)
    {
        return nextUnassignedAfter(ordered, assigned, null);
    }

    /**
     * First unassigned region strictly after {@code current} in build order (from the start if current is null
     * or unknown), or null if every region after it is assigned.
     */
    public static String nextUnassignedAfter(List<String> ordered, Set<String> assigned, String current)
    {
        int start = current == null ? 0 : ordered.indexOf(current) + 1;

        for (int i = Math.max(start, 0); i < ordered.size(); i++)
        {
            if (!assigned.contains(ordered.get(i)))
            {
                return ordered.get(i);
            }
        }

        return null;
    }

    /**
     * Neighbour of {@code current} in build order, clamped to the ends. Without a current region,
     * moving forward starts at the first region and moving back at the last one.
     */
    public static String step(List<String> ordered, String current, int delta)
    {
        if (ordered.isEmpty())
        {
            return null;
        }

        int index = current == null ? -1 : ordered.indexOf(current);

        if (index < 0)
        {
            return delta < 0 ? ordered.get(ordered.size() - 1) : ordered.get(0);
        }

        return ordered.get(Math.max(0, Math.min(ordered.size() - 1, index + delta)));
    }

    static int compareNatural(String a, String b)
    {
        int i = 0;
        int j = 0;

        while (i < a.length() && j < b.length())
        {
            char ca = a.charAt(i);
            char cb = b.charAt(j);

            if (Character.isDigit(ca) && Character.isDigit(cb))
            {
                int si = i;
                int sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j < b.length() && Character.isDigit(b.charAt(j))) j++;

                String na = stripLeadingZeros(a.substring(si, i));
                String nb = stripLeadingZeros(b.substring(sj, j));
                int cmp = na.length() != nb.length() ? Integer.compare(na.length(), nb.length()) : na.compareTo(nb);

                if (cmp != 0)
                {
                    return cmp;
                }
            }
            else
            {
                int cmp = Character.compare(Character.toLowerCase(ca), Character.toLowerCase(cb));

                if (cmp != 0)
                {
                    return cmp;
                }

                i++;
                j++;
            }
        }

        int cmp = Integer.compare(a.length() - i, b.length() - j);
        return cmp != 0 ? cmp : a.compareTo(b);
    }

    private static String stripLeadingZeros(String digits)
    {
        int k = 0;
        while (k < digits.length() - 1 && digits.charAt(k) == '0') k++;
        return digits.substring(k);
    }
}
