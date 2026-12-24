package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.domain.world.MapView;

/**
 * What a map overlay needs to know about the map it draws on, so the same overlay code serves the fullscreen map and the
 * minimap: the world <-> screen transform, the zoom (screen pixels per block), the viewport rectangle in GUI pixels, the
 * viewed world and layer, and the mouse. Overlays ({@link MapLiveOverlay}, {@link MapSpawnOverlay},
 * {@link MapRegionOverlay}) take only this, never {@code GuiMap} internals. Screen "y" is the world z axis (north up).
 * {@link #of} wraps the fullscreen map's {@link MapView}; the minimap implements the interface with its own transform
 * (axis-aligned maps only: outlines and boxes are drawn as rectangles).
 */
public interface MapOverlayView {

    /**
     * The frame's partial tick (0..1 between two game ticks): entities are drawn at {@code LivePos} of it, the same moment
     * the map is centred for.
     */
    default float partialTick() {
        return 1F;
    }

    /** Screen pixels per world block. */
    double zoom();

    /** Screen x of world x. */
    double screenX(double wx);

    /** Screen y of world z. */
    double screenY(double wz);

    /** World x at screen x. */
    double worldX(double sx);

    /** World z at screen y. */
    double worldZ(double sy);

    /** Viewport rectangle in GUI pixels (what overlays must stay inside). */
    int left();

    int top();

    int width();

    int height();

    /** The map world being viewed ({@code MapWorld} id). */
    String world();

    /** The layer being viewed ({@link MapLayers}: surface, cave, band_+n). */
    String layer();

    /** Mouse position in GUI pixels (may be outside the viewport). */
    int mouseX();

    int mouseY();

    default boolean contains(double sx, double sy) {
        return sx >= left() && sx < left() + width() && sy >= top() && sy < top() + height();
    }

    /** Whether the mouse is over the viewport. */
    default boolean mouseInside() {
        return contains(mouseX(), mouseY());
    }

    /** Whether a screen rectangle touches the viewport. */
    default boolean overlaps(double x0, double y0, double x1, double y1) {
        return x1 >= left() && x0 < left() + width() && y1 >= top() && y0 < top() + height();
    }

    /**
     * Whether something at height {@code y} shows on the viewed layer: everything on the surface and the caves layer; on
     * a height band what is at or below the band's top (a look straight down from its ceiling). Avalon City shows every height (see {@link MapLayers#showsEverywhere}).
     */
    default boolean showsHeight(double y) {
        if (MapLayers.showsEverywhere(world())) return true;
        Integer b = MapLayers.bandNumber(layer());
        return b == null || y <= MapLayers.bandMaxY(b) + 1;
    }

    /** The fullscreen map's view: {@code vcx / vcz} is the viewport centre on screen. */
    static MapOverlayView of(
            MapView view,
            double vcx,
            double vcz,
            String world,
            String layer,
            int vx,
            int vy,
            int vw,
            int vh,
            int mx,
            int my) {
        return of(view, vcx, vcz, world, layer, vx, vy, vw, vh, mx, my, 1F);
    }

    /** As above, for a frame at partial tick {@code pt}. */
    static MapOverlayView of(
            MapView view,
            double vcx,
            double vcz,
            String world,
            String layer,
            int vx,
            int vy,
            int vw,
            int vh,
            int mx,
            int my,
            float pt) {
        return new MapOverlayView() {
            public float partialTick() {
                return pt;
            }

            public double zoom() {
                return view.zoom();
            }

            public double screenX(double wx) {
                return view.screenX(wx, vcx);
            }

            public double screenY(double wz) {
                return view.screenZ(wz, vcz);
            }

            public double worldX(double sx) {
                return view.worldX(sx, vcx);
            }

            public double worldZ(double sy) {
                return view.worldZ(sy, vcz);
            }

            public int left() {
                return vx;
            }

            public int top() {
                return vy;
            }

            public int width() {
                return vw;
            }

            public int height() {
                return vh;
            }

            public String world() {
                return world;
            }

            public String layer() {
                return layer;
            }

            public int mouseX() {
                return mx;
            }

            public int mouseY() {
                return my;
            }
        };
    }
}
