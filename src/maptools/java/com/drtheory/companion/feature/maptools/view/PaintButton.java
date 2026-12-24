package com.drtheory.companion.feature.maptools.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.feature.map.view.MapToolsHook;
import com.drtheory.companion.ui.CoreTokens;

/**
 * The Paint regions button (drawn through the painter), at the map's top right directly above the Waypoints panel; shown only while
 * the tool is enabled in the settings.
 */
final class PaintButton {

    private final MapRegionPaint paint;
    private MapFrame frame;

    PaintButton(MapRegionPaint paint) {
        this.paint = paint;
    }

    /** Where the waypoints panel starts below the map's top edge before the Paint button pushes it down (it clears the zoom readout). */
    static int waypointsTop() {
        return MapToolsHook.waypointsTop();
    }

    private String label() {
        return paint.on() ? "§aPaint regions" : "Paint regions";
    }

    private static PaintButtonLayout.Place place(MapFrame f) {
        return PaintButtonLayout.place(f.vx(), f.vy(), f.vw(), waypointsTop(), MapToolsHook.waypointsWidth());
    }

    /** Draws the button when the tool is enabled in the settings. */
    void draw(Painter g, int mx, int my) {
        if (!MapRegionPaint.enabled() || frame == null) return;
        PaintButtonLayout.Place pb = place(frame);
        boolean hov = hit(pb, mx, my);
        MapDraw.rect(g, pb.x(), pb.y(), pb.x() + pb.w(), pb.y() + PaintButtonLayout.H, MapTokens.BUTTON_IDLE);
        if (hov)
            MapDraw.rect(g, pb.x(), pb.y(), pb.x() + pb.w(), pb.y() + PaintButtonLayout.H, CoreTokens.HOVER_STRONG);
        MapDraw.frame(
                g,
                pb.x(),
                pb.y(),
                pb.x() + pb.w(),
                pb.y() + PaintButtonLayout.H,
                paint.on() ? CoreTokens.ACCENT : CoreTokens.SLATE_EDGE);
        String label = label();
        MapDraw.text(
                g,
                label,
                pb.x() + (pb.w() - MapDraw.width(g, label)) / 2,
                pb.y() + (PaintButtonLayout.H - 8) / 2,
                CoreTokens.WHITE,
                true);
    }

    private static boolean hit(PaintButtonLayout.Place pb, double x, double y) {
        return x >= pb.x() && x < pb.x() + pb.w() && y >= pb.y() && y < pb.y() + PaintButtonLayout.H;
    }

    /** A click at the point: toggles the tool when it landed on the shown button. */
    boolean clicked(double x, double y) {
        if (!MapRegionPaint.enabled() || frame == null || !hit(place(frame), x, y)) return false;
        paint.toggle();
        return true;
    }

    /** Follows the layout each frame. */
    void sync(MapFrame f) {
        frame = f;
    }
}
