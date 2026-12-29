package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.core.text.TextFit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** A single-font, scrollable table for screen contributions. The caller owns selection and colours. */
public final class SharedTable {
    private static final int GAP = 6;
    private static final int SCAN_LIMIT = 512;

    public enum Align {
        LEFT,
        CENTER,
        RIGHT
    }

    public enum Width {
        FIXED,
        CONTENT,
        FLEX
    }

    /** Fixed is pixels, content is its maximum pixels, flex is its positive share of spare space. */
    public record Column(String header, Align align, Width width, int size, boolean divider) {
        public Column {
            if (size < 1) throw new IllegalArgumentException("column size < 1");
        }
    }

    /** A quantitative bar next to the last cell's text. */
    public record Bar(float fraction, ColourToken colour) {
        public Bar {
            if (!Float.isFinite(fraction) || fraction < 0F || fraction > 1F)
                throw new IllegalArgumentException("bar fraction outside 0–1");
        }
    }

    /** A section spans the table; ordinary rows have one string per column. */
    public record Row(
            boolean section,
            List<String> cells,
            Map<Integer, ColourToken> colours,
            @Nullable Bar bar) {
        public Row {
            cells = List.copyOf(cells);
            colours = Map.copyOf(colours);
            if (section && bar != null) throw new IllegalArgumentException("section cannot have a bar");
        }

        public Row(boolean section, List<String> cells, Map<Integer, ColourToken> colours) {
            this(section, cells, colours, null);
        }

        public Row(boolean section, List<String> cells) {
            this(section, cells, Map.of());
        }

        public static Row values(String... cells) {
            return new Row(false, List.of(cells));
        }

        public static Row bar(Bar bar, String... cells) {
            return new Row(false, List.of(cells), Map.of(), bar);
        }

        public static Row section(String title) {
            return new Row(true, List.of(title));
        }
    }

    public record Style(ColourToken text, ColourToken header, ColourToken section, ColourToken divider) {}

    record Box(int x, int width) {}

    private final List<Column> columns;
    private final List<Row> rows;
    private final List<String> preamble;
    private final int rowHeight;
    private final Style style;

    public SharedTable(List<Column> columns, List<Row> rows, int rowHeight, Style style) {
        this(columns, rows, rowHeight, style, List.of());
    }

    public SharedTable(List<Column> columns, List<Row> rows, int rowHeight, Style style, List<String> preamble) {
        this.columns = List.copyOf(columns);
        this.rows = List.copyOf(rows);
        this.preamble = List.copyOf(preamble);
        if (columns.isEmpty() || rowHeight < 1)
            throw new IllegalArgumentException("empty columns or invalid row height");
        for (Row row : rows) {
            if (row.section() ? row.cells().size() != 1 : row.cells().size() != columns.size())
                throw new IllegalArgumentException("row does not match columns");
        }
        this.rowHeight = rowHeight;
        this.style = style;
    }

    /** A scrollable table. Keys must be unique within the screen. */
    public UiNode node(String key) {
        return new UiNode.Scroll(key, canvas(key + "/canvas"));
    }

    /** The table body for screens that already own a scroll pane. */
    public UiNode.Canvas canvas(String key) {
        long headings = preamble.size() + (hasHeader() ? 1L : 0L);
        int height = (int) Math.min(Integer.MAX_VALUE, (rows.size() + headings) * rowHeight);
        return new UiNode.Canvas(
                key, UiNode.Canvas.FILL, height, CanvasDraw.hover((p, w, h, tick, mx, my) -> draw(p, w, h, mx, my)));
    }

    private boolean hasHeader() {
        return columns.stream().anyMatch(column -> !column.header().isEmpty());
    }

    /** Optionally place a host-managed tier list to the left of the table. */
    public UiNode withList(String key, UiNode.ListView list, int listWidth) {
        if (listWidth < 0) throw new IllegalArgumentException("negative list width");
        return new UiNode.Split(list, listWidth, node(key));
    }

    List<Box> layout(int available, ToIntFunction<String> measure) {
        int n = columns.size();
        int[] widths = new int[n];
        long requested = 0;
        long weight = 0;
        for (int i = 0; i < n; i++) {
            Column c = columns.get(i);
            if (c.width() == Width.FLEX) {
                weight += c.size();
                widths[i] = 24;
                requested += widths[i];
                continue;
            }
            int w = c.size();
            if (c.width() == Width.CONTENT) {
                w = Math.min(c.size(), measure.applyAsInt(c.header()));
                for (int j = 0; j < Math.min(rows.size(), SCAN_LIMIT); j++) {
                    Row row = rows.get(j);
                    if (!row.section())
                        w = Math.max(
                                w,
                                Math.min(
                                        c.size(), measure.applyAsInt(row.cells().get(i))));
                }
            }
            widths[i] = Math.max(0, w);
            requested += widths[i];
        }
        int usable = (int) Math.max(0L, (long) available - (long) GAP * (n - 1));
        if (requested > usable) {
            long remaining = usable, total = requested;
            for (int i = 0; i < n; i++) {
                int old = widths[i];
                widths[i] = total == 0 ? 0 : (int) (remaining * old / total);
                remaining -= widths[i];
                total -= old;
            }
        } else if (weight > 0) {
            long remaining = usable - requested;
            for (int i = 0; i < n; i++)
                if (columns.get(i).width() == Width.FLEX) {
                    int share = (int) (remaining * columns.get(i).size() / weight);
                    widths[i] += share;
                    remaining -= share;
                    weight -= columns.get(i).size();
                }
        }
        List<Box> result = new ArrayList<>(n);
        int x = 0;
        for (int w : widths) {
            result.add(new Box(x, w));
            x += w + GAP;
        }
        return result;
    }

    void draw(Painter p, int width, int height, int mouseX, int mouseY) {
        List<Box> boxes = layout(Math.max(0, width), s -> p.width(Component.literal(s)));
        Box full = new Box(0, Math.max(0, width));
        for (int i = 0; i < preamble.size(); i++)
            cell(p, preamble.get(i), full, i * rowHeight, Align.LEFT, style.section(), mouseX, mouseY);
        int headerY = preamble.size() * rowHeight;
        int rowsY = headerY;
        if (hasHeader()) {
            for (int i = 0; i < columns.size(); i++) {
                Column c = columns.get(i);
                cell(p, c.header(), boxes.get(i), headerY, c.align(), style.header(), mouseX, mouseY);
            }
            rowsY += rowHeight;
        }
        int last = Math.min(rows.size(), Math.max(0, height / rowHeight));
        for (int r = 0; r < last; r++) {
            int y = rowsY + r * rowHeight;
            if (y >= height) break;
            Row row = rows.get(r);
            if (row.section()) cell(p, row.cells().getFirst(), full, y, Align.LEFT, style.section(), mouseX, mouseY);
            else
                for (int i = 0; i < columns.size(); i++) {
                    Box box = boxes.get(i);
                    if (i > 0 && columns.get(i).divider() && box.x() - GAP / 2 < width)
                        p.text(Component.literal("|"), box.x() - GAP / 2, y, style.divider());
                    String value = row.cells().get(i);
                    if (i == columns.size() - 1 && row.bar() != null) box = barCell(p, value, box, y, row.bar());
                    cell(
                            p,
                            value,
                            box,
                            y,
                            columns.get(i).align(),
                            row.colours().getOrDefault(i, style.text()),
                            mouseX,
                            mouseY);
                }
        }
    }

    /** Reserve room for the label first so percentages stay readable when the pane is narrow. */
    private Box barCell(Painter p, String value, Box box, int y, Bar bar) {
        int valueWidth = p.width(Component.literal(value));
        int barWidth = Math.min(box.width() * 2 / 3, box.width() - valueWidth - GAP);
        if (barWidth < 4) return box;
        int barX = box.x() + box.width() - barWidth;
        int barHeight = Math.min(rowHeight, 7);
        int barY = y + (rowHeight - barHeight) / 2;
        p.fill(barX, barY, barWidth, barHeight, CoreTokens.SCRIM_50);
        int fill = Math.round(barWidth * bar.fraction());
        if (fill > 0) p.fill(barX, barY, fill, barHeight, bar.colour());
        return new Box(box.x(), box.width() - barWidth - GAP);
    }

    private void cell(Painter p, String value, Box box, int y, Align align, ColourToken colour, int mx, int my) {
        if (box.width() <= 0) return;
        var fit = TextFit.trim(value, box.width(), s -> p.width(Component.literal(s)));
        int textWidth = p.width(Component.literal(fit.text()));
        int x = box.x()
                + switch (align) {
                    case LEFT -> 0;
                    case CENTER -> (box.width() - textWidth) / 2;
                    case RIGHT -> box.width() - textWidth;
                };
        p.pushClip(box.x(), y, box.width(), rowHeight);
        p.text(Component.literal(fit.text()), x, y, colour);
        p.popClip();
        if (fit.cut() && mx >= box.x() && mx < box.x() + box.width() && my >= y && my < y + rowHeight)
            p.hoverTooltip(List.of(Component.literal(value)), mx, my);
    }
}
