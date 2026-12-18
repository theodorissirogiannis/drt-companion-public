package com.drtheory.companion.feature.debug;

import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Lang;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;

/**
 * The Debug module's capture streams: one switch each ({@code debug.<key>} in the config), all under the module switch
 * ({@code modules.debug}). A stream that is off writes nothing; a session folder is only created by the first row of a stream that is on.
 */
public final class DebugStreams {

    /** One kind of captured rows: the file it goes to and its switch. */
    public enum Stream {
        ENTITIES("entities.jsonl", Settings.DEBUG_ENTITIES),
        CONTAINERS("containers.jsonl", Settings.DEBUG_CONTAINERS),
        HUD("hud.jsonl", Settings.DEBUG_HUD),
        ACTION_BAR("actionbar.jsonl", Settings.DEBUG_ACTION_BAR),
        DIALOGS("dialogs.jsonl", Settings.DEBUG_DIALOGS),
        PARTICLES("particles.jsonl", Settings.DEBUG_PARTICLES),
        SOUNDS("particles.jsonl", Settings.DEBUG_SOUNDS),
        PROBES("particles.jsonl", Settings.DEBUG_PROBES),
        CHANNELS("channels.jsonl", Settings.DEBUG_CHANNELS),
        PERF("perf.jsonl", Settings.DEBUG_PERF),
        EVENTS("hud.jsonl", Settings.DEBUG_EVENTS);

        private final String file;
        private final Setting<Boolean> setting;

        Stream(String file, Setting<Boolean> setting) {
            this.file = file;
            this.setting = setting;
        }

        /** What the stream records, for its Settings row. */
        public String description() {
            return Lang.get("drtcompanion.debug.stream." + name().toLowerCase(java.util.Locale.ROOT) + ".desc");
        }

        public String file() {
            return file;
        }

        public Setting<Boolean> setting() {
            return setting;
        }

        public String label() {
            return Lang.get("drtcompanion.debug.stream." + name().toLowerCase(java.util.Locale.ROOT) + ".name");
        }
    }

    /** Whether the stream writes: the module is on and the stream's own switch (the world is not looked at). */
    public static boolean enabled(Stream s) {
        return Settings.MODULE_DEBUG.get() && s.setting.get();
    }

    /** Whether any stream writes. */
    public static boolean anyEnabled() {
        for (Stream s : Stream.values()) if (enabled(s)) return true;
        return false;
    }

    /** The stream writes and a world is loaded. */
    public static boolean on(Stream s) {
        return enabled(s) && inWorld();
    }

    /** At least one stream writes and a world is loaded (a session may run). */
    public static boolean any() {
        return anyEnabled() && inWorld();
    }

    private static BooleanSupplier world = () -> Minecraft.getInstance().level != null;

    private static boolean inWorld() {
        return world.getAsBoolean();
    }

    /** Tests: answers "a world is loaded" without a client; {@code null} puts the real check back. */
    static void worldForTests(BooleanSupplier w) {
        world = w != null ? w : () -> Minecraft.getInstance().level != null;
    }

    private DebugStreams() {}
}
