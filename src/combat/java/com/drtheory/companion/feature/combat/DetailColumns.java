package com.drtheory.companion.feature.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Where the detail pane puts its text (pure, no Minecraft): the label of each line at the left and the value columns right-aligned,
 * the last touching the pane's edge. Each column is as wide as its widest cell over the lines of its table (a heading with titles and the lines after it with as many
 * columns), plus a {@link #GAP}; the label has the
 * room left of the first cell, less a gap. A heading whose label would run into its column titles puts the titles on their own line
 * under the label; any other label that is too long is cut with an ellipsis.
 */
final class DetailColumns {

    /** The least space between two columns and between a label and the first column, in pixels. */
    static final int GAP = 6;

    /** One cell: its text and the x of its right edge. */
    record Cell(String text, int right) {}

    /** One drawn line: the label (cut to fit, may be empty) and its cells. */
    record Row(String label, List<Cell> cells) {}

    private DetailColumns() {}

    /** The lines to draw for {@code lines} in a pane whose value columns end at {@code edge}; a wrapped heading is two rows. */
    static List<Row> layout(ToIntFunction<String> width, List<String[]> lines, int edge) {
        List<Row> rows = new ArrayList<>();
        int from = 0;
        while (from < lines.size()) {
            int to = blockEnd(lines, from);
            layoutBlock(width, lines.subList(from, to), edge, rows);
            from = to;
        }
        return rows;
    }

    /**
     * The end (exclusive) of the table that starts at {@code from}: the lines with as many columns as its first, up to the next
     * heading with titles or line of another column count. Each table gets its own column widths, so a wide cell of one table
     * does not push another's columns left.
     */
    private static int blockEnd(List<String[]> lines, int from) {
        int n = lines.get(from).length;
        int i = from + 1;
        while (i < lines.size() && lines.get(i).length == n && n > 1 && !allTitles(lines.get(i))) i++;
        return i;
    }

    private static void layoutBlock(ToIntFunction<String> width, List<String[]> lines, int edge, List<Row> rows) {
        int cols = 0;
        for (String[] l : lines) cols = Math.max(cols, l.length - 1);
        int[] colW = new int[cols];
        for (String[] l : lines)
            for (int c = 1; c < l.length; c++)
                if (l[c] != null) colW[l.length - 1 - c] = Math.max(colW[l.length - 1 - c], width.applyAsInt(l[c]));
        int[] rights = new int[cols];
        int x = edge;
        for (int k = 0; k < cols; k++) {
            rights[k] = x;
            x -= colW[k] + GAP;
        }
        for (String[] l : lines) {
            List<Cell> cells = new ArrayList<>();
            int first = Integer.MAX_VALUE;
            for (int c = 1; c < l.length; c++) {
                if (l[c] == null || l[c].isEmpty()) continue;
                int right = rights[l.length - 1 - c];
                cells.add(new Cell(l[c], right));
                first = Math.min(first, right - width.applyAsInt(l[c]));
            }
            if (cells.isEmpty()) {
                rows.add(new Row(l[0], cells));
                continue;
            }
            int room = first - GAP;
            if (width.applyAsInt(l[0]) <= room) rows.add(new Row(l[0], cells));
            else if (allTitles(l)) {
                rows.add(new Row(l[0], List.of()));
                rows.add(new Row("", cells));
            } else rows.add(new Row(cut(width, l[0], room), cells));
        }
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
