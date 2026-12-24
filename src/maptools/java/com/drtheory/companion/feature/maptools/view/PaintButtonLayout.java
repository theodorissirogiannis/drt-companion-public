package com.drtheory.companion.feature.maptools.view;

import com.drtheory.companion.feature.map.view.MapToolsHook;
import com.drtheory.companion.ui.MenuButtons;

/**
 * Where the map tab's "Paint regions" button goes (plan region-dev-view D6): at the top right of the map, directly above the "[+] Waypoints"
 * panel, which moves down by the button's height to make room. Right edges line up. Pure.
 */
final class PaintButtonLayout {

    static final int H = MenuButtons.H, GAP = 2, W = 100;

    /** A button placement: its left / top edge and width. */
    record Place(int x, int y, int w) {
        int right() {
            return x + w;
        }

        int bottom() {
            return y + H;
        }
    }

    /**
     * @param vx, vy, vw the map area
     * @param topOffset  where the waypoints panel would start below the map's top edge without the button (it clears the zoom readout)
     * @param panelW     the waypoints panel's width
     */
    static Place place(int vx, int vy, int vw, int topOffset, int panelW) {
        int right = vx + vw - MapToolsHook.waypointsMargin();
        return new Place(Math.max(vx, right - Math.min(W, panelW)), vy + topOffset, Math.min(W, panelW));
    }

    /** The top offset of the waypoints panel: pushed below the button while the button is there. */
    static int panelOffset(int topOffset, boolean buttonShown) {
        return buttonShown ? topOffset + H + GAP : topOffset;
    }

    private PaintButtonLayout() {}
}
