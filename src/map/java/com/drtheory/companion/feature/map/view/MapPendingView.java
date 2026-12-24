package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.PendingStatus;
import com.drtheory.companion.ui.CoreTokens;

/** The pending-chests line and its Next button, top left of the map under the search box. */
final class MapPendingView {

    private MapPendingView() {}

    static void draw(
            Painter g,
            MapFrame f,
            PendingStatus status,
            String world,
            boolean searchActive,
            long now,
            double mouseX,
            double mouseY) {
        int vx = f.vx(), vw = f.vw();
        int y = f.vy() + 5 + MapSearchBox.HEIGHT + 3; // under the search box (hidden while it lists results)
        status.clearArea();
        if (searchActive) return;
        String pending = MapPending.line(world);
        if (pending.isEmpty()) return;
        int tw = Math.min(MapDraw.width(g, pending), vw - 100), bw = MapDraw.width(g, "Next (N)") + 8;
        MapDraw.rect(g, vx + 4, y - 2, vx + 8 + tw, y + 10, MapTokens.PLATE_STRONG);
        MapDraw.text(g, pending, vx + 6, y, MapTokens.PENDING_GOLD, false);
        boolean hov = mouseX >= vx + 4 && mouseX < vx + 12 + tw + bw && mouseY >= y - 2 && mouseY < y + 10;
        MapDraw.rect(
                g, vx + 10 + tw, y - 2, vx + 10 + tw + bw, y + 10, hov ? MapTokens.HOVER_ROW : MapTokens.BUTTON_IDLE);
        MapDraw.text(g, "Next (N)", vx + 14 + tw, y, CoreTokens.TEXT, false);
        status.setArea(vx + 4, y - 2, vx + 10 + tw + bw, y + 10);
        y += 13;
        String walk = status.line(now);
        if (!walk.isEmpty()) {
            MapDraw.rect(
                    g,
                    vx + 4,
                    y - 2,
                    vx + 8 + Math.min(MapDraw.width(g, walk), vw - 100),
                    y + 10,
                    MapTokens.PLATE_STRONG);
            MapDraw.text(g, walk, vx + 6, y, MapTokens.PENDING_GOLD, false);
        }
    }
}
