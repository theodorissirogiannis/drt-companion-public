package com.drtheory.companion.ui;

import java.util.List;

/**
 * The state of a scrolling drop-down list (pure, unit-tested): the options, the chosen index (0 is normally "All"), whether the
 * list is open and how far it is scrolled. At most {@link #MAX_ROWS} rows show at once; longer lists scroll.
 */
public final class DropdownModel {

    public static final int MAX_ROWS = 8;

    private List<String> options = List.of();
    private int selected, scroll;
    private boolean open;

    public List<String> options() {
        return options;
    }

    public int selected() {
        return selected;
    }

    public int scroll() {
        return scroll;
    }

    public boolean isOpen() {
        return open;
    }

    /** Replaces the options and the chosen index (clamped); keeps the open state (an empty list closes), re-clamps the scroll. */
    public void set(List<String> options, int selected) {
        this.options = options == null ? List.of() : List.copyOf(options);
        this.selected = this.options.isEmpty() ? 0 : Math.max(0, Math.min(selected, this.options.size() - 1));
        scroll = clampScroll(scroll, this.options.size(), visibleRows());
        if (this.options.isEmpty()) open = false;
    }

    public String selectedLabel() {
        return options.isEmpty() ? "" : options.get(selected);
    }

    public int visibleRows() {
        return Math.min(MAX_ROWS, options.size());
    }

    public boolean needsScrollbar() {
        return options.size() > MAX_ROWS;
    }

    /** Opens the list with the chosen row in view. */
    public void open() {
        if (options.isEmpty()) return;
        open = true;
        scroll = clampScroll(selected - visibleRows() / 2, options.size(), visibleRows());
    }

    public void close() {
        open = false;
    }

    public void toggle() {
        if (open) close();
        else open();
    }

    /** Scrolls by {@code rows} (positive = down), clamped. */
    public void scrollBy(int rows) {
        scroll = clampScroll(scroll + rows, options.size(), visibleRows());
    }

    /** The option index of the visible row {@code row} (0 = top), or -1 when there is no such row. */
    public int optionAt(int row) {
        return row < 0 || row >= visibleRows() || scroll + row >= options.size() ? -1 : scroll + row;
    }

    /** Chooses option {@code index} and closes the list; false (nothing changes) for an index out of range. */
    public boolean select(int index) {
        if (index < 0 || index >= options.size()) return false;
        selected = index;
        open = false;
        return true;
    }

    /** {@code scroll} limited to [0, total - visible]. */
    public static int clampScroll(int scroll, int total, int visible) {
        return Math.max(0, Math.min(scroll, Math.max(0, total - visible)));
    }

    /** The scrollbar thumb in a track {@code trackH} tall: {offset, height}; the thumb is at least 6 px and fills the track when nothing scrolls. */
    public static int[] thumb(int trackH, int total, int visible, int scroll) {
        if (total <= visible || total <= 0) return new int[] {0, trackH};
        int h = Math.max(6, trackH * visible / total), range = total - visible;
        int off = (trackH - h) * Math.max(0, Math.min(scroll, range)) / range;
        return new int[] {off, h};
    }
}
