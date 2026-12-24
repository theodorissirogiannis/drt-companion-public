package com.drtheory.companion.feature.map;

/**
 * Something the map screen can read tiles from: the live store, a capture's store or the map pack. Main thread only;
 * a returned tile may still be loading ({@link MapTile#isReady()} false).
 */
public interface TileSource {

    /** The tile for a key: cached, or a new one that loads in the background. Ask only for tiles that exist. */
    MapTile get(TileKey key);

    /** The cached tile for a key without loading it, or null. */
    MapTile peek(TileKey key);
}
