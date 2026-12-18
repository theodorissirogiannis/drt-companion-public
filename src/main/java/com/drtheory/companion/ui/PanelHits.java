package com.drtheory.companion.ui;

import java.util.ArrayList;
import java.util.List;

/** The clickable areas of one side-panel frame, in drawing order (pure): cleared at the start of a frame, asked on a click. */
public final class PanelHits implements PanelDraw.Hits {

    private record Hit(int x, int y, int w, int h, String key) {}

    private final List<Hit> hits = new ArrayList<>();

    public void clear() {
        hits.clear();
    }

    @Override
    public void add(int x, int y, int w, int h, String key) {
        hits.add(new Hit(x, y, w, h, key));
    }

    /** The key of the first area (in the order they were added) that contains the point, or null. */
    public String keyAt(double mx, double my) {
        for (Hit r : hits) if (mx >= r.x && mx < r.x + r.w && my >= r.y && my < r.y + r.h) return r.key;
        return null;
    }
}
