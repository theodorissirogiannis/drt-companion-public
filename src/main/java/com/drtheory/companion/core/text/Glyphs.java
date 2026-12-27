package com.drtheory.companion.core.text;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * DR's private-use glyphs (pure): the server draws frames, spacers, icons and the click mark as code points in the private-use
 * area U+E000..U+F8FF. One range for every module that reads or strips them.
 */
public final class Glyphs {
    /** First private-use code point DR draws. */
    public static final int FIRST = 0xE000;

    /** Last private-use code point (the end of the area). */
    public static final int LAST = 0xF8FF;

    private Glyphs() {}

    /** Whether {@code cp} is in the private-use area U+E000..U+F8FF. */
    public static boolean isPrivateUse(int cp) {
        return cp >= FIRST && cp <= LAST;
    }

    /** {@code s} without its private-use glyphs; "" for null. */
    public static String strip(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        s.codePoints().filter(cp -> !isPrivateUse(cp)).forEach(b::appendCodePoint);
        return b.toString();
    }

    /** The private-use code points of {@code s}, each once, in order of first appearance. */
    public static Set<Integer> codePoints(String s) {
        Set<Integer> out = new LinkedHashSet<>();
        if (s != null) s.codePoints().filter(Glyphs::isPrivateUse).forEach(out::add);
        return out;
    }
}
