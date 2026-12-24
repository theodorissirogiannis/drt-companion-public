package com.drtheory.companion.core.text;

import java.util.function.IntBinaryOperator;

/**
 * The opaque part of one bitmap glyph (pure): the box of the pixels with alpha above 0 in the glyph's cell, in cell pixels. DR's
 * button frames are bitmap glyphs whose cell is larger than the art (and the fonts {@code menu_1..8} shift the same art), so the
 * rectangle a frame really covers on screen is this box scaled into where the glyph's cell is drawn.
 *
 * @param cellW the cell's width in px
 * @param cellH the cell's height in px
 * @param minX first opaque column
 * @param minY first opaque row
 * @param maxX one past the last opaque column
 * @param maxY one past the last opaque row
 */
public record GlyphBounds(int cellW, int cellH, int minX, int minY, int maxX, int maxY) {

    /** The bounds of a {@code cellW} x {@code cellH} cell whose pixel (x, y) has the alpha {@code alpha(x, y)}; empty when it is all clear. */
    public static GlyphBounds of(int cellW, int cellH, IntBinaryOperator alpha) {
        int x0 = cellW, y0 = cellH, x1 = 0, y1 = 0;
        for (int y = 0; y < cellH; y++)
            for (int x = 0; x < cellW; x++)
                if (alpha.applyAsInt(x, y) != 0) {
                    x0 = Math.min(x0, x);
                    y0 = Math.min(y0, y);
                    x1 = Math.max(x1, x + 1);
                    y1 = Math.max(y1, y + 1);
                }
        return x1 == 0 ? new GlyphBounds(cellW, cellH, 0, 0, 0, 0) : new GlyphBounds(cellW, cellH, x0, y0, x1, y1);
    }

    /** Whether the glyph draws nothing. */
    public boolean empty() {
        return maxX <= minX || maxY <= minY || cellW <= 0 || cellH <= 0;
    }

    /** The opaque rectangle on screen of a glyph whose whole cell is drawn at {@code cell}; the cell itself when this is empty. */
    public DialogButtons.Drawn opaque(DialogButtons.Drawn cell) {
        if (empty()) return cell;
        return scaled(cell, minX, minY, maxX, maxY);
    }

    private DialogButtons.Drawn scaled(DialogButtons.Drawn cell, int x0, int y0, int x1, int y1) {
        float sx = (cell.right() - cell.left()) / cellW, sy = (cell.bottom() - cell.top()) / cellH;
        return new DialogButtons.Drawn(
                cell.left() + x0 * sx, cell.top() + y0 * sy, cell.left() + x1 * sx, cell.top() + y1 * sy);
    }
}
