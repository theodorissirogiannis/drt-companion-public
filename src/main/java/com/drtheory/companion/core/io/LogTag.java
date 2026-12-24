package com.drtheory.companion.core.io;

/** The {@code [DRT/<area>]} prefix of the mod's log lines, so they can be found in {@code latest.log} by area. */
public final class LogTag {

    /** Map: pack, tiles, captures, observers. */
    public static final String MAP = prefix("map");

    /** Sounds. */
    public static final String SOUND = prefix("sound");

    /** Themes: the files read and the warnings for a broken one. */
    public static final String THEME = prefix("theme");

    /** Files, config and the failure boundaries. */
    public static final String CORE = prefix("core");

    private LogTag() {}

    /** {@code "[DRT/<area>] "}. */
    public static String prefix(String area) {
        return "[DRT/" + area + "] ";
    }

    /** The area of a failure boundary id: {@code hook:x} gives {@code hook}; an id without a colon gives {@code core}. */
    public static String areaOf(String boundary) {
        int i = boundary.indexOf(':');
        return i > 0 ? boundary.substring(0, i) : "core";
    }
}
