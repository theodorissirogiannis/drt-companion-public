package com.drtheory.companion.core.diag;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * What the mod adds to the game's crash report. The pieces are registered at start-up as small suppliers that read a
 * snapshot (never the live services); {@link #details} builds the text and never throws: a supplier that fails answers
 * {@link #UNAVAILABLE} for its line, and the crash report goes on.
 */
public final class CrashSection {

    /** What a line says when its supplier threw. */
    public static final String UNAVAILABLE = "<unavailable>";

    /** The longest value of one line; the rest is cut. */
    static final int MAX_VALUE = 2_000;

    private record Piece(String label, Supplier<String> value) {}

    private static final List<Piece> PIECES = new CopyOnWriteArrayList<>();

    private CrashSection() {}

    /** Adds a line {@code label}: {@code value} to the crash report (at start-up). */
    public static void add(String label, Supplier<String> value) {
        PIECES.add(new Piece(label, value));
    }

    /** For tests: removes every piece. */
    public static void clear() {
        PIECES.clear();
    }

    /** The lines in registration order, label to text. Never throws. */
    public static Map<String, String> details() {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            for (Piece p : PIECES) out.put(p.label(), text(p.value()));
        } catch (Throwable t) {
            out.put("DRT Companion", UNAVAILABLE);
        }
        return out;
    }

    private static String text(Supplier<String> value) {
        try {
            String s = value.get();
            if (s == null) return UNAVAILABLE;
            return s.length() > MAX_VALUE ? s.substring(0, MAX_VALUE) + "..." : s;
        } catch (Throwable t) {
            return UNAVAILABLE;
        }
    }
}
