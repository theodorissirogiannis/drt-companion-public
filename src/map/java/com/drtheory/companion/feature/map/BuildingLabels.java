package com.drtheory.companion.feature.map;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a guild village building's name chip goes (pure). Above its NPC first; when that spot is taken by a chip or an obstacle already
 * placed, below, to the right, to the left, the four diagonals, then the same spots shifted {@value #STACK} chip height. When none of
 * those is free (zoomed out, where the buildings are closer than their names are wide) the name is left out ({@code null}) rather than
 * pulled far from its building on a long line; the marker stays and its tooltip names the building. The chip is recorded in the
 * {@link LabelLayout} where it was placed.
 */
public final class BuildingLabels {

    /** How many chip heights the stacked spots reach out. */
    static final int STACK = 1;

    /**
     * @param layout the chips and obstacles placed so far this frame
     * @param sx the NPC's screen x
     * @param sy the NPC's screen y
     * @param w the chip's width
     * @param h the chip's height
     * @param pip the half size of the NPC's marker
     * @return the chip's top-left corner: the first free spot near the marker, or null when every spot is taken (nothing is recorded)
     */
    public static int[] place(LabelLayout layout, int sx, int sy, int w, int h, int pip) {
        List<int[]> spots = candidates(sx, sy, w, h, pip);
        for (int[] c : spots) if (layout.place(c[0], c[1], c[0] + w, c[1] + h)) return c;
        return null;
    }

    /** The spots in the order they are tried; the first is the default (centred above the marker). */
    static List<int[]> candidates(int sx, int sy, int w, int h, int pip) {
        int above = sy - pip - 1 - h, below = sy + pip + 2;
        int cx = sx - w / 2, cy = sy - h / 2;
        int left = sx - pip - 2 - w, right = sx + pip + 2;
        List<int[]> out = new ArrayList<>();
        out.add(new int[] {cx, above});
        out.add(new int[] {cx, below});
        out.add(new int[] {right, cy});
        out.add(new int[] {left, cy});
        out.add(new int[] {right, above});
        out.add(new int[] {left, above});
        out.add(new int[] {right, below});
        out.add(new int[] {left, below});
        int step = h + 1;
        for (int k = 1; k <= STACK; k++) {
            out.add(new int[] {cx, above - k * step});
            out.add(new int[] {cx, below + k * step});
            out.add(new int[] {right, cy - k * step});
            out.add(new int[] {right, cy + k * step});
            out.add(new int[] {left, cy - k * step});
            out.add(new int[] {left, cy + k * step});
        }
        return out;
    }

    private BuildingLabels() {}
}
