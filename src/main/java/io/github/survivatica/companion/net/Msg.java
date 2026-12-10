package io.github.survivatica.companion.net;

/** Message kinds. */
public final class Msg
{
    // client -> server
    /** Sent on join: the server answers with the zones and starts sending storage totals. */
    public static final String HELLO = "hello";
    /** {role: storage|input|output, region?, zone?} (no zone = clear). */
    public static final String SET_ZONE = "set_zone";
    /** {name} */
    public static final String SET_PLACEMENT = "set_placement";
    /** {execute, fingerprint, placement, regions: [{name, demand: {item: count}}]} */
    public static final String DISTRIBUTE = "distribute";

    /** {} undo the last distribution of this player */
    public static final String UNDO = "undo";

    // server -> client
    /** The player's zones (ZoneJson). */
    public static final String ZONES = "zones";
    /** {items: {item: count}} */
    public static final String STORAGE = "storage";
    /** A distribution report (ReportJson). */
    public static final String REPORT = "report";
    /** {ok, key, args: []} answer to UNDO */
    public static final String UNDONE = "undone";
    /** {key, args: [], error} a message to show. */
    public static final String NOTICE = "notice";

    private Msg()
    {
    }
}
