package com.drtheory.companion.platform.debug;

import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.Channel;
import com.drtheory.companion.core.diag.Channels;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;

/**
 * The Debug module's capture streams: one switch each ({@code debug.<key>} in the config), all under the module switch
 * ({@code modules.debug}). A stream that is off writes nothing; a session folder is only created by the first row of a stream that is on.
 */
public final class DebugStreams {

    /** One kind of captured rows: the file it goes to and its switch. */
    public enum Stream {
        ENTITIES(Channels.ENTITIES, Settings.DEBUG_ENTITIES),
        CONTAINERS(Channels.CONTAINERS, Settings.DEBUG_CONTAINERS),
        HUD(Channels.HUD, Settings.DEBUG_HUD),
        ACTION_BAR(Channels.ACTION_BAR, Settings.DEBUG_ACTION_BAR),
        DIALOGS(Channels.DIALOGS, Settings.DEBUG_DIALOGS),
        PARTICLES(Channels.PARTICLES, Settings.DEBUG_PARTICLES),
        SOUNDS(Channels.SOUNDS, Settings.DEBUG_SOUNDS),
        PROBES(Channels.PROBES, Settings.DEBUG_PROBES),
        CHANNELS(Channels.CHANNELS, Settings.DEBUG_CHANNELS),
        PERF(Channels.PERF, Settings.DEBUG_PERF),
        EVENTS(Channels.EVENTS, Settings.DEBUG_EVENTS);

        private final Channel channel;
        private final Setting<Boolean> setting;

        Stream(Channel channel, Setting<Boolean> setting) {
            this.channel = channel;
            this.setting = setting;
        }

        /** The channel other modules write this stream's rows to. */
        public Channel channel() {
            return channel;
        }

        public String file() {
            return channel.file();
        }

        public Setting<Boolean> setting() {
            return setting;
        }
    }

    /** Installs the stream switches and the world check into the channels (once at start; tests call it too). */
    public static void install() {
        for (Stream s : Stream.values())
            s.channel.gate(() -> Settings.MODULE_DEBUG.get() && s.setting.get(), DebugStreams::inWorld);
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
        return s.channel.on();
    }

    /** At least one stream writes and a world is loaded (a session may run). */
    public static boolean any() {
        return Channels.any();
    }

    private static BooleanSupplier world = () -> Minecraft.getInstance().level != null;

    private static boolean inWorld() {
        return world.getAsBoolean();
    }

    /** Tests: answers "a world is loaded" without a client; {@code null} puts the real check back. */
    public static void worldForTests(BooleanSupplier w) {
        world = w != null ? w : () -> Minecraft.getInstance().level != null;
    }

    private DebugStreams() {}
}
