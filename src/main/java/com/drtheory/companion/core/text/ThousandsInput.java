package com.drtheory.companion.core.text;

/**
 * The "×1k", "×10k" and "×100k" switches of the shop's Price dialog: while one is on, the field shows what the player typed followed
 * by 3, 4 or 5 zeros and the cursor stays before the zeros, so typing and backspace work on the typed part. At most one is on. Pure
 * text rules; the widget glue is {@code platform/dialog/DialogPresets}. The state lives for the session and starts off.
 */
public final class ThousandsInput {

    /** What the field holds and where its cursor is. */
    public record Field(String value, int cursor) {}

    private static int zeros;

    private ThousandsInput() {}

    /** The zeros the active switch adds, or 0 when none is on. */
    public static int zeros() {
        return zeros;
    }

    public static void setZeros(int value) {
        zeros = value;
    }

    /** Whether the switch adding {@code count} zeros is the active one. */
    public static boolean isOn(int count) {
        return zeros == count;
    }

    /** Clicking the switch of {@code count} zeros: it becomes active, or off when it already was. Returns the new zero count. */
    public static int toggle(int count) {
        zeros = zeros == count ? 0 : count;
        return zeros;
    }

    /** The field right after the active switch changed from {@code from} to {@code to} zeros (0 = off): old zeros out, new zeros in. */
    public static Field switchTo(String value, int cursor, int from, int to) {
        String v = value == null ? "" : value;
        if (!digits(v)) return new Field(v, clamp(cursor, v.length()));
        String typed = strip(v, from);
        return apply(typed, cursor, to);
    }

    /**
     * The field while a switch of {@code count} zeros is on: digits without the zeros get them, lone zeros (the typed part was
     * deleted) become empty, and the cursor is kept before the zeros. An empty field, or one with a non-digit, is left as it is.
     */
    public static Field apply(String value, int cursor, int count) {
        String v = value == null ? "" : value;
        if (count <= 0 || v.isEmpty() || !digits(v)) return new Field(v, clamp(cursor, v.length()));
        if (v.equals("0".repeat(count))) return new Field("", 0);
        String typed = strip(v, count);
        return new Field(typed + "0".repeat(count), clamp(cursor, typed.length()));
    }

    private static String strip(String v, int count) {
        if (count <= 0) return v;
        String z = "0".repeat(count);
        if (v.equals(z)) return "";
        return v.length() > count && v.endsWith(z) ? v.substring(0, v.length() - count) : v;
    }

    private static boolean digits(String v) {
        for (int i = 0; i < v.length(); i++) if (v.charAt(i) < '0' || v.charAt(i) > '9') return false;
        return true;
    }

    private static int clamp(int cursor, int max) {
        return Math.max(0, Math.min(cursor, max));
    }
}
