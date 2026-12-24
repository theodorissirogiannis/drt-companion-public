package com.drtheory.companion.app.menu;

import com.drtheory.companion.app.menu.SettingsTable.Category;
import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.diag.debug.DebugSessions;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.core.wipe.Wipe;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** The Settings screen's measures and row lists, without drawing: the tab list, row heights, folding, hit-testing. */
final class SettingsLayout {

    static final int HEAD_H = 13, ITEM_H = 21, CELL_H = 12;

    /** List area: below the title and the tabs. */
    static final int TOP = 40;

    /** The height of one tab in the vertical list. */
    static final int TAB_H = 14;

    /** The tab column's top below the window's top, and its width limits. */
    static final int TAB_TOP = 20, TAB_PAD = 26, TAB_MIN_W = 90, TAB_MAX_W = 170;

    private SettingsLayout() {}

    /**
     * The tabs top to bottom: Modules first (the one place that switches a module), then the module tabs in the order they are
     * given, then Wipes and Diagnostics last.
     */
    static List<Category> tabOrder(List<Category> cats) {
        List<Category> out = new ArrayList<>();
        for (Category c : cats) if (c.id().equals("modules")) out.add(c);
        for (Category c : cats) if (!isFirst(c) && !isLast(c)) out.add(c);
        for (String id : List.of("wipes", "diagnostics")) for (Category c : cats) if (c.id().equals(id)) out.add(c);
        return out;
    }

    private static boolean isFirst(Category c) {
        return c.id().equals("modules");
    }

    private static boolean isLast(Category c) {
        return c.id().equals("wipes") || c.id().equals("diagnostics");
    }

    /** The tab column's width: the widest title plus the padding, between {@link #TAB_MIN_W} and {@link #TAB_MAX_W}. */
    static int tabColumnW(int[] titleWidths) {
        int widest = 0;
        for (int w : titleWidths) widest = Math.max(widest, w);
        return Math.max(TAB_MIN_W, Math.min(TAB_MAX_W, widest + TAB_PAD));
    }

    /** How many tabs fit in a column {@code viewH} high. */
    static int tabsVisible(int viewH) {
        return Math.max(1, viewH / TAB_H);
    }

    /** The first tab shown, kept so the list never scrolls past its last tab. */
    static int clampTabScroll(int scroll, int count, int viewH) {
        return Math.max(0, Math.min(scroll, Math.max(0, count - tabsVisible(viewH))));
    }

    /**
     * The index (in the full tab list) of the tab under the mouse, or -1: the column starts at {@code x0}, {@code y0}, is {@code colW}
     * wide and {@code viewH} high, and its first shown tab is {@code scroll}.
     */
    static int tabIndexAt(double mx, double my, int x0, int y0, int colW, int viewH, int scroll, int count) {
        if (mx < x0 || mx >= x0 + colW || my < y0 || my >= y0 + viewH) return -1;
        int shown = (int) ((my - y0) / TAB_H);
        int i = scroll + shown;
        return shown >= tabsVisible(viewH) || i >= count ? -1 : i;
    }

    /** Whether {@code mx} is on the right half of a stepper value drawn right-aligned at {@code px + pw - 14}. */
    static boolean onUpSide(double mx, int px, int pw, int textWidth) {
        return onUpHalf(mx, px + pw - 14 - textWidth, textWidth);
    }

    /** Whether {@code mx} is on the right half of a stepper value painted from {@code left}, {@code width} wide. */
    static boolean onUpHalf(double mx, int left, int width) {
        return mx >= left + width / 2.0;
    }

    static int rowH(Row r) {
        return r.kind() == 1
                        || r.kind() == 10
                        || r.kind() == 24
                        || r.kind() == SettingsTable.ISSUE
                        || r.kind() == SettingsTable.BUG_REPORT
                        || r.kind() == SettingsTable.DIAG_ACTION
                        || r.kind() == SettingsTable.VERBOSE
                        || r.kind() == SettingsTable.MOVE_HUD
                        || SettingsTable.entryKind(r.kind())
                ? ITEM_H
                : r.kind() == 6 || r.kind() == 7 || r.kind() == 15 || r.kind() == 16
                        ? CELL_H
                        : r.kind() == 0 ? HEAD_H : CELL_H;
    }

    /** The description is drawn at this scale under the label, one line every {@link #DESC_LINE_H} px. */
    static final float DESC_SCALE = 0.75F;

    static final int DESC_LINE_H = 7;

    /** Room left of the description's start (26 px in) and right of its end (14 px), inside the window of width {@code pw}. */
    private static int descRoom(int pw) {
        return Math.max(40, pw - 26 - 14);
    }

    /**
     * The description of a row as lines that fit the window: the description is drawn at {@link #DESC_SCALE}, so it is wrapped at the
     * window's room divided by the scale. No description gives no lines.
     *
     * @param width the text width function at scale 1 ({@code font::width})
     */
    static List<String> descLines(String desc, int pw, ToIntFunction<String> width) {
        return TextFit.wrap(desc, (int) (descRoom(pw) / DESC_SCALE), width);
    }

    /** A row's height with its description wrapped to the window: the base height plus a line for each line after the first. */
    static int rowH(Row r, int pw, ToIntFunction<String> width) {
        if (r.kind() == SettingsTable.THEME_CARDS)
            return ThemeTab.cardsHeight(
                    ThemeTab.group(r.key().equals("darkCards")).size(), pw);
        if (r.kind() == SettingsTable.THEME_PREVIEW) return ThemeRows.PREVIEW_H;
        if (r.kind() == SettingsTable.THEME_HUE) return ThemeRows.HUE_H;
        int base = rowH(r);
        String desc = r.kind() == 24 ? SettingsRowPainter.moduleDesc(r) : r.desc();
        if (base != ITEM_H || desc == null) return base;
        return base + Math.max(0, descLines(desc, pw - moduleIndent(r), width).size() - 1) * DESC_LINE_H;
    }

    /** How far a module row is indented: its sub-modules sit under their parent. */
    static int moduleIndent(Row r) {
        return r.kind() == 24 && r.section() != null ? 14 : 0;
    }

    /** {index of the row under the mouse, or -1}: rows from {@code scroll}, the first at {@code top}, none past {@code bottom}. */
    static int rowAt(List<Row> rows, int scroll, int top, int bottom, double my) {
        return rowAt(rows, scroll, top, bottom, my, 0, null);
    }

    /** As above with the rows' heights measured for the window width {@code pw} ({@code width} null: descriptions on one line). */
    static int rowAt(List<Row> rows, int scroll, int top, int bottom, double my, int pw, ToIntFunction<String> width) {
        int y = top;
        for (int i = scroll; i < rows.size(); i++) {
            int h = width == null ? rowH(rows.get(i)) : rowH(rows.get(i), pw, width);
            if (y + h > bottom) break;
            if (my >= y && my < y + h) return i;
            y += h;
        }
        return -1;
    }

    /** The rows a tab shows: those of the folded groups ({@code folded} says by group name) left out, and the debug sessions after the prune button of Debug. */
    static List<Row> visibleRows(String tab, Category c, Predicate<String> folded, List<DebugSessions.Info> sessions) {
        return visibleRows(tab, c, folded, sessions, List.of());
    }

    /** As above, with the wipes listed after the status line of the Wipes tab. */
    static List<Row> visibleRows(
            String tab, Category c, Predicate<String> folded, List<DebugSessions.Info> sessions, List<Wipe> wipes) {
        List<Row> rows = new ArrayList<>();
        String group = null;
        for (Row r : c.rows()) {
            if (r.kind() == 0) group = r.key();
            boolean shown = r.kind() == 0 || group == null || !folded.test(group);
            if (shown) rows.add(r);
            if (shown && tab.equals("wipes") && r.key().equals("wipeStatus")) {
                for (Wipe w : wipes) rows.add(new Row(15, w.id(), w.name(), null, null));
                if (wipes.isEmpty())
                    rows.add(new Row(7, "wipesNone", Lang.get("drtcompanion.menu.wipes.none"), null, null));
            }
            if (shown && tab.equals("debug") && r.key().equals("debugPruneNow")) {
                rows.add(new Row(7, "usage", "", null, null));
                for (DebugSessions.Info i : sessions) rows.add(new Row(6, i.name(), null, null, null));
                if (sessions.isEmpty())
                    rows.add(new Row(7, "none", Lang.get("drtcompanion.menu.sessions.none"), null, null));
            }
        }
        return rows;
    }

    static int clampScroll(int scroll, int rowCount) {
        return Math.max(0, Math.min(scroll, Math.max(0, rowCount - 1)));
    }

    /** "12 min", "1 h 5 min", "40 s"; "—" when the end is unknown. */
    static String duration(DebugSessions.Info i, boolean active, long now) {
        long end = active ? now : i.endMs();
        if (end <= 0) return "—";
        long s = Math.max(0, (end - i.startMs()) / 1000L);
        if (s < 60) return Lang.get("drtcompanion.menu.sec", s);
        if (s < 3600) return Lang.get("drtcompanion.menu.min", s / 60);
        return Lang.get("drtcompanion.menu.hourMin", s / 3600, (s % 3600) / 60);
    }
}
