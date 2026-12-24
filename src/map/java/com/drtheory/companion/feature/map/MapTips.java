package com.drtheory.companion.feature.map;

import java.util.ArrayList;
import java.util.List;

/**
 * The fullscreen map's controls tips, one per line, for the "(i)" icon's tooltip. Plain sentences: no "-", "~", "·", "|" or other
 * separator symbols between them or inside them. Pure.
 */
public final class MapTips {

    /** The tips; {@code paint} adds the region paint tool's key when that tool is on. */
    public static List<String> lines(boolean paint) {
        List<String> out = new ArrayList<>(List.of(
                "Drag to pan",
                "Scroll to zoom around the cursor",
                "Page Up and Page Down change the height band",
                "Right click to set a waypoint or copy coordinates",
                "Space centres the map on you",
                "Slash opens the search",
                "N jumps to the next pending chest"));
        if (paint) out.add("P paints regions");
        return out;
    }

    private MapTips() {}
}
