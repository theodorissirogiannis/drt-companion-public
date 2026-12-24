package com.drtheory.companion.feature.map;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a player's name chip goes on the minimap (pure). Under the face first; when that spot is taken by a chip already placed,
 * above it, then to its left, then to its right, then the same spots shifted one chip height at a time (a stack below, above and beside
 * the group), until one is free. The chip is recorded in the {@link LabelLayout} where it was placed.
 */
public final class NameChips {

    /** How many chip heights the stacked spots reach out. */
    static final int STACK = 8;

    private static final int PAD = 2;

    /**
     * @param layout the chips placed so far this frame
     * @param fx the face's centre x
     * @param fy the face's centre y
     * @param size the face's side
     * @param w the chip's width
     * @param h the chip's height
     * @return the chip's top-left corner, or null when no spot is free
     */
    public static int[] place(LabelLayout layout, int fx, int fy, int size, int w, int h) {
        for (int[] c : candidates(fx, fy, size, w, h)) {
            if (layout.place(c[0], c[1], c[0] + w, c[1] + h)) return c;
        }
        return null;
    }

    static List<int[]> candidates(int fx, int fy, int size, int w, int h) {
        int below = fy + size / 2 + PAD, above = fy - size / 2 - PAD - h;
        int cx = fx - w / 2, cy = fy - h / 2;
        int left = fx - size / 2 - PAD - w, right = fx + size / 2 + PAD;
        List<int[]> out = new ArrayList<>();
        out.add(new int[] {cx, below});
        out.add(new int[] {cx, above});
        out.add(new int[] {left, cy});
        out.add(new int[] {right, cy});
        int step = h + 1;
        for (int k = 1; k <= STACK; k++) {
            out.add(new int[] {cx, below + k * step});
            out.add(new int[] {cx, above - k * step});
            out.add(new int[] {right, cy + k * step});
            out.add(new int[] {left, cy - k * step});
        }
        return out;
    }

    private NameChips() {}
}
