package com.drtheory.companion.app;

import com.drtheory.companion.app.host.ModuleHost;
import com.drtheory.companion.app.host.ModuleHost.Candidate;
import java.util.ArrayList;
import java.util.List;

/**
 * The modules built into the core rather than listed under {@code drtcompanion:module} in {@code fabric.mod.json}: none
 * (every module, Quality of Life included, is carved into its own source set and discovered through its entrypoint).
 * {@code app} is the only place that starts features.
 */
final class BuiltInModules {

    /** The origin shown for them in the Modules tab. */
    static final String ORIGIN = "drtcompanion";

    private BuiltInModules() {}

    /** One candidate per built-in module: none. */
    static List<Candidate> candidates() {
        return List.of();
    }

    /** The built-in modules, then every {@code drtcompanion:module} entrypoint of the loaded mods. */
    static List<Candidate> withFabric() {
        List<Candidate> out = new ArrayList<>(candidates());
        out.addAll(ModuleHost.fabricCandidates());
        return out;
    }
}
