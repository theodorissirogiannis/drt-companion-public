package com.drtheory.companion.feature.hud;

/**
 * Where the icons of the HP / XP frame sit: DR's status effects and ailments in rows of {@link #PER_ROW} directly under the frame's
 * HP / XP bars, the first row nearest them; each icon has its seconds (or value) beside it. The "Class · Alignment" header line is
 * always drawn at the frame's top and nothing sits above the frame; the full-width rows (hunger, buffs, passives, profession) stack
 * below the last icon row. Pure maths.
 */
public final class IconLayout {

    /** Icons to an icon row. */
    static final int PER_ROW = 6;

    /** An icon cell's width under the frame and in the rows: a sixth of the frame, icon and its seconds. */
    public static final int CELL_W = UnitFrame.FRAME_W / PER_ROW;

    /** The step from one icon row to the next, px. */
    static final int ROW_H = 11;

    /** The icon's width inside a cell, px. */
    public static final int ICON_W = 9;

    /** The largest and the smallest scale of the seconds beside an icon. */
    static final float TEXT_MAX = 0.55F, TEXT_MIN = 0.35F;

    private IconLayout() {}

    /** Where an icon sits: {@code row} 0 is the nearest the HP / XP bars, higher rows are stacked below it; {@code col} counts from the left. */
    public record Slot(int row, int col) {}

    /** The icon rows {@code n} icons fill at {@code perRow} to a row. */
    static int rows(int n, int perRow) {
        return n <= 0 ? 0 : (n + perRow - 1) / perRow;
    }

    /** The slot of icon {@code i} (0-based, reading order). */
    public static Slot slot(int i) {
        return new Slot(i / PER_ROW, i % PER_ROW);
    }

    /** The room {@code n} icons take under the frame's bars, which the full-width rows below them are pushed down by. */
    public static int iconsHeight(int n) {
        return rows(n, PER_ROW) * ROW_H;
    }

    /** The y of an icon row's top for icon rows starting at {@code top}: row 0 is at {@code top}, each next row one step lower. */
    public static int rowY(int top, int row) {
        return top + row * ROW_H;
    }

    /**
     * The scale of the seconds beside an icon: normal size when it fits the cell, smaller (down to {@link #TEXT_MIN}) when it does
     * not. {@code textWidth} is the text's width at scale 1. Never so wide that icon and text pass the cell.
     */
    public static float textScale(int cellW, int textWidth) {
        if (textWidth <= 0) return TEXT_MAX;
        float fit = (cellW - ICON_W - 1) / (float) textWidth;
        return Math.max(TEXT_MIN, Math.min(TEXT_MAX, fit));
    }

    /** The seconds as an icon label: "45", "1:05" from a minute up, "" when none. */
    public static String seconds(long secs) {
        if (secs < 0) return "";
        if (secs < 60) return Long.toString(secs);
        long m = secs / 60;
        return m + ":" + (secs % 60 < 10 ? "0" : "") + secs % 60;
    }
}
