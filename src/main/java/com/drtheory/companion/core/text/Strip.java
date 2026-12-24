package com.drtheory.companion.core.text;

import java.util.Map;
import java.util.regex.Pattern;

/** Legacy "§"-code string helpers; pure Java, no Minecraft types (the {@code Component} side is {@code Legacy}). */
public final class Strip {

    private static final Pattern CODE = Pattern.compile("§.");

    /** The code pattern by name, for the pattern registry (guards and dump). */
    public static Map<String, Pattern> patterns() {
        return Map.of("code", CODE);
    }

    /** Remove § codes. */
    public static String strip(String s) {
        return s == null || s.indexOf('§') < 0 ? s : CODE.matcher(s).replaceAll("");
    }

    private Strip() {}
}
