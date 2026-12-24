package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.feature.map.MapSource;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.model.GridLines;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.ReadoutText;
import com.drtheory.companion.ui.CoreTokens;
import java.util.List;
import net.minecraft.network.chat.Component;

/** The map's drawn furniture: the tile / chunk grid, the scale bar with the zoom readout and the "Show sources" key. */
final class MapChromeView {

    private MapChromeView() {}

    static void drawGrid(Painter g, MapView view, MapFrame f) {
        GridLines gl = GridLines.of(view, f);
        for (int sx : gl.chunkX()) g.fill(sx, f.vy(), 1, f.vh(), MapTokens.CHUNK_GRID);
        for (int sy : gl.chunkY()) g.fill(f.vx(), sy, f.vw(), 1, MapTokens.CHUNK_GRID);
        for (int sx : gl.tileX()) g.fill(sx, f.vy(), 1, f.vh(), CoreTokens.SEL);
        for (int sy : gl.tileY()) g.fill(f.vx(), sy, f.vw(), 1, CoreTokens.SEL);
    }

    static void drawScaleBar(Painter g, MapView view, MapFrame f) {
        int blocks = MapView.scaleBlocks(view.zoom(), 60);
        int len = (int) Math.round(blocks * view.zoom());
        int tw = Math.max(len, MapDraw.width(g, blocks + " blocks"));
        int x = f.vx() + f.vw() - 8 - tw, y = f.vy() + f.vh() - 10; // bottom right: the menu row is bottom left
        MapDraw.rect(g, x - 2, y - 11, x + tw + 3, y + 5, MapTokens.LABEL_PLATE);
        MapDraw.rect(g, x, y, x + len, y + 1, CoreTokens.WHITE);
        MapDraw.rect(g, x, y - 3, x + 1, y + 1, CoreTokens.WHITE);
        MapDraw.rect(g, x + len - 1, y - 3, x + len, y + 1, CoreTokens.WHITE);
        MapDraw.text(g, blocks + " blocks", x, y - 11 + 1, CoreTokens.TEXT, false);
        String zt = ReadoutText.fmtZoom(view.zoom()) + " px/block";
        MapDraw.text(
                g,
                zt,
                f.vx() + f.vw() - 6 - MapDraw.width(g, zt),
                f.vy() + 6,
                CoreTokens.TAB_TEXT,
                true); // top right of the map
    }

    /** N, E, S, W on the middle of the map's four edges (the map is north-up). */
    static void drawCompass(Painter g, MapFrame f) {
        int cx = f.vx() + f.vw() / 2, cy = f.vy() + f.vh() / 2;
        letter(g, "N", cx, f.vy() + 3);
        letter(g, "S", cx, f.vy() + f.vh() - 14);
        letter(g, "W", f.vx() + 8, cy - 5);
        letter(g, "E", f.vx() + f.vw() - 8, cy - 5);
    }

    private static void letter(Painter g, String text, int cx, int top) {
        int tw = MapDraw.width(g, text);
        MapDraw.rect(g, cx - tw / 2 - 3, top, cx + (tw + 1) / 2 + 3, top + 11, MapTokens.LABEL_PLATE);
        MapDraw.text(g, text, cx - tw / 2, top + 2, CoreTokens.TEXT, true);
    }

    /** Each side of the banner stays clear of the pending line (left) and the Paint regions button (right). */
    private static final int BANNER_SIDE = 140, BANNER_MAX_LINES = 3;

    /**
     * The banner under the compass while the map pack is missing or lacks a folder ({@code text}, from {@code MapModule.packBanner}). It
     * wraps inside the free middle of the map, and the hover shows the missing areas ({@code tip}).
     */
    static void drawPackBanner(Painter g, MapFrame f, String text, String tip, double mouseX, double mouseY) {
        int free = Math.max(120, f.vw() - 2 * BANNER_SIDE);
        List<String> lines = TextFit.wrap(text, free - 8, t -> MapDraw.width(g, t));
        if (lines.size() > BANNER_MAX_LINES) lines = lines.subList(0, BANNER_MAX_LINES);
        int tw = 0;
        for (String l : lines) tw = Math.max(tw, MapDraw.width(g, l));
        int h = lines.size() * 10 + 6, x = f.vx() + f.vw() / 2 - tw / 2 - 4, y = f.vy() + 20;
        MapDraw.rect(g, x, y, x + tw + 8, y + h, MapTokens.PACK_BANNER_BG);
        for (int i = 0; i < lines.size(); i++)
            MapDraw.text(g, lines.get(i), x + 4, y + 3 + i * 10, MapTokens.GOLD, true);
        if (tip != null && mouseX >= x && mouseX < x + tw + 8 && mouseY >= y && mouseY < y + h)
            g.hoverTooltip(List.of(Component.literal(tip)), (int) mouseX, (int) mouseY);
    }

    /** Colour key of "Show sources" under the zoom readout. */
    static void drawLegend(Painter g, MapFrame f) {
        int x = f.vx() + f.vw() - 6, y = f.vy() + 17;
        MapSource[] all = MapSource.values();
        for (int i = all.length - 1; i >= 0; i--) {
            int w = MapDraw.width(g, all[i].label);
            x -= w;
            MapDraw.text(g, all[i].label, x, y, CoreTokens.TEXT, true);
            x -= 12;
            MapDraw.rect(g, x, y + 1, x + 8, y + 4, MapTokens.data(0xFF000000 | all[i].rgb));
            x -= 6;
        }
    }
}
