package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.map.MapIconKeys;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.places.BeaconStore.Beacon;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.feature.map.view.MapIcons;
import com.drtheory.companion.feature.map.view.MapLayerToggles;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.feature.map.view.MapText;
import com.drtheory.companion.ui.CoreTokens;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * The beacons of a conquest map (big map and minimap, through {@link MapOverlayView}): the beacon item inside a square ring in
 * the beam's colour; an inactive beacon (no beam last time it was seen) has its picture and ring dimmed, on every layer. The big map shows them while the "Beacons" row of the MARKERS menu is on (the
 * minimap draws them whatever it says, like its other own families). Hover on the big map: colour, active / inactive, coordinates, distance.
 */
public final class MapBeaconOverlay implements MapLayer {

    public static final MapLayer INSTANCE = new MapBeaconOverlay();

    @Override
    public Slot slot() {
        return Slot.POINTS;
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public void drawBig(Painter g, MapOverlayView v, boolean live) {
        draw(g, v);
    }

    @Override
    public void drawMini(Painter g, MapOverlayView v) {
        if (WorldOptions.minimapAllows(v.world(), WorldOptions.MM_BEACONS)) draw(g, v);
    }

    private static final int ICON = 16, ICON_MINI = 10, COMPACT_BELOW = 300;
    private static final ColourToken INACTIVE_TINT = MapTokens.BEACON_INACTIVE_TINT,
            INACTIVE_DIM = MapTokens.PANEL_DIMMER;
    private static final ColourToken INACTIVE_PLATE = MapTokens.BEACON_INACTIVE_PLATE;

    public static void draw(Painter g, MapOverlayView v) {
        boolean fullscreen = v.mouseX() > Integer.MIN_VALUE / 4;
        if (!Beacons.allowed(v.world()) || !MarkerFilter.groupOn(v.world(), MarkerGroup.BEACONS)) return;
        List<Beacon> all = Beacons.list(v.world());
        if (all.isEmpty()) return;
        int size = v.width() < COMPACT_BELOW ? ICON_MINI : ICON, r = size / 2;
        boolean hoverOk = v.mouseInside() && !MapLayerToggles.over(v.mouseX(), v.mouseY());
        Beacon hovered = null;
        for (Beacon b : all) {
            int sx = (int) Math.round(v.screenX(b.x() + 0.5)), sy = (int) Math.round(v.screenY(b.z() + 0.5));
            if (!v.overlaps(sx - r - 2, sy - r - 2, sx + r + 2, sy + r + 2)) continue;
            int rgb = b.rgb() & 0xFFFFFF, ring = size >= ICON ? 2 : 1;
            int ringRgb = b.active() ? rgb : dim(rgb);
            frame(
                    g,
                    sx - r - ring,
                    sy - r - ring,
                    sx + r + ring,
                    sy + r + ring,
                    ring,
                    MapTokens.data(
                            0xFF000000 | ringRgb)); // the beam colour round the icon: the cue for which beacon is which
            MapDraw.rect(g, sx - r, sy - r, sx + r, sy + r, b.active() ? MapTokens.PANEL_DIM : INACTIVE_PLATE);
            MapIcons.tex(
                    g,
                    MapIconKeys.group(MarkerGroup.BEACONS),
                    sx,
                    sy,
                    size,
                    b.active() ? CoreTokens.WHITE : INACTIVE_TINT);
            if (!b.active())
                MapDraw.rect(
                        g,
                        sx - r,
                        sy - r,
                        sx + r,
                        sy + r,
                        INACTIVE_DIM); // an item is drawn opaque: dim it with a plate
            if (fullscreen && hoverOk && Math.abs(v.mouseX() - sx) <= r + 2 && Math.abs(v.mouseY() - sy) <= r + 2)
                hovered = b;
        }
        if (fullscreen && hovered != null) g.hoverTooltip(tooltip(hovered), v.mouseX(), v.mouseY());
    }

    /** The colour at 35 % toward dark grey: an inactive beacon. */
    static int dim(int rgb) {
        int r = (rgb >> 16) & 255, gr = (rgb >> 8) & 255, b = rgb & 255;
        return (((r * 35 + 60 * 65) / 100) << 16) | (((gr * 35 + 60 * 65) / 100) << 8) | ((b * 35 + 60 * 65) / 100);
    }

    static List<Component> tooltip(Beacon b) {
        List<Component> l = new ArrayList<>();
        l.add(Component.literal("Beacon (" + BeaconColors.name(b.rgb()) + ")")
                .withStyle(s -> s.withColor(b.rgb() & 0xFFFFFF).withBold(true)));
        l.add(Component.literal(b.active() ? "Active" : "Inactive (last seen)")
                .withStyle(s -> s.withColor(b.active() ? 0x4ADE80 : 0x9CA3AF)));
        l.add(Component.literal(
                b.x() + ", " + b.y() + ", " + b.z() + "  ·  " + MapText.distance(b.x() + 0.5, b.z() + 0.5)));
        return l;
    }

    /** A hollow square of the given thickness. */
    private static void frame(Painter g, int x0, int y0, int x1, int y1, int t, ColourToken argb) {
        MapDraw.rect(g, x0, y0, x1, y0 + t, argb);
        MapDraw.rect(g, x0, y1 - t, x1, y1, argb);
        MapDraw.rect(g, x0, y0 + t, x0 + t, y1 - t, argb);
        MapDraw.rect(g, x1 - t, y0 + t, x1, y1 - t, argb);
    }

    private MapBeaconOverlay() {}
}
