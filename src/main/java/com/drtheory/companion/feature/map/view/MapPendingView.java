package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.PendingStatus;
import com.drtheory.companion.ui.Theme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The pending-chests line and its Next button, top left of the map under the search box. */
final class MapPendingView {

    private MapPendingView() {}

    static void draw(
            GuiGraphicsExtractor g,
            Font font,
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
        int tw = Math.min(font.width(pending), vw - 100), bw = font.width("Next (N)") + 8;
        g.fill(vx + 4, y - 2, vx + 8 + tw, y + 10, 0xB0101318);
        g.text(font, pending, vx + 6, y, 0xFFFFD34D, false);
        boolean hov = mouseX >= vx + 4 && mouseX < vx + 12 + tw + bw && mouseY >= y - 2 && mouseY < y + 10;
        g.fill(vx + 10 + tw, y - 2, vx + 10 + tw + bw, y + 10, hov ? 0xF0273244 : 0xE0141923);
        g.text(font, "Next (N)", vx + 14 + tw, y, Theme.TEXT, false);
        status.setArea(vx + 4, y - 2, vx + 10 + tw + bw, y + 10);
        y += 13;
        String walk = status.line(now);
        if (!walk.isEmpty()) {
            g.fill(vx + 4, y - 2, vx + 8 + Math.min(font.width(walk), vw - 100), y + 10, 0xB0101318);
            g.text(font, walk, vx + 6, y, 0xFFFFD34D, false);
        }
    }
}
