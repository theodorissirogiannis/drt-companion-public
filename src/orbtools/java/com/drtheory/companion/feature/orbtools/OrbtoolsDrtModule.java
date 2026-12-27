package com.drtheory.companion.feature.orbtools;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.orbing.OrbToolsHook;
import java.util.List;

/**
 * The maintainer orb tools (not part of the shipped jar): the Sample page of the orbing panel, which uses the chosen orb on the
 * marked item X times and records every result in {@code orbtools/samples.jsonl}. It requires the orbing module and plugs into the
 * panel through {@link OrbToolsHook}; without it the panel has no Sample page. Build it in with {@code -Pdrt.modules=all,orbtools}.
 */
public final class OrbtoolsDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:orbtools}. */
    public static final Id ID = Id.of("orbtools");

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.orbtools",
                        ModuleDescriptor.Stage.EXPERIMENTAL,
                        "0",
                        List.of(Id.of("orbing")),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.SESSION,
                        Id.of("orbing"))
                .withOrder(75);
    }

    @Override
    public void register(ModuleContext ctx) {
        OrbToolsHook.install(new OrbToolsImpl(SampleLog.live()));
    }
}
