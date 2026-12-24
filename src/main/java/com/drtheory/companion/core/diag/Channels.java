package com.drtheory.companion.core.diag;

import com.drtheory.companion.core.id.Id;
import java.util.List;
import java.util.function.Consumer;

/**
 * The capture channels, named by the module that produces their rows ({@code drtcompanion:<module>/<name>}). The Debug
 * module owns the switches and the files; it installs the gates and the sink at start. File names are those of the
 * session folder and must not change.
 */
public final class Channels {

    public static final Channel ENTITIES = new Channel(Id.of("debug", "entities"), "entities.jsonl");
    public static final Channel CONTAINERS = new Channel(Id.of("debug", "containers"), "containers.jsonl");
    public static final Channel HUD = new Channel(Id.of("debug", "hud"), "hud.jsonl");
    public static final Channel ACTION_BAR = new Channel(Id.of("capture", "action_bar"), "actionbar.jsonl");
    public static final Channel DIALOGS = new Channel(Id.of("debug", "dialogs"), "dialogs.jsonl");
    public static final Channel PARTICLES = new Channel(Id.of("debug", "particles"), "particles.jsonl");
    public static final Channel SOUNDS = new Channel(Id.of("debug", "sounds"), "particles.jsonl");
    public static final Channel PROBES = new Channel(Id.of("capture", "probes"), "particles.jsonl");
    public static final Channel CHANNELS = new Channel(Id.of("debug", "channels"), "channels.jsonl");
    public static final Channel PERF = new Channel(Id.of("map", "perf"), "perf.jsonl");
    public static final Channel EVENTS = new Channel(Id.of("hud", "events"), "hud.jsonl");

    private static final List<Channel> ALL =
            List.of(ENTITIES, CONTAINERS, HUD, ACTION_BAR, DIALOGS, PARTICLES, SOUNDS, PROBES, CHANNELS, PERF, EVENTS);

    private static volatile Consumer<ChannelRow> sink = row -> {};

    /** Every channel, in declaration order. */
    public static List<Channel> all() {
        return ALL;
    }

    /** At least one channel is enabled and a world is loaded. */
    public static boolean any() {
        for (Channel c : ALL) if (c.on()) return true;
        return false;
    }

    /** Installs where rows go (the Debug module's session writer); {@code null} drops them again. */
    public static void sink(Consumer<ChannelRow> s) {
        sink = s != null ? s : row -> {};
    }

    static Consumer<ChannelRow> sink() {
        return sink;
    }

    private Channels() {}
}
