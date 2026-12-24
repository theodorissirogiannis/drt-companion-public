package com.drtheory.companion.core.diag;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Groups exceptions: the fingerprint is a hash of the exception type and the first in-mod frames (class and method, never
 * the line number), so the same bug on another line, build or thread is one group. {@link #count} keeps how often each group
 * was seen this launch.
 */
public final class Fingerprints {

    /** The package whose frames identify a bug as the mod's. */
    static final String MOD_PACKAGE = "com.drtheory.companion.";

    /** How many in-mod frames go into a fingerprint. */
    static final int FRAMES = 3;

    /** The most groups kept; a further new group is counted under {@code overflow}. */
    static final int MAX_GROUPS = 256;

    private final Map<String, AtomicInteger> counts = new ConcurrentHashMap<>();

    /** The fingerprint of {@code t}: 8 hex characters. */
    public static String of(Throwable t) {
        List<String> frames = frames(t);
        StringBuilder sb = new StringBuilder(t.getClass().getName());
        for (int i = 0; i < Math.min(FRAMES, frames.size()); i++) sb.append('|').append(frames.get(i));
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 4; i++) hex.append(String.format("%02x", d[i]));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The in-mod frames (class.method), compacted; the first frame of any kind when the mod has none. */
    static List<String> frames(Throwable t) {
        List<String> out = new ArrayList<>();
        StackTraceElement[] st = t.getStackTrace();
        for (StackTraceElement e : st) {
            if (e.getClassName().startsWith(MOD_PACKAGE)) out.add(compact(e.getClassName()) + "." + e.getMethodName());
        }
        if (out.isEmpty() && st.length > 0) out.add(compact(st[0].getClassName()) + "." + st[0].getMethodName());
        return out;
    }

    /** {@code com.drtheory.companion.} becomes {@code drt.}, {@code net.minecraft.} becomes {@code mc.}, {@code knot//} goes. */
    static String compact(String className) {
        String c = className.startsWith("knot//") ? className.substring(6) : className;
        if (c.startsWith(MOD_PACKAGE)) return "drt." + c.substring(MOD_PACKAGE.length());
        if (c.startsWith("net.minecraft.")) return "mc." + c.substring("net.minecraft.".length());
        return c;
    }

    /** The {@link Exc} of {@code t}: its fingerprint and the first in-mod frames; counts the group. */
    public Exc describe(Throwable t) {
        String fp = of(t);
        count(fp);
        List<String> frames = frames(t);
        String stack = String.join(" < ", frames.subList(0, Math.min(8, frames.size())));
        return new Exc(t.getClass().getName(), t.getMessage() == null ? "" : t.getMessage(), fp, stack);
    }

    /** Counts one more occurrence of {@code fp}; returns the new count. */
    public int count(String fp) {
        String key = counts.size() >= MAX_GROUPS && !counts.containsKey(fp) ? "overflow" : fp;
        return counts.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
    }

    /** How often each fingerprint was seen. */
    public Map<String, Integer> counts() {
        Map<String, Integer> out = new java.util.TreeMap<>();
        counts.forEach((k, v) -> out.put(k, v.get()));
        return out;
    }
}
