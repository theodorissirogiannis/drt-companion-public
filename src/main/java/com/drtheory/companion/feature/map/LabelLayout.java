package com.drtheory.companion.feature.map;

import java.util.Arrays;

/**
 * Keeps map labels (and icons) from piling on top of each other: a frame offers its boxes in priority order and each one
 * is placed only when it does not touch a box placed before. Pure (no Minecraft types); one instance is reused per frame
 * ({@link #clear}). A box is {@code [x0, x1) x [y0, y1)} in screen pixels; {@code gap} px of air are kept around placed boxes.
 */
public final class LabelLayout {

    private double[] boxes = new double[64]; // x0, y0, x1, y1 per box
    private int n;
    private final int gap;

    public LabelLayout(int gap) {
        this.gap = gap;
    }

    public void clear() {
        n = 0;
    }

    public int size() {
        return n / 4;
    }

    /** Whether the box touches no placed box (nothing is recorded). */
    public boolean free(double x0, double y0, double x1, double y1) {
        for (int i = 0; i < n; i += 4) {
            if (x0 < boxes[i + 2] + gap && x1 > boxes[i] - gap && y0 < boxes[i + 3] + gap && y1 > boxes[i + 1] - gap)
                return false;
        }
        return true;
    }

    /** Records the box when it is free; returns whether it was placed. */
    public boolean place(double x0, double y0, double x1, double y1) {
        if (!free(x0, y0, x1, y1)) return false;
        add(x0, y0, x1, y1);
        return true;
    }

    /** Records the box whether or not it is free (something that must be drawn anyway, e.g. the hovered one); always true. */
    public boolean add(double x0, double y0, double x1, double y1) {
        if (n + 4 > boxes.length) boxes = Arrays.copyOf(boxes, boxes.length * 2);
        boxes[n++] = x0;
        boxes[n++] = y0;
        boxes[n++] = x1;
        boxes[n++] = y1;
        return true;
    }
}
