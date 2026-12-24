package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.ui.FitText;

/** The F3-style line of the map's work (ms per second per subsystem of the last 10 s), at the bottom of the fullscreen map, while debug logging is on. */
final class MapPerfLine {

    static void draw(Painter g, MapOverlayView v) {
        if (!Channels.PERF.on()) return;
        String line = Perf.line("map");
        if (line.isEmpty()) return;
        String shown = FitText.cut(g, line, v.width() - 8, 1f);
        int y = v.top() + v.height() - 12;
        MapDraw.rect(g, v.left() + 2, y - 1, v.left() + 6 + MapDraw.width(g, shown), y + 10, MapTokens.PLATE_STRONG);
        MapDraw.text(g, shown, v.left() + 4, y, MapTokens.LIGHT_GREY, false);
    }

    private MapPerfLine() {}
}
