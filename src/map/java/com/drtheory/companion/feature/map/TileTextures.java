package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.diag.Perf;

/**
 * The GPU side of the map: one {@link MapTexture} per tile in a bounded LRU (32 x 1 MB), created and refreshed from the
 * tile's CPU pixels. A refresh copies 262 144 pixels, so at most {@value #UPLOADS_PER_FRAME} per frame
 * ({@link #beginFrame()}); a tile over budget keeps drawing its older texture (or nothing if it has none yet).
 * Evicting releases the texture. Main (render) thread only.
 */
public final class TileTextures {

    public static final int UPLOADS_PER_FRAME = 2;

    private static final class Slot {
        final MapTexture tex;
        int version = -1;

        Slot(MapTexture tex) {
            this.tex = tex;
        }
    }

    private final String prefix;
    private final LruCache<TileKey, Slot> cache;
    private int budget = UPLOADS_PER_FRAME;

    /** @param prefix texture-name prefix, unique per store (e.g. "live") */
    public TileTextures(String prefix, int maxTextures) {
        this.prefix = prefix;
        this.cache = new LruCache<>(maxTextures, (k, s) -> s.tex.close());
    }

    /** Resets the per-frame upload budget; call once per rendered frame before {@link #get}. */
    public void beginFrame() {
        budget = UPLOADS_PER_FRAME;
    }

    /** The texture showing this tile, or null when the tile isn't loaded yet (or has no texture and the budget is spent). */
    public MapTexture get(TileKey key, MapTile tile) {
        if (!tile.isReady()) return null;
        Slot s = cache.get(key);
        if (s != null && s.version == tile.version()) return s.tex;
        if (budget <= 0) return s == null ? null : s.tex;
        budget--;
        long upT = Perf.start();
        if (s == null) {
            s = new Slot(new MapTexture(prefix + "/" + key.textureName(), MapTile.SIZE, MapTile.SIZE));
            cache.put(key, s);
        }
        s.tex.setPixels(tile.pixels());
        s.tex.upload();
        s.version = tile.version();
        Perf.end(MapPerfKeys.TEXTURE_UPLOAD, upT);
        return s.tex;
    }

    /** Releases every texture (disconnect). */
    public void clear() {
        cache.clear();
    }
}
