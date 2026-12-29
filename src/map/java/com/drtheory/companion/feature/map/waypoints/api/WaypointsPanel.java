package com.drtheory.companion.feature.map.waypoints.api;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.waypoints.MapWaypointsPanel;
import java.util.function.Consumer;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * The waypoints side panel of the fullscreen map for the map view: drawn in the view's own place (after the menu row,
 * before the search box) and asked first for the input, so the map calls it directly instead of through the layer list.
 */
public final class WaypointsPanel {

    public static final int WIDTH = MapWaypointsPanel.WIDTH, MARGIN = MapWaypointsPanel.MARGIN;

    /** The bottom edge of the panel as drawn last frame, or -1 when it was not drawn (the panels under it start there). */
    public static int bottom() {
        return MapWaypointsPanel.bottom();
    }

    /**
     * Draws the panel; {@code topOffset} is its top below the map's top edge, {@code centreOn} centres the map on a
     * waypoint and {@code markHere} makes the map's centre a waypoint.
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
        MapWaypointsPanel.draw(g, vx, vy, vw, topOffset, mx, my, centreOn, markHere);
    }

    /** Whether the point is over the panel (the map ignores it). */
    public static boolean over(double mx, double my) {
        return MapWaypointsPanel.over(mx, my);
    }

    public static boolean click(double mx, double my, boolean left, MouseButtonEvent e) {
        return MapWaypointsPanel.click(mx, my, left, e);
    }

    public static boolean scrolled(double mx, double my, double dy) {
        return MapWaypointsPanel.scrolled(mx, my, dy);
    }

    public static boolean key(KeyEvent e) {
        return MapWaypointsPanel.key(e);
    }

    public static boolean chr(CharacterEvent e) {
        return MapWaypointsPanel.chr(e);
    }

    /** Whether the rename box has the keyboard. */
    public static boolean typing() {
        return MapWaypointsPanel.typing();
    }

    /** Opens the panel with the name box on a pinned waypoint (the map's right-click menu). */
    public static void startRename(WorldCatalog.Place p) {
        MapWaypointsPanel.startRename(p);
    }

    /** The map screen closed or is not drawn: forgets the click areas (and keeps a name typed so far). */
    public static void clearAreas() {
        MapWaypointsPanel.clearAreas();
    }

    private WaypointsPanel() {}
}
