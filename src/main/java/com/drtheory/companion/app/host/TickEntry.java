package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.diag.Perf;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * One entry of the computed tick sequence.
 *
 * @param id name in the failure log and the pinned sequence
 * @param gate when it runs
 * @param perf the shared timer it is also measured in, or null; consecutive entries with the same timer share one
 *     measurement (the gate is evaluated inside it, so a skipped entry still counts a call)
 * @param body what runs
 * @param key the entry's own timer ({@code tick:<id>}), measured on every run and shown as a profiler zone
 */
public record TickEntry(String id, TickGate gate, Perf.@Nullable Key perf, Consumer<Minecraft> body, Perf.Key key) {

    /** An entry timed under the host's own owner (tests; the registry passes the registering owner's key). */
    public TickEntry(String id, TickGate gate, Perf.@Nullable Key perf, Consumer<Minecraft> body) {
        this(id, gate, perf, body, Perf.contribution("tick", "host", id));
    }
}
