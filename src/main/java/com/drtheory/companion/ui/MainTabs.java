package com.drtheory.companion.ui;

import com.drtheory.companion.core.io.Lang;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * The DRT window's title and tabs. The main menu shows "DRT COMPANION  Welcome  Changelog  Patch notes"; the module screens
 * (opened from the Modules menu) show one tab per module that registered one (runs, augments, ... : the core names none, each
 * module declares its own with {@code Menus.tab}), so a build without a module has no tab for it.
 */
public final class MainTabs {

    private static final String MAIN = "main", MODULE = "module";

    /** Tab id, lang key of its label and group, in display order: the core's own three. */
    private static final String[][] TABS = {
        {"welcome", "drtcompanion.tab.welcome", MAIN},
        {"changelog", "drtcompanion.tab.changelog", MAIN},
        {"patchnotes", "drtcompanion.tab.patchnotes", MAIN}
    };

    /** A tab a module contributes: its id (the active tab its screens pass), the label's lang key and the screen it opens. */
    public record ModuleTab(String id, String labelKey, Supplier<Screen> opens) {}

    /** The module tabs to show now, in order (the composition root installs it; empty by default). */
    private static Supplier<List<ModuleTab>> moduleTabs = List::of;

    /** Installs where the module tabs come from; it is asked on every draw, so it answers with the modules that run now. */
    public static void moduleTabs(Supplier<List<ModuleTab>> tabs) {
        moduleTabs = tabs;
    }

    /** The tab ids, left to right: the core's, then the module tabs shown now. */
    static List<String> tabIds() {
        List<String> out =
                new java.util.ArrayList<>(Arrays.stream(TABS).map(t -> t[0]).toList());
        for (ModuleTab t : moduleTabs.get()) out.add(t.id());
        return out;
    }

    private static String[][] group(String group) {
        if (MODULE.equals(group))
            return moduleTabs.get().stream()
                    .map(t -> new String[] {t.id(), Lang.get(t.labelKey()), MODULE})
                    .toArray(String[][]::new);
        return Arrays.stream(TABS)
                .filter(t -> t[2].equals(group))
                .map(t -> new String[] {t[0], Lang.get(t[1]), t[2]})
                .toArray(String[][]::new);
    }

    private static String[][] groupOf(String active) {
        for (String[] t : TABS) if (t[0].equals(active)) return group(MAIN);
        String[][] modules = group(MODULE);
        return modules.length == 0 ? group(MAIN) : modules;
    }

    /** The module screens' ids and labels, in order. */
    public static List<String[]> modules() {
        return Arrays.stream(group(MODULE)).map(t -> new String[] {t[0], t[1]}).toList();
    }

    /** A new screen for tab {@code id}, or null when none is registered. */
    public static Screen screen(String id) {
        Supplier<Screen> open = OPENERS.get(id);
        if (open == null) for (ModuleTab m : moduleTabs.get()) if (m.id().equals(id)) open = m.opens();
        return open == null ? null : open.get();
    }

    private static final int TX = 112;

    /** What each tab opens, by tab id; the composition root registers them (the tabs live in different features). */
    private static final Map<String, Supplier<Screen>> OPENERS = new HashMap<>();

    /** Makes the tab {@code id} open the screen {@code screen} builds. */
    public static void opens(String id, Supplier<Screen> screen) {
        OPENERS.put(id, screen);
    }

    /** The core tab ids that open something (the wiring test). */
    public static java.util.Set<String> openers() {
        return new java.util.TreeSet<>(OPENERS.keySet());
    }

    /** The short label of a tab for narrow windows ({@code drtcompanion.tab.<id>.short}, when the lang file has one) or its name. */
    private static String shortLabel(String id, String name) {
        String s = Lang.find("drtcompanion.tab." + id + ".short");
        return s != null ? s : name;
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

    /** Width of a scroll arrow button and the gap between it and the tabs. */
    static final int ARROW_W = 10, ARROW_GAP = 2;

    /**
     * What the tab row shows: the {@code slots} (visible tabs), the first visible tab's index {@code offset}, and whether an arrow shows on
     * each side ({@code left}: tabs hidden before the first slot, {@code right}: after the last). {@code scrolls} is false when every tab
     * fits and nothing can scroll.
     */
    public record View(List<Slot> slots, int offset, boolean scrolls, boolean left, boolean right) {}

    /**
     * The row for a window at {@code px} (pure), {@code offset} tabs scrolled when it does not fit. Full labels whenever they fit: first
     * beside the title, else with the title left out (the title is drawn only when the first tab starts right of it); then short labels;
     * when even those do not fit the row scrolls: it keeps the title, full labels at the tightest spacing, and an arrow on each side that
     * has hidden tabs. {@code reveal} (a tab id or null) is scrolled into view.
     */
    static View view(
            java.util.function.ToIntFunction<String> textWidth,
            String[][] tabs,
            int px,
            int pw,
            int offset,
            String reveal) {
        int to = rowEnd(px, pw);
        List<Slot> row = fullLabels(textWidth, tabs, px + TX, to);
        if (row == null) row = fullLabels(textWidth, tabs, px + 8, to);
        if (row == null) row = shortLabels(textWidth, tabs, px + 8, to);
        if (row != null) return new View(row, 0, false, false, false);
        return scrolled(textWidth, tabs, px + TX, to, offset, reveal);
    }

    /** The slots of {@link #view} for the tabs shown at offset 0 (the row when nothing scrolls). */
    static List<Slot> rowFor(java.util.function.ToIntFunction<String> textWidth, String[][] tabs, int px, int pw) {
        return view(textWidth, tabs, px, pw, 0, null).slots();
    }

    /**
     * The scrolling row (pure) between {@code from} and {@code to}: the tabs from index {@code offset} (clamped so the last tab can be the
     * last one shown) that fit between the two arrow areas, at the tightest spacing; {@code reveal} moves the offset so that tab shows.
     * At least one tab shows even when it is wider than the room (it is cut when drawn).
     */
    static View scrolled(
            java.util.function.ToIntFunction<String> textWidth,
            String[][] tabs,
            int from,
            int to,
            int offset,
            String reveal) {
        int[] sp = SPACINGS[SPACINGS.length - 1];
        int ax = from + ARROW_W + ARROW_GAP, bx = to - ARROW_W - ARROW_GAP, n = tabs.length;
        int[] w = new int[n];
        for (int i = 0; i < n; i++) w[i] = textWidth.applyAsInt(tabs[i][1]) + 2 * sp[0];
        // the largest offset: the first tab from which all the rest fit
        int max = n - 1, used = w[n - 1];
        while (max > 0 && used + sp[1] + w[max - 1] <= bx - ax) used += sp[1] + w[--max];
        int off = Math.max(0, Math.min(offset, max));
        if (reveal != null)
            for (int i = 0; i < n; i++)
                if (tabs[i][0].equals(reveal)) {
                    if (i < off) off = i;
                    while (off < max && lastShown(w, sp[1], off, bx - ax) < i) off++;
                }
        List<Slot> row = new java.util.ArrayList<>();
        int x = ax;
        for (int i = off; i <= lastShown(w, sp[1], off, bx - ax); i++) {
            row.add(new Slot(tabs[i][0], tabs[i][1], x, Math.min(w[i], bx - x), sp[0]));
            x += w[i] + sp[1];
        }
        return new View(row, off, true, off > 0, off + row.size() < n);
    }

    /** The index of the last tab that fits in {@code room} when the row starts at tab {@code off} (at least {@code off}). */
    private static int lastShown(int[] w, int gap, int off, int room) {
        int used = w[off], i = off;
        while (i + 1 < w.length && used + gap + w[i + 1] <= room) used += gap + w[++i];
        return i;
    }

    /** The tabs with short labels between {@code from} and {@code to} at the widest spacing that fits, or null when none does. */
    static List<Slot> shortLabels(
            java.util.function.ToIntFunction<String> textWidth, String[][] tabs, int from, int to) {
        for (int[] sp : SPACINGS) {
            List<Slot> row = pack(textWidth, tabs, from, sp[0], sp[1], true);
            if (end(row) <= to) return row;
        }
        return null;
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

    /** First visible tab, and the tab the row was last revealed for (a new active tab scrolls into view). */
    private static int scrollOffset;

    private static String revealed;

    /** The row for a window at {@code px} with width {@code pw}; the title makes room unless the tabs need its space. */
    private static View view(Font font, int px, int pw, String active) {
        View v = view(font::width, groupOf(active), px, pw, scrollOffset, active.equals(revealed) ? null : active);
        scrollOffset = v.offset();
        revealed = active;
        return v;
    }

    public static void draw(GuiGraphicsExtractor g, Font font, int px, int py, int pw, String active, int mx, int my) {
        View view = view(font, px, pw, active);
        List<Slot> row = view.slots();
        if (row.get(0).x() >= px + TX || view.scrolls())
            ModText.text(
                    g,
                    font,
                    Lang.get("drtcompanion.menuTitle.drtCompanion"),
                    px + 10,
                    py + 8,
                    CoreTokens.VALUE.argb(),
                    true);
        String hover = at(font, px, py, pw, active, mx, my);
        for (Slot t : row) {
            boolean sel = t.id().equals(active);
            int x = t.x(), w = t.w();
            g.fill(
                    x,
                    py + 5,
                    x + w,
                    py + 19,
                    sel
                            ? CoreTokens.ROW.argb()
                            : t.id().equals(hover) ? CoreTokens.HOVER_STRONG.argb() : CoreTokens.TAB_IDLE.argb());
            if (sel) g.fill(x, py + 17, x + w, py + 19, CoreTokens.ACCENT.argb());
            String text = font.width(t.label()) <= w - 2 * t.pad()
                    ? t.label()
                    : FitText.cut(font, t.label(), Math.max(1, w - 2 * t.pad()));
            ModText.text(
                    g,
                    font,
                    text,
                    x + t.pad(),
                    py + 8,
                    sel ? CoreTokens.WHITE.argb() : CoreTokens.TAB_TEXT.argb(),
                    false);
        }
        if (view.left()) drawArrow(g, font, arrowX(px, pw, true), py, "<", arrowAt(px, py, pw, true, mx, my));
        if (view.right()) drawArrow(g, font, arrowX(px, pw, false), py, ">", arrowAt(px, py, pw, false, mx, my));
    }

    private static void drawArrow(GuiGraphicsExtractor g, Font font, int x, int py, String label, boolean hover) {
        g.fill(x, py + 5, x + ARROW_W, py + 19, hover ? CoreTokens.HOVER_STRONG.argb() : CoreTokens.TAB_IDLE.argb());
        ModText.text(g, font, label, x + (ARROW_W - font.width(label)) / 2, py + 8, CoreTokens.WHITE.argb(), false);
    }

    /** Left edge of the left ({@code left}) or right scroll arrow of a window at {@code px}. */
    static int arrowX(int px, int pw, boolean left) {
        return left ? px + TX : rowEnd(px, pw) - ARROW_W;
    }

    private static boolean arrowAt(int px, int py, int pw, boolean left, double mx, double my) {
        if (my < py + 5 || my >= py + 19) return false;
        int x = arrowX(px, pw, left);
        return mx >= x && mx < x + ARROW_W;
    }

    /** Tab id under the mouse, or null. */
    static String at(Font font, int px, int py, int pw, String active, double mx, double my) {
        if (my < py + 5 || my >= py + 19) return null;
        for (Slot t : view(font, px, pw, active).slots()) if (mx >= t.x() && mx < t.x() + t.w()) return t.id();
        return null;
    }

    /** Moves a scrolling row by {@code delta} tabs (pure: the new offset, clamped by the next layout). */
    static int scrolledBy(int offset, int delta) {
        return Math.max(0, offset + delta);
    }

    /** The mouse wheel over the tab row scrolls it by one tab ({@code dy} > 0 is up, towards the first tab); true when it did. */
    public static boolean scroll(Font font, int px, int py, int pw, String active, double mx, double my, double dy) {
        if (my < py + 5 || my >= py + 19 || dy == 0) return false;
        View v = view(font, px, pw, active);
        if (!v.scrolls() || mx < px + TX || mx >= rowEnd(px, pw)) return false;
        scrollOffset = scrolledBy(v.offset(), dy > 0 ? -1 : 1);
        return true;
    }

    /** Switches to the tab under the mouse when it isn't the active one, or scrolls with an arrow; true when the click hit one. */
    public static boolean click(Minecraft mc, Font font, int px, int py, int pw, double mx, double my, String active) {
        View v = view(font, px, pw, active);
        if (my >= py + 5 && my < py + 19) {
            if (v.left() && arrowAt(px, py, pw, true, mx, my)) {
                scrollOffset = scrolledBy(v.offset(), -1);
                return true;
            }
            if (v.right() && arrowAt(px, py, pw, false, mx, my)) {
                scrollOffset = scrolledBy(v.offset(), 1);
                return true;
            }
        }
        String t = at(font, px, py, pw, active, mx, my);
        if (t == null) return false;
        if (t.equals(active)) return true;
        Supplier<Screen> open = OPENERS.get(t);
        if (open == null) for (ModuleTab m : moduleTabs.get()) if (m.id().equals(t)) open = m.opens();
        if (open == null) return false;
        Screen next = open.get();
        if (next == null) return false;
        mc.gui.setScreen(next);
        return true;
    }

    private MainTabs() {}
}
