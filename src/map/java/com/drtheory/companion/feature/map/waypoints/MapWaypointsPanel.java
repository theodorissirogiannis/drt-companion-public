package com.drtheory.companion.feature.map.waypoints;

import static com.drtheory.companion.ui.CoreTokens.MUTED;
import static com.drtheory.companion.ui.CoreTokens.TEXT;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.MenuGeom.Rect;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FieldFocus;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.TextField;
import com.drtheory.companion.ui.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * The wiki's old Waypoints tab as a collapsible panel on the fullscreen map (top right of the map, under the zoom readout): the
 * header "Waypoints (n)" opens and closes it (remembered while the game runs); open, it lists the active waypoints with their distance, a
 * click on a row centres the map on it, "Pin" keeps one when you reach it (it is never removed on reaching it), "Remove" takes one off and "Clear all" every one; "Mark map centre" makes the point under the
 * map's centre a waypoint (the same as the context menu's "Set waypoint here"). The waypoints themselves are {@link WaypointBook}'.
 * Everything it draws registers its click area in the same frame, as {@link MapMenus} does; {@link #over} tells the map to ignore the point.
 */
public final class MapWaypointsPanel {

    public static final int WIDTH = 190, MARGIN = 6;
    private static final int ROW = 22, ROW_KEPT = 34, HEAD = 14, W = WIDTH, MAX_ROWS = 6, BTN_H = 12;
    private static final int KEY_ENTER = InputConstants.KEY_RETURN,
            KEY_KP_ENTER = InputConstants.KEY_NUMPADENTER,
            KEY_ESCAPE = InputConstants.KEY_ESCAPE;
    private static final ColourToken BG = CoreTokens.POPUP,
            HOVER = MapTokens.HOVER_ROW,
            ACCENT = MapTokens.WAYPOINT_ACCENT,
            PIN_ON = MapTokens.WAYPOINT_PIN;

    private record Hit(Rect r, Runnable action, boolean rename) {
        Hit(Rect r, Runnable action) {
            this(r, action, false);
        }
    }

    private static boolean open;
    private static int scroll;
    private static final List<Hit> HITS = new ArrayList<>();
    private static Rect area = new Rect(0, 0, 0, 0);
    /** The permanent waypoint being renamed, or null; {@link #field} holds the name typed so far. */
    private static WorldCatalog.Place renaming;

    private static boolean focusField;
    private static TextField field;

    /** The row height of a waypoint: a permanent one has a second line of buttons (Hide / Show, Rename). */
    static int rowHeight(WorldCatalog.Place p) {
        return p.keep() && !p.isDeath() ? ROW_KEPT : ROW;
    }

    /** Starts renaming a permanent waypoint (the map's right-click menu): the panel opens and its name box takes the focus. */
    public static void startRename(WorldCatalog.Place p) {
        commitRename();
        open = true;
        renaming = p;
        if (field != null) field.setValue(p.name());
        focusField = true;
    }

    /** Whether the rename box has the focus (the keys typed go into it). */
    public static boolean typing() {
        return renaming != null && field != null && field.box().isFocused();
    }

    public static boolean chr(CharacterEvent e) {
        return renaming != null && field != null && field.chr(e);
    }

    /** A key while renaming: Enter keeps the name, Escape drops it. Returns whether the key was used. */
    public static boolean key(KeyEvent e) {
        if (renaming == null || field == null) return false;
        if (e.key() == KEY_ENTER || e.key() == KEY_KP_ENTER) {
            commitRename();
            return true;
        }
        if (e.key() == KEY_ESCAPE) {
            stopRename();
            return true;
        }
        return field.key(e);
    }

    /** Keeps the name typed in the box (a blank or unchanged one keeps the old name) and ends the rename; nothing when none is going. */
    static void commitRename() {
        if (renaming != null && field != null) WaypointBook.rename(renaming, field.value());
        stopRename();
    }

    private static void stopRename() {
        renaming = null;
        if (field != null) field.blur();
    }

    /** The bottom edge of the panel as drawn last frame, or -1 when it was not drawn. */
    public static int bottom() {
        return area.w() > 0 ? area.bottom() : -1;
    }

    public static boolean over(double mx, double my) {
        return area.w() > 0 && area.contains(mx, my);
    }

    /** How many rows show and where the first is, for {@code total} waypoints and a scroll offset (clamped). Pure. */
    static int[] window(int total, int scroll, int maxRows) {
        int shown = Math.min(total, maxRows);
        int first = Math.max(0, Math.min(scroll, total - shown));
        return new int[] {first, shown};
    }

    public static boolean click(double mx, double my, boolean left, MouseButtonEvent e) {
        if (!over(mx, my)) {
            commitRename(); // a click elsewhere drops the focus and keeps the name typed so far
            return false;
        }
        if (renaming != null && field != null && field.click(e)) return true;
        if (left) {
            for (int i = HITS.size() - 1; i >= 0; i--) {
                if (HITS.get(i).r().contains(mx, my)) {
                    if (!HITS.get(i).rename()) commitRename(); // any other button keeps the name typed so far
                    HITS.get(i).action().run();
                    break;
                }
            }
        } else commitRename();
        return true;
    }

    public static boolean scrolled(double mx, double my, double dy) {
        if (!open || !over(mx, my) || dy == 0) return false;
        scroll = Math.max(0, scroll + (dy < 0 ? 1 : -1));
        return true;
    }

    /**
     * Draws the panel at the top right of the view.
     *
     * @param centreOn  called with a waypoint when its row is clicked
     * @param markHere  called to make the map's centre a waypoint
     */
    public static void draw(
            Painter g,
            int vx,
            int vy,
            int vw,
            int topOffset,
            int mx,
            int my,
            Consumer<WorldCatalog.Place> centreOn,
            Runnable markHere) {
        HITS.clear();
        List<WorldCatalog.Place> act = WaypointBook.listedWithEvents();
        String head = (open ? "[-] " : "[+] ") + "Waypoints" + (act.isEmpty() ? "" : " (" + act.size() + ")");
        int x = vx + vw - MARGIN - W, y = vy + topOffset;
        int[] win = window(act.size(), scroll, MAX_ROWS);
        scroll = win[0];
        int rows = 0;
        for (int i = win[0]; i < win[0] + win[1]; i++) rows += rowHeight(act.get(i));
        if (field == null) field = new TextField(MapDraw.font(), WaypointBook.MAX_NAME, "Waypoint name", s -> {});
        if (renaming != null && !WaypointBook.isActive(renaming)) stopRename(); // it was removed meanwhile
        int body = open ? 4 + (act.isEmpty() ? 12 : rows) + (act.size() > win[1] ? 11 : 0) + BTN_H + 6 : 0;
        area = new Rect(x, y, W, HEAD + body);
        MapDraw.rect(g, x, y, x + W, y + HEAD + body, BG);
        MapDraw.rect(g, x, y, x + 1, y + HEAD + body, ACCENT);
        Rect hr = new Rect(x, y, W, HEAD);
        if (hr.contains(mx, my)) MapDraw.rect(g, x + 1, y, x + W, y + HEAD, HOVER);
        MapDraw.text(g, head, x + 6, y + 3, TEXT, false);
        HITS.add(new Hit(hr, () -> open = !open));
        if (!open) {
            field.place(0, 0, 0, 0, false);
            return;
        }
        boolean fieldShown = false;
        int ry = y + HEAD + 2;
        if (act.isEmpty() && !Settings.MODULE_WIKI.get()) {
            MapDraw.text(g, "Turn the Wiki module on to see waypoints", x + 6, ry + 2, MUTED, false);
        } else if (act.isEmpty()) {
            MapDraw.text(g, "None set", x + 6, ry + 2, MUTED, false);
            ry += 12;
        } else {
            int rw = MapDraw.width(g, "Remove") + 8, pw = MapDraw.width(g, "Pin") + 8;
            for (int i = win[0]; i < win[0] + win[1]; i++) {
                WorldCatalog.Place p = act.get(i);
                boolean perm = p.keep() && !p.isDeath() && WaypointBook.isActive(p);
                int rh = rowHeight(p);
                Rect row = new Rect(x, ry, W, rh);
                if (row.contains(mx, my)) MapDraw.rect(g, x + 1, ry, x + W, ry + rh, HOVER);
                int rgb = 0xFF000000 | (p.tier() > 0 ? Theme.tierText(Tier.of(p.tier())) : 0xAAAAAA);
                int shade = p.hidden() ? MapTokens.MUTED_GREY.argb() : rgb;
                MapDraw.rect(g, x + 5, ry + 4, x + 9, ry + 8, MapTokens.data(shade));
                if (renaming != null && renaming.equals(p)) {
                    field.place(x + 12, ry + 1, W - rw - pw - 30, 12, true);
                    if (focusField) {
                        focusField = false;
                        FieldFocus.claim(field, field::blur);
                        field.box().setFocused(true);
                        field.box().moveCursorToEnd(false);
                    }
                    fieldShown = true;
                } else {
                    MapDraw.text(
                            g,
                            FitText.cut(g, p.name(), W - rw - pw - 28, 1f),
                            x + 13,
                            ry + 2,
                            MapTokens.data(shade),
                            false);
                }
                double d = WaypointBook.distance(p);
                String info = (perm ? "Permanent  " : "")
                        + WaypointBook.coords(p)
                        + (d >= 0 ? "  " + Math.round(d) + "m" : "");
                MapDraw.text(g, FitText.cut(g, info, W - 18, 1f), x + 13, ry + 12, MUTED, false);
                Rect rm = new Rect(x + W - rw - 4, ry + 4, rw, 14);
                MapDraw.rect(
                        g,
                        rm.x(),
                        rm.y(),
                        rm.right(),
                        rm.bottom(),
                        MapTokens.data(rm.contains(mx, my) ? CoreTokens.SLATE_HOVER.argb() : CoreTokens.ROW.argb()));
                MapDraw.text(g, "Remove", rm.x() + 4, rm.y() + 3, TEXT, false);
                HITS.add(new Hit(row, () -> centreOn.accept(p))); // the later hits win: the buttons come after the row
                if (WaypointBook.isActive(p) && !p.isDeath()) { // a pin keeps the waypoint when you reach it
                    boolean kept = WaypointBook.isKept(p);
                    Rect pin = new Rect(rm.x() - pw - 3, ry + 4, pw, 14);
                    MapDraw.rect(
                            g,
                            pin.x(),
                            pin.y(),
                            pin.right(),
                            pin.bottom(),
                            kept ? PIN_ON : pin.contains(mx, my) ? CoreTokens.SLATE_HOVER : CoreTokens.ROW);
                    MapDraw.text(g, "Pin", pin.x() + 4, pin.y() + 3, kept ? MapTokens.ON_GOLD : TEXT, false);
                    HITS.add(new Hit(pin, () -> WaypointBook.setKeep(p, !kept)));
                }
                HITS.add(new Hit(rm, () -> WaypointBook.removeListed(p)));
                if (perm) { // a permanent waypoint can be hidden (kept in the list, not drawn) and renamed
                    int by = ry + 21;
                    boolean renamingThis = renaming != null && renaming.equals(p);
                    int bx2 = small(
                            g,
                            x + 13,
                            by,
                            p.hidden() ? "Show" : "Hide",
                            p.hidden(),
                            mx,
                            my,
                            () -> WaypointBook.setHidden(p, !p.hidden()),
                            false);
                    small(
                            g,
                            bx2,
                            by,
                            renamingThis ? "Save" : "Rename",
                            renamingThis,
                            mx,
                            my,
                            () -> {
                                if (renamingThis) {
                                    commitRename();
                                    return;
                                }
                                startRename(p);
                            },
                            true);
                }
                ry += rh;
            }
            if (act.size() > win[1]) {
                MapDraw.text(
                        g,
                        (win[0] + 1) + "-" + (win[0] + win[1]) + " of " + act.size() + " (scroll)",
                        x + 6,
                        ry + 1,
                        MUTED,
                        false);
                ry += 11;
            }
        }
        if (!fieldShown) field.place(0, 0, 0, 0, false);
        int bx = x + 4;
        String mark = "Mark map centre", clear = "Clear all";
        int mw = MapDraw.width(g, mark) + 8, cw = MapDraw.width(g, clear) + 8;
        Rect mr = new Rect(bx, ry + 2, mw, BTN_H);
        MapDraw.rect(
                g,
                mr.x(),
                mr.y(),
                mr.right(),
                mr.bottom(),
                MapTokens.data(mr.contains(mx, my) ? CoreTokens.SLATE_HOVER.argb() : CoreTokens.ROW.argb()));
        MapDraw.text(g, mark, mr.x() + 4, mr.y() + 2, TEXT, false);
        HITS.add(new Hit(mr, markHere));
        if (!act.isEmpty()) {
            Rect cr = new Rect(bx + mw + 4, ry + 2, cw, BTN_H);
            MapDraw.rect(
                    g,
                    cr.x(),
                    cr.y(),
                    cr.right(),
                    cr.bottom(),
                    MapTokens.data(cr.contains(mx, my) ? CoreTokens.SLATE_HOVER.argb() : CoreTokens.ROW.argb()));
            MapDraw.text(g, clear, cr.x() + 4, cr.y() + 2, TEXT, false);
            HITS.add(new Hit(cr, WaypointBook::clearListed));
        }
        if (fieldShown) field.render(g, mx, my);
    }

    /** One small button of a permanent waypoint's row; returns the x where the next one starts. */
    private static int small(
            Painter g, int bx, int by, String label, boolean on, int mx, int my, Runnable act, boolean rename) {
        int bw = MapDraw.width(g, label) + 8;
        Rect r = new Rect(bx, by, bw, BTN_H);
        MapDraw.rect(
                g,
                r.x(),
                r.y(),
                r.right(),
                r.bottom(),
                on ? PIN_ON : r.contains(mx, my) ? CoreTokens.SLATE_HOVER : CoreTokens.ROW);
        MapDraw.text(g, label, r.x() + 4, r.y() + 2, on ? MapTokens.ON_GOLD : TEXT, false);
        HITS.add(new Hit(r, act, rename));
        return bx + bw + 3;
    }

    /** Forgets the click areas (the screen closed or the map is not drawn this frame). */
    public static void clearAreas() {
        commitRename(); // closing the map keeps the name typed so far
        HITS.clear();
        area = new Rect(0, 0, 0, 0);
    }

    private MapWaypointsPanel() {}
}
