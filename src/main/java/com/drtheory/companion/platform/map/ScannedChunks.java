package com.drtheory.companion.platform.map;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The chunks the map scans, as a feed other modules listen to without knowing the map: the map publishes each scanned
 * chunk (once per scan, also for a chunk scanned before), on the main thread, and the listeners hear it in registration
 * order. With no map module nothing is published.
 */
public final class ScannedChunks {
    private static final List<Consumer<LevelChunk>> LISTENERS = new CopyOnWriteArrayList<>();

    private ScannedChunks() {}

    /** Calls {@code listener} for every chunk published from now on, in registration order. */
    public static void listen(Consumer<LevelChunk> listener) {
        LISTENERS.add(listener);
    }

    /** Hands a scanned chunk to every listener (the map's scanner). */
    public static void publish(LevelChunk chunk) {
        for (Consumer<LevelChunk> l : LISTENERS) l.accept(chunk);
    }

    /** How many listeners are registered (the wiring test). */
    public static int listeners() {
        return LISTENERS.size();
    }
}
