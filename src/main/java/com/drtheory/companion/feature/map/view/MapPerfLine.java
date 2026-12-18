package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.debug.DebugStreams.Stream;
import com.drtheory.companion.feature.map.MapPerf;
import com.drtheory.companion.ui.FitText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The F3-style line of the map's work (ms per second per subsystem of the last 10 s), at the bottom of the fullscreen map, while debug logging is on. */
final class MapPerfLine {

    static void draw(GuiGraphicsExtractor g, Font font, MapOverlayView v) {
        if (!DebugStreams.on(Stream.PERF)) return;
        String line = MapPerf.line();
        if (line.isEmpty()) return;
        String shown = FitText.cut(font, line, v.width() - 8);
        int y = v.top() + v.height() - 12;
        g.fill(v.left() + 2, y - 1, v.left() + 6 + font.width(shown), y + 10, 0xB0101318);
        g.text(font, shown, v.left() + 4, y, 0xFF9CA3AF, false);
    }

    private MapPerfLine() {}
}
