package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.feature.map.WorldOptions;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/** The dungeon, conquest and guild village maps seen, listed from disk at most every {@code refreshMs} (the chips are laid out every frame). */
public final class InstanceMaps {

    private final Supplier<List<String>> source;
    private final LongSupplier clock;
    private final long refreshMs;
    private List<String> cache = List.of();
    private long readAt;
    private boolean stale = true;

    public InstanceMaps(Supplier<List<String>> source, LongSupplier clock, long refreshMs) {
        this.source = source;
        this.clock = clock;
        this.refreshMs = refreshMs;
    }

    /** The next read goes to disk again (a drop-down was opened). */
    public void invalidate() {
        stale = true;
    }

    private List<String> names() {
        long now = clock.getAsLong();
        if (stale || now - readAt >= refreshMs) {
            cache = source.get();
            readAt = now;
            stale = false;
        }
        return cache;
    }

    /** The maps of one instance kind (the chip's list). */
    public List<String> of(WorldOptions.Kind k) {
        return switch (k) {
            case CONQUEST -> WorldOptions.conquestMaps(names());
            case VILLAGE -> WorldOptions.villageMaps(names());
            default -> WorldOptions.dungeonMaps(names());
        };
    }
}
