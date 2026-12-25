package com.drtheory.companion.feature.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Where the detail pane puts its text (pure, no Minecraft): the label of each line at the left and the value columns right-aligned,
 * the last touching the pane's edge. The columns line up across every table: the k-th column from the right is as wide as its
 * widest cell over all lines with two or more columns, plus a {@link #GAP}, and a {@code |} divider sits in the gap before each
 * column (the first one between the label and the values). A one-value line ("Started", "Biggest hit") is right-aligned at the edge
 * and does not widen the tables. The label has the room left of its first column, less a gap. A heading whose label would run into
 * its column titles puts the titles on their own line under the label; any other label that is too long is cut with an ellipsis.
 */
final class DetailColumns {

    /** The least space between two columns and between a label and the first column, in pixels. */
    static final int GAP = 6;

    /** One cell: its text and the x of its right edge. */
    record Cell(String text, int right) {}

    /** One drawn line: the label (cut to fit, may be empty), its cells and the x of each {@code |} divider. */
    record Row(String label, List<Cell> cells, List<Integer> dividers) {}

    private DetailColumns() {}

    /** The lines to draw for {@code lines} in a pane whose value columns end at {@code edge}; a wrapped heading is two rows. */
    static List<Row> layout(ToIntFunction<String> width, List<String[]> lines, int edge) {
        int cols = 0;
        for (String[] l : lines) if (l.length > 2) cols = Math.max(cols, l.length - 1);
        int[] colW = new int[Math.max(1, cols)];
        for (String[] l : lines)
            if (l.length > 2)
                for (int c = 1; c < l.length; c++)
                    if (l[c] != null) colW[l.length - 1 - c] = Math.max(colW[l.length - 1 - c], width.applyAsInt(l[c]));
        int[] rights = new int[colW.length];
        int x = edge;
        for (int k = 0; k < colW.length; k++) {
            rights[k] = x;
            x -= colW[k] + GAP;
        }
        List<Row> rows = new ArrayList<>();
        for (String[] l : lines) {
            int n = l.length - 1;
            List<Cell> cells = new ArrayList<>();
            List<Integer> dividers = new ArrayList<>();
            int first = Integer.MAX_VALUE;
            for (int c = 1; c < l.length; c++) {
                int k = n - c;
                int left = rights[k] - (n == 1 ? width.applyAsInt(l[c] == null ? "" : l[c]) : colW[k]);
                first = Math.min(first, left);
                dividers.add(left - GAP / 2);
                if (l[c] != null && !l[c].isEmpty()) cells.add(new Cell(l[c], rights[k]));
            }
            if (cells.isEmpty()) {
                rows.add(new Row(l[0], cells, List.of()));
                continue;
            }
            int room = first - GAP;
            if (width.applyAsInt(l[0]) <= room) rows.add(new Row(l[0], cells, dividers));
            else if (allTitles(l)) {
                rows.add(new Row(l[0], List.of(), List.of()));
                rows.add(new Row("", cells, dividers));
            } else rows.add(new Row(cut(width, l[0], room), cells, dividers));
        }
        return rows;
    }

    /** Whether every cell of the line is a column title (the headings write them in grey, {@code §7}). */
    private static boolean allTitles(String[] l) {
        for (int c = 1; c < l.length; c++) if (l[c] != null && !l[c].isEmpty() && !l[c].startsWith("§7")) return false;
        return true;
    }

    /** {@code text} cut to at most {@code max} pixels, ending in "..." when it was cut (empty when not even that fits). */
    static String cut(ToIntFunction<String> width, String text, int max) {
        if (width.applyAsInt(text) <= max) return text;
        String s = text;
        while (!s.isEmpty() && width.applyAsInt(s + "...") > max) s = s.substring(0, s.length() - 1);
        if (s.endsWith("§")) s = s.substring(0, s.length() - 1);
        return width.applyAsInt(s + "...") <= max ? s + "..." : "";
    }
}
