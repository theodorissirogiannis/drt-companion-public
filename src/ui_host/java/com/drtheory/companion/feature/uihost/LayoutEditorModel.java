package com.drtheory.companion.feature.uihost;

import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.ui.Fit;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What the layout editor shows and decides, without a screen: the elements it lists (every one the layout has bounds for: the
 * contributions the host drew and the legacy elements that reported theirs), which is under the cursor, and where a drag
 * puts the element. Pure.
 */
final class LayoutEditorModel {

    /** One listed element: its id and its rectangle on the screen ({@code x, y, w, h}). */
    record Entry(String id, int[] rect) {}

    private final UiLayout layout;

    LayoutEditorModel(UiLayout layout) {
        this.layout = layout;
    }

    /** Every element with bounds on a screen of {@code gw x gh}, in the layout's order (later ones draw on top). */
    List<Entry> entries(int gw, int gh) {
        List<Entry> out = new ArrayList<>();
        for (String id : layout.ids()) {
            int[] r = layout.screenRect(id, gw, gh);
            if (r != null) out.add(new Entry(id, r));
        }
        return out;
    }

    /** The smallest element under the point, or null: a click meant for a small panel never grabs the big one under it. */
    @Nullable
    Entry at(int gw, int gh, double mx, double my) {
        List<Entry> es = entries(gw, gh);
        int i = HudHit.smallest(es.stream().map(Entry::rect).toList(), mx, my);
        return i < 0 ? null : es.get(i);
    }

    /**
     * The offset a drag of {@code id} stores: its start offset moved by the pointer's travel, with at least a corner kept on
     * screen and the element whole on screen. Returns {@code {dx, dy}}.
     */
    int[] dragTo(String id, int startDx, int startDy, double travelX, double travelY, int gw, int gh) {
        int[] b = layout.bounds(id);
        if (b == null) return new int[] {startDx, startDy};
        float s = layout.pct(id) / 100F;
        int sw = Math.round(b[2] * s);
        int sh = Math.round(b[3] * s);
        int dx = startDx + (int) Math.round(travelX);
        int dy = startDy + (int) Math.round(travelY);
        dx = Math.max(-b[0] - sw + 16, Math.min(gw - b[0] - 16, dx));
        dy = Math.max(-b[1] - sh + 16, Math.min(gh - b[1] - 16, dy));
        return new int[] {Fit.clampDx(dx, b[0], sw, gw), Fit.clampDy(dy, b[1], sh, gh)};
    }

    /** The next / previous visibility mode ({@link UiLayout#ALWAYS}, {@link UiLayout#CHAT}, {@link UiLayout#PREVIEW}). */
    static int cycle(int mode, boolean forward) {
        return (mode + (forward ? 1 : 2)) % 3;
    }

    /** Puts every element back to offset 0 and 100 %. */
    void resetAll() {
        for (String id : layout.ids()) {
            layout.move(id, 0, 0, true);
            layout.resize(id, 100);
        }
    }
}
