package com.drtheory.companion.app;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * One part of the mod as the composition root sees it. Every hook is optional; {@link Features} calls them in the
 * order it lists them.
 */
public interface Feature {

    /** Once at startup, after the config is loaded (registers the feature's own Fabric callbacks). */
    default void init() {}

    /** Every client tick, subject to the gate of its {@link Features.Tick} entry. */
    default void tick(Minecraft mc) {}

    /** On disconnect from a server: forget per-world state. */
    default void reset() {}

    /** When the game is closing: flush and close what the feature holds open. */
    default void onStop() {}

    /** A feature that only initialises. */
    static Feature initOnly(Runnable init) {
        return new Feature() {
            @Override
            public void init() {
                init.run();
            }
        };
    }

    /** A feature that only ticks. */
    static Feature ticking(Consumer<Minecraft> tick) {
        return new Feature() {
            @Override
            public void tick(Minecraft mc) {
                tick.accept(mc);
            }
        };
    }

    /** A feature that only forgets its per-world state on disconnect. */
    static Feature resetting(Runnable reset) {
        return new Feature() {
            @Override
            public void reset() {
                reset.run();
            }
        };
    }

    /** A feature that only does something when the game closes. */
    static Feature stopping(Runnable stop) {
        return new Feature() {
            @Override
            public void onStop() {
                stop.run();
            }
        };
    }
}
