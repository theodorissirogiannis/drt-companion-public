package com.drtheory.companion.core.chat;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** The grey time prefix of a chat line: "[14:05]" (24 h), or "[14:05:09]" with seconds. */
public final class ChatStamp {

    private static final DateTimeFormatter MINUTES = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter SECONDS = DateTimeFormatter.ofPattern("HH:mm:ss");

    private ChatStamp() {}

    /** "[14:05]" for the moment {@code epochMs} in {@code zone}. */
    public static String text(long epochMs, boolean seconds, ZoneId zone) {
        return "["
                + (seconds ? SECONDS : MINUTES)
                        .format(Instant.ofEpochMilli(epochMs).atZone(zone)) + "]";
    }

    /** The prefix in legacy codes: grey time, then a reset so the line keeps its own colours ("§7[14:05] §r"). */
    public static String prefix(long epochMs, boolean seconds, ZoneId zone) {
        return "§7" + text(epochMs, seconds, zone) + " §r";
    }
}
