package com.drtheory.companion.feature.map.packs.api;

import com.drtheory.companion.feature.map.TileKey;
import com.drtheory.companion.feature.map.TileSource;
import java.io.IOException;
import java.util.List;
import java.util.Set;

/** The loaded map pack, read-only: its worlds, layers, tiles and observation files. */
public interface MapPack extends TileSource, AutoCloseable {

    /** The pack's version string ({@code pack.json}), or "" when it has none. */
    String packVersion();

    Set<String> worlds();

    List<String> layers(String world);

    /** The packed tile coordinates of {@code world}/{@code layer}. */
    Set<Long> tiles(String world, String layer);

    boolean has(TileKey key);

    /** The PNG bytes of one tile as stored. */
    byte[] readPng(TileKey key) throws IOException;

    /** The worlds that have an {@code observations/} folder. */
    Set<String> observationWorlds();

    /** One observation file as text, or null. */
    String observation(String world, String name);

    /** One observation file as bytes, or null. */
    byte[] observationBytes(String world, String name);

    /** Advances the tile loading (every tick). */
    void tick();

    @Override
    void close();
}
