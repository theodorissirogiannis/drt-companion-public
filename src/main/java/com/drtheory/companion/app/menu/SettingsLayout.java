package com.drtheory.companion.app.menu;

import com.drtheory.companion.app.menu.SettingsTable.Category;
import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.feature.debug.DebugSessions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** The Settings screen's measures and row lists, without drawing: tab fitting, row heights, folding, hit-testing. */
final class SettingsLayout {

    static final int HEAD_H = 13, ITEM_H = 21, CELL_H = 12;

    /** List area: below the title and the tabs. */
    static final int TOP = 40;

    /** The window width and the tab padding and gap that make every tab fit. */
    record TabFit(int pw, int tabPad, int tabGap) {}

    private SettingsLayout() {}

    /**
     * Wide enough for every tab; still too narrow (small screen / big GUI scale): the tab padding and gaps tighten so the row
     * never overflows.
     *
     * @param screenW the screen's width
     * @param titleWidths the tab titles' text widths
     */
    static TabFit fitTabs(int screenW, int[] titleWidths) {
        int tabsAt16 = 20;
        for (int w : titleWidths) tabsAt16 += w + 16 + 4;
        int pw = Math.min(screenW - 20, Math.max(380, tabsAt16 + 8));
        int tabPad = 16, tabGap = 4;
        int textW = 0;
        for (int w : titleWidths) textW += w;
        int n = titleWidths.length;
        while ((textW + n * tabPad + (n - 1) * tabGap > pw - 20) && (tabPad > 8 || tabGap > 1)) {
            if (tabPad > 8) tabPad--;
            else tabGap--;
        }
        return new TabFit(pw, tabPad, tabGap);
    }

    /** The index of the tab at {@code mx}, or -1; the tabs start at {@code x0} and each is its title width plus the padding wide. */
    static int tabIndexAt(double mx, int x0, int[] titleWidths, int tabPad, int tabGap) {
        int x = x0;
        for (int i = 0; i < titleWidths.length; i++) {
            int w = titleWidths[i] + tabPad;
            if (mx >= x && mx < x + w) return i;
            x += w + tabGap;
        }
        return -1;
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
                        || r.kind() == 4
                        || r.kind() == 5
                        || r.kind() == 8
                        || r.kind() == 9
                        || r.kind() == 10
                        || r.kind() == 11
                        || r.kind() == 12
                        || r.kind() == 14
                        || r.kind() == 17
                        || r.kind() == 18
                        || r.kind() == 19
                        || r.kind() == 20
                        || r.kind() == 21
                        || r.kind() == 22
                        || r.kind() == 23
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
        int base = rowH(r);
        if (base != ITEM_H || r.desc() == null) return base;
        return base + Math.max(0, descLines(r.desc(), pw, width).size() - 1) * DESC_LINE_H;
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
            boolean shown = r.kind() == 0 || r.kind() == 4 || group == null || !folded.test(group);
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
