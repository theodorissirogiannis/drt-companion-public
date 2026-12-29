package com.drtheory.companion.feature.maptools.view;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.region.RegionColors;
import com.drtheory.companion.feature.map.region.RegionPaint;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.feature.maptools.model.PaintTool;
import com.drtheory.companion.ui.CoreTokens;

/** Paint mode's drawing on the map itself: the chunk grid and the brush outline under the cursor. */
final class PaintMapView {

    private static final ColourToken ERASE = MapTokens.ERASE;

    private PaintMapView() {}

    /** The chunk grid and the brush under the cursor; call inside the map's scissor. */
    static void draw(
            Painter g,
            MapOverlayView v,
            PaintTool tool,
            int brush,
            boolean erasing,
            String selArea,
            String selSub,
            boolean overPanel) {
        double chunkPx = 16 * v.zoom();
        int step = 1;
        while (chunkPx * step < 6) step *= 2;
        int c0x = (int) Math.floor(v.worldX(v.left()) / 16.0),
                c1x = (int) Math.ceil(v.worldX(v.left() + v.width()) / 16.0);
        int c0z = (int) Math.floor(v.worldZ(v.top()) / 16.0),
                c1z = (int) Math.ceil(v.worldZ(v.top() + v.height()) / 16.0);
        for (int c = Math.floorDiv(c0x, step) * step; c <= c1x; c += step) {
            int sx = (int) Math.round(v.screenX(c * 16.0));
            MapDraw.rect(g, sx, v.top(), sx + 1, v.top() + v.height(), CoreTokens.HOVER);
        }
        for (int c = Math.floorDiv(c0z, step) * step; c <= c1z; c += step) {
            int sy = (int) Math.round(v.screenY(c * 16.0));
            MapDraw.rect(g, v.left(), sy, v.left() + v.width(), sy + 1, CoreTokens.HOVER);
        }
        if (!v.mouseInside() || overPanel) return;
        long c = RegionPaint.pack(
                (int) Math.floor(v.worldX(v.mouseX()) / 16.0), (int) Math.floor(v.worldZ(v.mouseY()) / 16.0));
        int r = tool == PaintTool.BRUSH ? (brush - 1) / 2 : 0, cx = RegionPaint.cx(c), cz = RegionPaint.cz(c);
        int x0 = (int) Math.round(v.screenX((cx - r) * 16.0)), x1 = (int) Math.round(v.screenX((cx + r + 1) * 16.0));
        int y0 = (int) Math.round(v.screenY((cz - r) * 16.0)), y1 = (int) Math.round(v.screenY((cz + r + 1) * 16.0));
        ColourToken col = erasing
                ? ERASE
                : selArea == null ? CoreTokens.WHITE : MapTokens.data(RegionColors.argb(selArea, selSub, 0xFF));
        MapDraw.rect(g, x0, y0, x1, y0 + 1, col);
        MapDraw.rect(g, x0, y1 - 1, x1, y1, col);
        MapDraw.rect(g, x0, y0, x0 + 1, y1, col);
        MapDraw.rect(g, x1 - 1, y0, x1, y1, col);
        MapDraw.rect(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, MapTokens.data((col.argb() & 0xFFFFFF) | 0x22000000));
    }
}
