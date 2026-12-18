package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.feature.map.MapSource;
import com.drtheory.companion.feature.map.MapView;
import com.drtheory.companion.feature.map.model.GridLines;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.ReadoutText;
import com.drtheory.companion.ui.Theme;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The map's drawn furniture: the tile / chunk grid, the scale bar with the zoom readout and the "Show sources" key. */
final class MapChromeView {

    private MapChromeView() {}

    static void drawGrid(GuiGraphicsExtractor g, MapView view, MapFrame f) {
        GridLines gl = GridLines.of(view, f);
        for (int sx : gl.chunkX()) g.fill(sx, f.vy(), sx + 1, f.vy() + f.vh(), 0x2238BDF8);
        for (int sy : gl.chunkY()) g.fill(f.vx(), sy, f.vx() + f.vw(), sy + 1, 0x2238BDF8);
        for (int sx : gl.tileX()) g.fill(sx, f.vy(), sx + 1, f.vy() + f.vh(), Theme.SEL);
        for (int sy : gl.tileY()) g.fill(f.vx(), sy, f.vx() + f.vw(), sy + 1, Theme.SEL);
    }

    static void drawScaleBar(GuiGraphicsExtractor g, Font font, MapView view, MapFrame f) {
        int blocks = MapView.scaleBlocks(view.zoom(), 60);
        int len = (int) Math.round(blocks * view.zoom());
        int tw = Math.max(len, font.width(blocks + " blocks"));
        int x = f.vx() + f.vw() - 8 - tw, y = f.vy() + f.vh() - 10; // bottom right: the menu row is bottom left
        g.fill(x - 2, y - 11, x + tw + 3, y + 5, 0x90101318);
        g.fill(x, y, x + len, y + 1, 0xFFFFFFFF);
        g.fill(x, y - 3, x + 1, y + 1, 0xFFFFFFFF);
        g.fill(x + len - 1, y - 3, x + len, y + 1, 0xFFFFFFFF);
        g.text(font, blocks + " blocks", x, y - 11 + 1, Theme.TEXT, false);
        String zt = ReadoutText.fmtZoom(view.zoom()) + " px/block";
        g.text(font, zt, f.vx() + f.vw() - 6 - font.width(zt), f.vy() + 6, 0xFFA0A8B8, true); // top right of the map
    }

    /** N, E, S, W on the middle of the map's four edges (the map is north-up). */
    static void drawCompass(GuiGraphicsExtractor g, Font font, MapFrame f) {
        int cx = f.vx() + f.vw() / 2, cy = f.vy() + f.vh() / 2;
        letter(g, font, "N", cx, f.vy() + 3);
        letter(g, font, "S", cx, f.vy() + f.vh() - 14);
        letter(g, font, "W", f.vx() + 8, cy - 5);
        letter(g, font, "E", f.vx() + f.vw() - 8, cy - 5);
    }

    private static void letter(GuiGraphicsExtractor g, Font font, String text, int cx, int top) {
        int tw = font.width(text);
        g.fill(cx - tw / 2 - 3, top, cx + (tw + 1) / 2 + 3, top + 11, 0x90101318);
        g.text(font, text, cx - tw / 2, top + 2, Theme.TEXT, true);
    }

    /** Each side of the banner stays clear of the pending line (left) and the Paint regions button (right). */
    private static final int BANNER_SIDE = 140, BANNER_MAX_LINES = 3;

    /**
     * The banner under the compass while the map pack is missing or lacks a folder ({@code text}, from {@code MapModule.packBanner}). It
     * wraps inside the free middle of the map, and the hover shows the missing areas ({@code tip}).
     */
    static void drawPackBanner(
            GuiGraphicsExtractor g, Font font, MapFrame f, String text, String tip, double mouseX, double mouseY) {
        int free = Math.max(120, f.vw() - 2 * BANNER_SIDE);
        List<String> lines = TextFit.wrap(text, free - 8, font::width);
        if (lines.size() > BANNER_MAX_LINES) lines = lines.subList(0, BANNER_MAX_LINES);
        int tw = 0;
        for (String l : lines) tw = Math.max(tw, font.width(l));
        int h = lines.size() * 10 + 6, x = f.vx() + f.vw() / 2 - tw / 2 - 4, y = f.vy() + 20;
        g.fill(x, y, x + tw + 8, y + h, 0xC0402010);
        for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x + 4, y + 3 + i * 10, 0xFFFBBF24, true);
        if (tip != null && mouseX >= x && mouseX < x + tw + 8 && mouseY >= y && mouseY < y + h)
            g.setComponentTooltipForNextFrame(font, List.of(Component.literal(tip)), (int) mouseX, (int) mouseY);
    }

    /** Colour key of "Show sources" under the zoom readout. */
    static void drawLegend(GuiGraphicsExtractor g, Font font, MapFrame f) {
        int x = f.vx() + f.vw() - 6, y = f.vy() + 17;
        MapSource[] all = MapSource.values();
        for (int i = all.length - 1; i >= 0; i--) {
            int w = font.width(all[i].label);
            x -= w;
            g.text(font, all[i].label, x, y, Theme.TEXT, true);
            x -= 12;
            g.fill(x, y + 1, x + 8, y + 4, 0xFF000000 | all[i].rgb);
            x -= 6;
        }
    }
}
