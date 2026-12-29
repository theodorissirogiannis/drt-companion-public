package com.drtheory.companion.feature.map.obs.routes;

import com.drtheory.companion.feature.map.view.MapOverlayView;
import java.util.List;
import java.util.Objects;

/**
 * Editing one route on the full map (pure): a click on empty map adds a point, a drag on a point moves it, a right click on a point removes it.
 * A press on empty map still pans the map; it is a click, and adds a point, only when it ends within {@value #CLICK_PX} px of where it began.
 * The caller saves ({@link com.drtheory.companion.feature.map.obs.routes.RouteStore#changed}) when a method says something changed.
 */
final class RouteEditor {

    /** The map's transform, as an editor needs it. */
    interface Proj {
        double screenX(double wx);

        double screenY(double wz);

        double worldX(double sx);

        double worldZ(double sy);
    }

    /** A map view as a {@link Proj}. */
    static Proj proj(MapOverlayView v) {
        return new Proj() {
            @Override
            public double screenX(double wx) {
                return v.screenX(wx);
            }

            @Override
            public double screenY(double wz) {
                return v.screenY(wz);
            }

            @Override
            public double worldX(double sx) {
                return v.worldX(sx);
            }

            @Override
            public double worldZ(double sy) {
                return v.worldZ(sy);
            }
        };
    }

    /** What a press did: nothing (not editing), grabbed a point, or started a press on empty map. */
    enum Press {
        NONE,
        POINT,
        EMPTY
    }

    /** A point this close (px) to the pointer is the one meant. */
    static final double HIT_PX = 6;
    /** A press that ends this close (px) to where it began is a click. */
    static final double CLICK_PX = 4;

    private int editing = -1;
    private String world;
    private int dragPoint = -1;
    private boolean pressing;
    private double pressX, pressY, pannedPx;

    /** The route being edited in {@code w}, or -1. */
    int editing(String w) {
        return editing >= 0 && Objects.equals(w, world) ? editing : -1;
    }

    void edit(String w, int route) {
        editing = route;
        world = w;
        dragPoint = -1;
        pressing = false;
    }

    void stop() {
        edit(null, -1);
    }

    /** A route was deleted: editing carries on only when it was another one. */
    void deleted(int route) {
        if (editing == route) stop();
        else if (editing > route) editing--;
    }

    /** The index of the point nearest to the pointer within {@link #HIT_PX}, or -1. */
    static int nearest(List<Routes.Point> pts, Proj p, double sx, double sy) {
        int best = -1;
        double bestD = HIT_PX * HIT_PX;
        for (int i = 0; i < pts.size(); i++) {
            double dx = p.screenX(pts.get(i).x() + 0.5) - sx,
                    dy = p.screenY(pts.get(i).z() + 0.5) - sy;
            double d = dx * dx + dy * dy;
            if (d <= bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    /** A left press at (sx, sy) on the map. */
    Press press(Routes r, String w, Proj p, double sx, double sy) {
        int i = editing(w);
        if (i < 0 || i >= r.size()) return Press.NONE;
        int k = nearest(r.get(i).points(), p, sx, sy);
        if (k >= 0) {
            dragPoint = k;
            return Press.POINT;
        }
        pressing = true;
        pressX = sx;
        pressY = sy;
        pannedPx = 0;
        return Press.EMPTY;
    }

    /** The pointer moved with the button down: moves the grabbed point. Returns whether a point is grabbed. */
    boolean drag(Routes r, String w, Proj p, double sx, double sy) {
        int i = editing(w);
        if (dragPoint < 0 || i < 0 || i >= r.size()) return false;
        r.movePoint(i, dragPoint, (int) Math.floor(p.worldX(sx)), (int) Math.floor(p.worldZ(sy)));
        return true;
    }

    /** The map was panned by (dx, dy) px during a press on empty map. */
    void panned(double dx, double dy) {
        if (pressing) pannedPx += Math.abs(dx) + Math.abs(dy);
    }

    /** The button was let go at (sx, sy). Returns whether the route changed (a point was added, or one moved). */
    boolean release(Routes r, String w, Proj p, double sx, double sy) {
        boolean moved = dragPoint >= 0;
        boolean click =
                pressing && pannedPx < CLICK_PX && Math.abs(sx - pressX) < CLICK_PX && Math.abs(sy - pressY) < CLICK_PX;
        dragPoint = -1;
        pressing = false;
        int i = editing(w);
        if (click && i >= 0 && i < r.size()) {
            r.addPoint(i, (int) Math.floor(p.worldX(pressX)), (int) Math.floor(p.worldZ(pressY)));
            return true;
        }
        return moved;
    }

    /** A right click at (sx, sy): removes the point under it. Returns whether one went. */
    boolean remove(Routes r, String w, Proj p, double sx, double sy) {
        int i = editing(w);
        if (i < 0 || i >= r.size()) return false;
        int k = nearest(r.get(i).points(), p, sx, sy);
        if (k < 0) return false;
        r.removePoint(i, k);
        return true;
    }

    /** Whether a point is being dragged. */
    boolean dragging() {
        return dragPoint >= 0;
    }
}
