package com.drtheory.companion.feature.hud;

import java.util.List;

/** Hit-testing of the Move HUD editor, pure: which of several overlapping boxes a click belongs to. */
public final class HudHit {

    /**
     * The index of the smallest box under the point, or -1. Boxes are {@code {x, y, w, h}}; a box of no size is skipped, a tie goes to the later
     * one (drawn on top). A small element lying over a large one (the runs panel over the minimap) is therefore the one that is grabbed.
     */
    public static int smallest(List<int[]> boxes, double mx, double my) {
        int best = -1;
        long bestArea = Long.MAX_VALUE;
        for (int i = 0; i < boxes.size(); i++) {
            int[] b = boxes.get(i);
            if (b[2] <= 0 || b[3] <= 0) continue;
            if (mx < b[0] || mx >= b[0] + b[2] || my < b[1] || my >= b[1] + b[3]) continue;
            long area = (long) b[2] * b[3];
            if (area <= bestArea) {
                best = i;
                bestArea = area;
            }
        }
        return best;
    }

    private HudHit() {}
}
