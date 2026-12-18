package com.drtheory.companion.feature.map.view;

import static com.drtheory.companion.ui.Theme.MUTED;
import static com.drtheory.companion.ui.Theme.TEXT;

import com.drtheory.companion.feature.map.MenuGeom.Rect;
import com.drtheory.companion.feature.map.obs.RouteStore;
import com.drtheory.companion.feature.map.obs.Routes;
import com.drtheory.companion.ui.FieldFocus;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.TextField;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * The routes panel on the fullscreen map, under the waypoints panel: the header "Routes (n)" opens and closes it; open, it lists the
 * routes of the world with their length, and each row has Edit / Done (a click on the map adds a point, a drag moves one, a right
 * click removes one), Hide / Show, Rename and Del; "New route" starts one and edits it. The routes are {@link Routes}, saved by
 * {@link RouteStore}. Everything it draws registers its click area in the same frame, as {@link MapWaypointsPanel} does.
 */
final class MapRoutesPanel {

    private static final int W = MapWaypointsPanel.WIDTH, HEAD = 14, ROW = 26, MAX_ROWS = 5, BTN_H = 12;
    private static final int BG = Theme.POPUP, HOVER = 0xF0273244, ACCENT = 0xFFFACC15;
    private static final int KEY_ENTER = 257, KEY_KP_ENTER = 335, KEY_ESCAPE = 256;

    private record Hit(Rect r, Runnable action, boolean rename) {
        Hit(Rect r, Runnable action) {
            this(r, action, false);
        }
    }

    private static final RouteEditor EDITOR = new RouteEditor();
    private static final List<Hit> HITS = new ArrayList<>();
    private static boolean open;
    private static int scroll;
    private static int renaming = -1;
    private static boolean focusField;
    private static TextField field;
    /** The world of the rename in progress (set while drawing), so a commit finds its routes. */
    private static String renameWorld;

    private static Rect area = new Rect(0, 0, 0, 0);

    static RouteEditor editor() {
        return EDITOR;
    }

    static boolean over(double mx, double my) {
        return area.w() > 0 && area.contains(mx, my);
    }

    static boolean click(double mx, double my, boolean left, MouseButtonEvent e) {
        if (!over(mx, my)) {
            commitRename(); // a click elsewhere drops the focus and keeps the name typed so far
            return false;
        }
        if (renaming >= 0 && field != null && field.click(e)) return true;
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

    static boolean scrolled(double mx, double my, double dy) {
        if (!open || !over(mx, my) || dy == 0) return false;
        scroll = Math.max(0, scroll + (dy < 0 ? 1 : -1));
        return true;
    }

    /** A key while renaming: Enter keeps the name, Escape drops it. Returns whether the key was used. */
    static boolean key(KeyEvent e, String world, Routes routes) {
        if (renaming < 0 || field == null) return false;
        if (e.key() == KEY_ENTER || e.key() == KEY_KP_ENTER) {
            renameWorld = world;
            commitRename();
            return true;
        }
        if (e.key() == KEY_ESCAPE) {
            stopRename();
            return true;
        }
        return field.key(e);
    }

    /** Whether the rename box has the focus (the keys typed go into it). */
    static boolean typing() {
        return renaming >= 0 && field != null && field.box().isFocused();
    }

    static boolean chr(CharacterEvent e) {
        return renaming >= 0 && field != null && field.chr(e);
    }

    /** Keeps the name typed in the rename box (a blank one keeps the old name) and ends the rename; nothing when none is going. */
    static void commitRename() {
        if (renaming >= 0 && field != null && renameWorld != null) {
            Routes routes = RouteStore.get(renameWorld);
            if (commit(routes, renaming, field.value())) RouteStore.changed(renameWorld);
        }
        stopRename();
    }

    /** Renames route {@code idx} when it exists and the text is a different name; returns whether the name changed. Pure. */
    static boolean commit(Routes routes, int idx, String typed) {
        if (idx < 0 || idx >= routes.size()) return false;
        String old = routes.get(idx).name();
        routes.rename(idx, typed);
        return !old.equals(routes.get(idx).name());
    }

    private static void stopRename() {
        renaming = -1;
        if (field != null) field.blur();
    }

    /** Draws the panel under the waypoints panel (the right edge of the view). */
    static void draw(GuiGraphicsExtractor g, Font font, int vx, int vy, int vw, int mx, int my, String world) {
        HITS.clear();
        renameWorld = world;
        if (field == null) field = new TextField(font, Routes.MAX_NAME, "Route name", s -> {});
        if (world == null) {
            area = new Rect(0, 0, 0, 0);
            field.place(0, 0, 0, 0, false);
            return;
        }
        Routes routes = RouteStore.get(world);
        int n = routes.size();
        if (renaming >= n) stopRename();
        int shown = Math.min(n, MAX_ROWS);
        scroll = Math.max(0, Math.min(scroll, n - shown));
        int x = vx + vw - MapWaypointsPanel.MARGIN - W;
        int below = MapWaypointsPanel.bottom();
        int y = below > 0 ? below + 4 : vy + 22;
        int body = open ? 4 + (n == 0 ? 12 : shown * ROW) + (n > shown ? 11 : 0) + BTN_H + 6 : 0;
        area = new Rect(x, y, W, HEAD + body);
        g.fill(x, y, x + W, y + HEAD + body, BG);
        g.fill(x, y, x + 1, y + HEAD + body, ACCENT);
        Rect hr = new Rect(x, y, W, HEAD);
        if (hr.contains(mx, my)) g.fill(x + 1, y, x + W, y + HEAD, HOVER);
        g.text(font, (open ? "[-] " : "[+] ") + "Routes" + (n == 0 ? "" : " (" + n + ")"), x + 6, y + 3, TEXT, false);
        HITS.add(new Hit(hr, () -> open = !open));
        boolean fieldShown = false;
        if (open) {
            int ry = y + HEAD + 2;
            int editing = EDITOR.editing(world);
            if (n == 0) {
                g.text(font, "None drawn", x + 6, ry + 2, MUTED, false);
                ry += 12;
            }
            for (int i = scroll; i < scroll + shown; i++) {
                Routes.View r = routes.get(i);
                int rgb = RouteDraw.colour(i);
                g.fill(x + 5, ry + 3, x + 9, ry + 7, rgb);
                if (i == renaming) {
                    field.place(x + 12, ry, W - 16, 12, true);
                    if (focusField) {
                        focusField = false;
                        FieldFocus.claim(field, field::blur);
                        field.box().setFocused(true);
                        field.box().moveCursorToEnd(false);
                    }
                    fieldShown = true;
                } else {
                    String info = Math.round(r.length()) + " m";
                    int iw = font.width(info);
                    g.text(
                            font,
                            FitText.cut(font, r.name(), W - iw - 26),
                            x + 13,
                            ry + 2,
                            r.hidden() ? MUTED : TEXT,
                            false);
                    g.text(font, info, x + W - iw - 5, ry + 2, MUTED, false);
                }
                int bx = x + 5;
                final int idx = i;
                bx = button(g, font, bx, ry + 12, i == editing ? "Done" : "Edit", i == editing, mx, my, () -> {
                    if (idx == EDITOR.editing(world)) EDITOR.stop();
                    else EDITOR.edit(world, idx);
                });
                bx = button(g, font, bx, ry + 12, r.hidden() ? "Show" : "Hide", false, mx, my, () -> {
                    routes.setHidden(idx, !routes.get(idx).hidden());
                    RouteStore.changed(world);
                });
                bx = button(
                        g,
                        font,
                        bx,
                        ry + 12,
                        i == renaming ? "Save" : "Rename",
                        i == renaming,
                        mx,
                        my,
                        () -> {
                            if (renaming == idx) { // pressed again: keep the name
                                commitRename();
                                return;
                            }
                            commitRename(); // another row's rename keeps its name first
                            renaming = idx;
                            field.setValue(routes.get(idx).name());
                            focusField = true; // focused once it is placed, next frame
                        },
                        true);
                button(g, font, bx, ry + 12, "Del", false, mx, my, () -> {
                    routes.delete(idx);
                    EDITOR.deleted(idx);
                    if (renaming == idx) stopRename();
                    RouteStore.changed(world);
                });
                ry += ROW;
            }
            if (n > shown) {
                g.text(
                        font,
                        (scroll + 1) + "-" + (scroll + shown) + " of " + n + " (scroll)",
                        x + 6,
                        ry + 1,
                        MUTED,
                        false);
                ry += 11;
            }
            button(g, font, x + 4, ry + 2, "New route", false, mx, my, () -> {
                int k = routes.add("");
                RouteStore.changed(world);
                EDITOR.edit(world, k);
            });
        }
        if (!fieldShown) field.place(0, 0, 0, 0, false);
        else field.render(g, mx, my);
    }

    /** One small button; returns the x where the next one starts. */
    private static int button(
            GuiGraphicsExtractor g, Font font, int bx, int by, String label, boolean on, int mx, int my, Runnable act) {
        return button(g, font, bx, by, label, on, mx, my, act, false);
    }

    private static int button(
            GuiGraphicsExtractor g,
            Font font,
            int bx,
            int by,
            String label,
            boolean on,
            int mx,
            int my,
            Runnable act,
            boolean rename) {
        int bw = font.width(label) + 8;
        Rect r = new Rect(bx, by, bw, BTN_H);
        g.fill(r.x(), r.y(), r.right(), r.bottom(), on ? ACCENT : r.contains(mx, my) ? 0xFF334155 : Theme.ROW);
        g.text(font, label, r.x() + 4, r.y() + 2, on ? 0xFF1A1300 : TEXT, false);
        HITS.add(new Hit(r, act, rename));
        return bx + bw + 3;
    }

    /** Forgets the click areas (the screen closed or the map is not drawn this frame). */
    static void clearAreas() {
        commitRename(); // closing the map keeps the name typed so far
        HITS.clear();
        area = new Rect(0, 0, 0, 0);
    }

    private MapRoutesPanel() {}
}
