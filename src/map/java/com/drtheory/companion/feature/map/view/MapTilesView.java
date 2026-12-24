package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapPresets;
import com.drtheory.companion.feature.map.MapSource;
import com.drtheory.companion.feature.map.MapTile;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.PresetMask;
import com.drtheory.companion.feature.map.TileCoords;
import com.drtheory.companion.feature.map.TileKey;
import com.drtheory.companion.feature.map.TileStore;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.MapNav;
import java.util.List;

/** Draws the map's tiles and block sprites (one layer, or two bands merged under a preset) and owns their on-disk lists. */
final class MapTilesView {

    static final ColourToken MAP_BG = MapTokens.MAP_BG;
    private static final long REFRESH_MS = 2000L;

    /** Draws the tiles, sprites and player arrow; owns the on-disk tile lists of the viewed world / layer. */
    private final MapRenderer renderer = new MapRenderer(REFRESH_MS);
    /** The lower band of a merged preset view has its own tile lists. */
    private final MapRenderer renderer2 = new MapRenderer(REFRESH_MS);

    private final MapRenderer.Viewport vp = new MapRenderer.Viewport();
    private final PresetMask presetMask = new PresetMask();

    /** Whether the renderers draw block sprites lazily (the full map: from the chunk cache as it fills), not for the small maps. */
    void lazyBlocks(boolean on) {
        renderer.lazyBlocks(on);
        renderer2.lazyBlocks(on);
    }

    boolean due(long now) {
        return renderer.due(now);
    }

    void refresh(MapNav nav) {
        renderer.refresh(nav.world(), nav.layer());
        if (nav.presetView() != null && nav.presetView().merged())
            renderer2.refresh(nav.world(), nav.presetView().bottom().layer());
    }

    /** Which source the pixel under a block comes from (only tiles in memory are asked), or null. */
    MapSource sourceAt(MapNav nav, int bx, int bz) {
        TileStore store = MapModule.live();
        if (store == null) return null;
        TileKey key = new TileKey(nav.world(), nav.layer(), TileCoords.tile(bx), TileCoords.tile(bz));
        int[] px = new int[MapSource.values().length];
        for (MapRenderer.Src s : renderer.sources(store)) {
            MapTile t = s.store().peek(key);
            if (t != null && t.isReady()) px[s.id().ordinal()] = t.get(TileCoords.local(bx), TileCoords.local(bz));
        }
        return MapSource.pixelSource(px[MapSource.PACK.ordinal()], px[MapSource.LIVE.ordinal()]);
    }

    /** Paints everything outside the outline over the map content with the map's own background colour. */
    void drawMask(Painter g, MapNav nav, MapFrame f) {
        MapPresets.View pv = nav.presetView();
        if (pv == null) return;
        presetMask.outside(
                pv.areas(),
                nav.view().cx(),
                nav.view().cz(),
                nav.view().zoom(),
                f.vcx(),
                f.vcz(),
                f.vx(),
                f.vy(),
                f.vw(),
                f.vh(),
                (x0, y0, x1, y1) -> MapDraw.rect(g, x0, y0, x1, y1, MAP_BG));
    }

    /** Draws the tiles (and sprites, zoomed in) of the shown layer; returns how many tiles were drawn. */
    int draw(Painter g, TileStore store, MapNav nav, MapFrame f) {
        var view = nav.view();
        MapPresets.View pv = nav.presetView();
        vp.set(view.cx(), view.cz(), view.zoom(), f.vcx(), f.vcz(), f.vx(), f.vy(), f.vw(), f.vh());
        if (pv == null || !pv.merged()) return layer(g, renderer, store, view.sprites());
        // two bands merged: the lower band's tiles everywhere, then the upper band's tiles only inside the
        // upper outline (a scissor per row run), so where the outlines overlap the upper band wins; the mask
        // afterwards hides what is outside both outlines
        int tiles = layer(g, renderer2, store, view.sprites());
        int[] drawn = {0};
        presetMask.inside(
                List.of(pv.top()),
                view.cx(),
                view.cz(),
                view.zoom(),
                f.vcx(),
                f.vcz(),
                f.vx(),
                f.vy(),
                f.vw(),
                f.vh(),
                (x0, y0, x1, y1) -> {
                    g.pushClip(x0, y0, x1 - x0, y1 - y0);
                    drawn[0] += layer(g, renderer, store, view.sprites());
                    g.popClip();
                });
        return tiles + drawn[0];
    }

    private int layer(Painter g, MapRenderer r, TileStore store, boolean sprites) {
        int tiles = r.drawTiles(g, store, vp, MapRenderer.MAX_TILES, MapToolsHook.showSources());
        if (sprites) r.drawSprites(g, vp, MapRenderer.MAX_SPRITES);
        return tiles;
    }
}
