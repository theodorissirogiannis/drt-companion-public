package com.drtheory.companion.core.wipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The rows of a list screen with the archived wipes folded in: the live items, then one group row per archived wipe, and under an
 * opened group that wipe's items (read from its archive folder the first time it is opened, then kept). Item modules may not depend on
 * each other, so the one implementation is here and each screen only says how to read a wipe's items.
 *
 * @param <T> the screen's item (a run, an item entry...)
 */
public final class WipeRows<T> {

    /**
     * One row: an item ({@code wipe} is the archived wipe it came from, or null for a live item), or a group row ({@code item} null,
     * {@code count} items inside, {@code open} when its items are listed below it).
     */
    public record Row<T>(@Nullable T item, @Nullable Wipe wipe, int count, boolean open) {
        public boolean isGroup() {
            return item == null;
        }

        public boolean archived() {
            return wipe != null;
        }
    }

    private final List<T> live;
    private final List<ArchiveView.Group> groups;
    private final Function<Wipe, List<T>> read;
    private final Set<String> open = new HashSet<>();
    private final Map<String, List<T>> loaded = new HashMap<>();
    private List<Row<T>> rows;

    /**
     * @param live the live items, in the order to show
     * @param groups the archived wipes with their counts ({@link ArchiveView#groups})
     * @param read an archived wipe's items, in the order to show
     */
    public WipeRows(List<T> live, List<ArchiveView.Group> groups, Function<Wipe, List<T>> read) {
        this.live = live;
        this.groups = groups;
        this.read = read;
        build();
    }

    public List<Row<T>> rows() {
        return rows;
    }

    public int size() {
        return rows.size();
    }

    /** Opens a closed group and closes an open one; unknown ids do nothing. */
    public void toggle(String wipeId) {
        if (!open.remove(wipeId)) open.add(wipeId);
        build();
    }

    public boolean isOpen(String wipeId) {
        return open.contains(wipeId);
    }

    private void build() {
        List<Row<T>> out = new ArrayList<>();
        for (T t : live) out.add(new Row<>(t, null, 0, false));
        for (ArchiveView.Group g : groups) {
            boolean isOpen = open.contains(g.wipe().id());
            out.add(new Row<>(null, g.wipe(), g.count(), isOpen));
            if (isOpen)
                for (T t : loaded.computeIfAbsent(g.wipe().id(), id -> read.apply(g.wipe())))
                    out.add(new Row<>(t, g.wipe(), 0, false));
        }
        rows = out;
    }
}
