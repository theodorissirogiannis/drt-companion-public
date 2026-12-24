package com.drtheory.companion.core.text;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A buff's time as DR writes it in chat. */
public final class BuffTime {

    /** "20s", "1m" or "1m 30s" (high-tier fish last a minute or more). */
    public static final String TIME = "\\d+m(?: ?\\d+s)?|\\d+s";

    /** A number and its unit; the lookbehind keeps {@code find()} linear on a long run of digits. */
    private static final Pattern TIME_PART = Pattern.compile("(?<!\\d)(\\d++)([ms])");

    /** The time-part pattern by name, for the pattern registry (guards and dump). */
    public static Map<String, Pattern> patterns() {
        return Map.of("time_part", TIME_PART);
    }

    private BuffTime() {}

    /** The seconds in a {@link #TIME} text ("1m 30s" is 90). */
    public static int seconds(String time) {
        int secs = 0;
        Matcher m = TIME_PART.matcher(time);
        while (m.find()) secs += Integer.parseInt(m.group(1)) * ("m".equals(m.group(2)) ? 60 : 1);
        return secs;
    }
}
