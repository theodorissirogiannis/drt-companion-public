package com.drtheory.companion.app.host;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

/** The host's own Fabric listeners: the one place a module's screens and game exit reach Fabric's events. */
public final class FabricHost {

    /** Registers the single screen listener that calls every module's screen hooks. */
    public static void installScreens(ScreenHooks hooks) {
        FabricScreens.install(hooks);
    }

    /** Runs {@code stop} when the game is closing. */
    public static void installLifecycle(Runnable stop) {
        ClientLifecycleEvents.CLIENT_STOPPING.register(m -> stop.run());
    }

    private FabricHost() {}
}
