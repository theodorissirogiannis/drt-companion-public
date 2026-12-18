package com.drtheory.companion.ui;

import com.drtheory.companion.core.io.Lang;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * The DRT window's title and tabs. The main menu shows "DRT COMPANION  Welcome  Changelog  Patch notes"; the module screens
 * (opened from the "Module menus" button, which goes straight to the last-used one) show "Runs  Augments  Orbing  Shops  Map  Combat (Beta)  Dry". Add a tab to {@code TABS} with its group.
 */
public final class MainTabs {

    private static final String MAIN = "main", MODULE = "module";

    /** Tab id, lang key of its label and group, in display order within each group. */
    private static final String[][] TABS = {
        {"welcome", "drtcompanion.tab.welcome", MAIN},
        {"changelog", "drtcompanion.tab.changelog", MAIN},
        {"patchnotes", "drtcompanion.tab.patchnotes", MAIN},
        {"runs", "drtcompanion.tab.runs", MODULE},
        {"augments", "drtcompanion.tab.augments", MODULE},
        {"orbing", "drtcompanion.tab.orbing", MODULE},
        {"shops", "drtcompanion.tab.shops", MODULE},
        {"map", "drtcompanion.tab.map", MODULE},
        {"combat", "drtcompanion.tab.combat", MODULE},
        {"dry", "drtcompanion.tab.dry", MODULE}
    };

    /** The tabs that are shown only while their switch is on, by tab id (the composition root registers them). */
    private static final Map<String, BooleanSupplier> SHOWN_WHEN = new HashMap<>();

    /** Shows the tab {@code id} only while {@code shown} says so (a tab with no entry is always shown). */
    public static void shownWhen(String id, BooleanSupplier shown) {
        SHOWN_WHEN.put(id, shown);
    }

    private static boolean shown(String id) {
        BooleanSupplier s = SHOWN_WHEN.get(id);
        return s == null || s.getAsBoolean();
    }

    /** The tab ids, left to right. */
    static List<String> tabIds() {
        return Arrays.stream(TABS).map(t -> t[0]).toList();
    }

    private static String[][] group(String group) {
        return Arrays.stream(TABS)
                .filter(t -> t[2].equals(group) && shown(t[0]))
                .map(t -> new String[] {t[0], Lang.get(t[1]), t[2]})
                .toArray(String[][]::new);
    }

    private static String[][] groupOf(String active) {
        for (String[] t : TABS) if (t[0].equals(active)) return group(t[2]);
        return group(MAIN);
    }

    private static String lastModule = "runs";

    /** The module tab shown last (Runs until one is): where the "Module menus" button goes. */
    public static String lastModule() {
        return shown(lastModule) ? lastModule : "runs";
    }

    /** The module screens' ids and labels, in order. */
    public static List<String[]> modules() {
        return Arrays.stream(group(MODULE)).map(t -> new String[] {t[0], t[1]}).toList();
    }

    /** A new screen for tab {@code id}, or null when none is registered. */
    public static Screen screen(String id) {
        Supplier<Screen> open = OPENERS.get(id);
        return open == null ? null : open.get();
    }

    private static final int TX = 112;

    /** What each tab opens, by tab id; the composition root registers them (the tabs live in different features). */
    private static final Map<String, Supplier<Screen>> OPENERS = new HashMap<>();

    /** Makes the tab {@code id} open the screen {@code screen} builds. */
    public static void opens(String id, Supplier<Screen> screen) {
        OPENERS.put(id, screen);
    }

    /** The tab ids that open something (the wiring test). */
    public static java.util.Set<String> openers() {
        return new java.util.TreeSet<>(OPENERS.keySet());
    }

    /** Short labels for narrow windows, by tab id; a tab without one keeps its name. */
    private static final List<String> HAS_SHORT = List.of("welcome", "augments", "orbing", "changelog", "patchnotes");

    /** The short label of a tab ({@code drtcompanion.tab.<id>.short}) or its name. */
    private static String shortLabel(String id, String name) {
        return HAS_SHORT.contains(id) ? Lang.get("drtcompanion.tab." + id + ".short") : name;
    }

    /** Padding on each side of a tab label and the gap between tabs, widest first; the first that fits is used. */
    private static final int[][] SPACINGS = {{6, 4}, {4, 3}, {3, 2}, {2, 1}};

    /** One tab's place: {@code x} and {@code w} in pixels, the {@code label} shown ({@code pad} each side). */
    public record Slot(String id, String label, int x, int w, int pad) {}

    /**
     * The window width the tab row is laid out for. The module windows differ in width (Runs 780, Shops 640, the others 600), and a row
     * laid out for each would show other labels on each tab; every window gets the row of a window of at most this width, so the bar is the
     * same on every tab and the wider windows just have room to spare.
     */
    static final int BAR_W = 600;

    /** Where the tab row ends: just left of the top-right buttons (of a window no wider than {@link #BAR_W}). */
    static int rowEnd(int px, int pw) {
        return px + MenuButtons.leftEdge(0, Math.min(pw, BAR_W)) - 6;
    }

    /** The tabs with their full labels between {@code from} and {@code to} at the widest spacing that fits, or null when none does. */
    static List<Slot> fullLabels(
            java.util.function.ToIntFunction<String> textWidth, String[][] tabs, int from, int to) {
        for (int[] sp : SPACINGS) {
            List<Slot> row = pack(textWidth, tabs, from, sp[0], sp[1], false);
            if (end(row) <= to) return row;
        }
        return null;
    }

    /**
     * The row for a window at {@code px} (pure). Full labels whenever they fit: first beside the title, else with the title left out (the
     * title is drawn only when the first tab starts right of it); short labels only when the full ones do not fit even then.
     */
    static List<Slot> rowFor(java.util.function.ToIntFunction<String> textWidth, String[][] tabs, int px, int pw) {
        int to = rowEnd(px, pw);
        List<Slot> row = fullLabels(textWidth, tabs, px + TX, to);
        if (row == null) row = fullLabels(textWidth, tabs, px + 8, to);
        return row != null ? row : layout(textWidth, tabs, px + 8, to);
    }

    /**
     * Lays the tabs out between {@code from} and {@code to} (pure): full labels with the widest spacing that fits, then
     * short labels, then equal slots. The slots never overlap and the last one ends at or before {@code to}.
     */
    static List<Slot> layout(java.util.function.ToIntFunction<String> textWidth, String[][] tabs, int from, int to) {
        for (boolean shortLabels : new boolean[] {false, true}) {
            for (int[] sp : SPACINGS) {
                List<Slot> row = pack(textWidth, tabs, from, sp[0], sp[1], shortLabels);
                if (end(row) <= to) return row;
            }
        }
        int n = tabs.length, gap = 1, w = Math.max(1, (to - from - gap * (n - 1)) / n);
        List<Slot> row = new java.util.ArrayList<>();
        int x = from;
        for (String[] t : tabs) {
            row.add(new Slot(t[0], shortLabel(t[0], t[1]), x, w, 1));
            x += w + gap;
        }
        return row;
    }

    private static List<Slot> pack(
            java.util.function.ToIntFunction<String> textWidth,
            String[][] tabs,
            int from,
            int pad,
            int gap,
            boolean shortLabels) {
        List<Slot> row = new java.util.ArrayList<>();
        int x = from;
        for (String[] t : tabs) {
            String label = shortLabels ? shortLabel(t[0], t[1]) : t[1];
            int w = textWidth.applyAsInt(label) + 2 * pad;
            row.add(new Slot(t[0], label, x, w, pad));
            x += w + gap;
        }
        return row;
    }

    private static int end(List<Slot> row) {
        Slot last = row.get(row.size() - 1);
        return last.x() + last.w();
    }

    /** The row for a window at {@code px} with width {@code pw}; the title makes room unless the tabs need its space. */
    private static List<Slot> row(Font font, int px, int pw, String active) {
        return rowFor(font::width, groupOf(active), px, pw);
    }

    public static void draw(GuiGraphicsExtractor g, Font font, int px, int py, int pw, String active, int mx, int my) {
        if (isModule(active)) lastModule = active;
        List<Slot> row = row(font, px, pw, active);
        if (row.get(0).x() >= px + TX)
            g.text(font, Lang.get("drtcompanion.menuTitle.drtCompanion"), px + 10, py + 8, Theme.VALUE, true);
        String hover = at(font, px, py, pw, active, mx, my);
        for (Slot t : row) {
            boolean sel = t.id().equals(active);
            int x = t.x(), w = t.w();
            g.fill(x, py + 5, x + w, py + 19, sel ? Theme.ROW : t.id().equals(hover) ? Theme.HOVER_STRONG : 0x40141923);
            if (sel) g.fill(x, py + 17, x + w, py + 19, Theme.ACCENT);
            String text = font.width(t.label()) <= w - 2 * t.pad()
                    ? t.label()
                    : FitText.cut(font, t.label(), Math.max(1, w - 2 * t.pad()));
            g.text(font, text, x + t.pad(), py + 8, sel ? 0xFFFFFFFF : 0xFFA0A8B8, false);
        }
    }

    /** Tab id under the mouse, or null. */
    static String at(Font font, int px, int py, int pw, String active, double mx, double my) {
        if (my < py + 5 || my >= py + 19) return null;
        for (Slot t : row(font, px, pw, active)) if (mx >= t.x() && mx < t.x() + t.w()) return t.id();
        return null;
    }

    /** Switches to the tab under the mouse when it isn't the active one; true when the click hit a tab. */
    public static boolean click(Minecraft mc, Font font, int px, int py, int pw, double mx, double my, String active) {
        String t = at(font, px, py, pw, active, mx, my);
        if (t == null) return false;
        if (t.equals(active)) return true;
        Supplier<Screen> open = OPENERS.get(t);
        if (open == null) return false;
        mc.gui.setScreen(open.get());
        return true;
    }

    private static boolean isModule(String id) {
        for (String[] t : TABS) if (t[0].equals(id)) return t[2].equals(MODULE);
        return false;
    }

    private MainTabs() {}
}
