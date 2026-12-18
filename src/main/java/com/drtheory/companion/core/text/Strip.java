package com.drtheory.companion.core.text;

import java.util.regex.Pattern;

/** Legacy "§"-code string helpers; pure Java, no Minecraft types (the {@code Component} side is {@code Legacy}). */
public final class Strip {

    private static final Pattern CODE = Pattern.compile("§.");

    /** Remove § codes. */
    public static String strip(String s) {
        return s == null || s.indexOf('§') < 0 ? s : CODE.matcher(s).replaceAll("");
    }

    private Strip() {}
}
