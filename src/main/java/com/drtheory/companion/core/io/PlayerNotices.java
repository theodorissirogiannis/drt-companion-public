package com.drtheory.companion.core.io;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * What the mod tells the player about itself (a contribution stopped, the last session crashed): each notice has a key, and
 * the same key is shown once until {@link #reset} (a disconnect), or again after its cooldown. The text goes to the sink the
 * composition root sets, a toast; an error is never written to chat. Nothing here knows Minecraft.
 */
public final class PlayerNotices {

    /** How serious a notice is; the sink picks the colour. */
    public enum Level {
        INFO,
        WARN,
        ERROR
    }

    /** Where a notice is shown. */
    @FunctionalInterface
    public interface Sink {
        void show(Level level, String text);
    }

    private static volatile Sink sink = (l, t) -> {};

    private static final PlayerNotices SHARED = new PlayerNotices(System::currentTimeMillis, (l, t) -> sink.show(l, t));

    private final LongSupplier clock;
    private final Sink out;
    private final Map<String, Long> shown = new HashMap<>();

    public PlayerNotices(LongSupplier clock, Sink out) {
        this.clock = clock;
        this.out = out;
    }

    /** The notices the game shows. */
    public static PlayerNotices shared() {
        return SHARED;
    }

    /** Sets where the shared notices go (the toast; once at startup). */
    public static void sink(Sink s) {
        sink = s == null ? (l, t) -> {} : s;
    }

    /** Disconnect: every key may be shown again. */
    public static void resetShared() {
        SHARED.reset();
    }

    /** Shows {@code text} unless {@code key} was shown already in this session; true when it was shown. */
    public boolean show(String key, Level level, String text) {
        return show(key, level, text, 0);
    }

    /** As {@link #show(String, Level, String)}, and again once {@code cooldownMs} has passed since the last showing. */
    public synchronized boolean show(String key, Level level, String text, long cooldownMs) {
        long now = clock.getAsLong();
        Long last = shown.get(key);
        if (last != null && (cooldownMs <= 0 || now - last < cooldownMs)) return false;
        shown.put(key, now);
        try {
            out.show(level, text);
        } catch (RuntimeException | LinkageError e) {
            // no client yet: the log line of the cause remains
        }
        return true;
    }

    /** Forgets what was shown. */
    public synchronized void reset() {
        shown.clear();
    }
}
