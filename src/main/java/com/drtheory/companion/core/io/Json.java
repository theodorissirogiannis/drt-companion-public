package com.drtheory.companion.core.io;

import java.util.List;

/** Tiny ordered JSON object builder — avoids pulling Gson types into every call site. */
public final class Json {

    private final StringBuilder sb = new StringBuilder("{");
    private boolean first = true;

    public static Json obj() {
        return new Json();
    }

    private Json key(String k) {
        if (!first) sb.append(',');
        first = false;
        sb.append(str(k)).append(':');
        return this;
    }

    public Json put(String k, String v) {
        key(k).sb.append(v == null ? "null" : str(v));
        return this;
    }

    public Json put(String k, long v) {
        key(k).sb.append(v);
        return this;
    }

    public Json put(String k, double v) {
        key(k).sb.append(num(v));
        return this;
    }

    public Json put(String k, boolean v) {
        key(k).sb.append(v);
        return this;
    }

    /** Insert an already-serialised JSON value (object/array/number). */
    public Json raw(String k, String json) {
        key(k).sb.append(json == null ? "null" : json);
        return this;
    }

    public Json put(String k, Json v) {
        return raw(k, v == null ? null : v.toString());
    }

    public Json putStrings(String k, List<String> vals) {
        StringBuilder a = new StringBuilder("[");
        for (int i = 0; i < vals.size(); i++) {
            if (i > 0) a.append(',');
            a.append(str(vals.get(i)));
        }
        return raw(k, a.append(']').toString());
    }

    @Override
    public String toString() {
        return sb.toString() + "}";
    }

    public static String num(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "null";
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return Long.toString((long) v);
        return Double.toString(v);
    }

    /** Quote + escape a string as a JSON string literal. */
    public static String str(String s) {
        StringBuilder b = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    b.append("\\\"");
                    break;
                case '\\':
                    b.append("\\\\");
                    break;
                case '\n':
                    b.append("\\n");
                    break;
                case '\r':
                    b.append("\\r");
                    break;
                case '\t':
                    b.append("\\t");
                    break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    private Json() {}
}
