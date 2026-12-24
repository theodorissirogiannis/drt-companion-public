package com.drtheory.companion.api.v0;

/**
 * One module of the mod: the entrypoint class listed under {@code drtcompanion:module} in {@code fabric.mod.json}. The
 * host constructs it, reads {@link #descriptor()}, then calls {@link #register} once. A throw in any of the three marks
 * this module crashed; other modules are not affected. Experimental (API v0).
 */
public interface DrtModule {

    /** What the host needs to know before it registers the module. */
    ModuleDescriptor descriptor();

    /** Records the module's contributions through {@code context}; nothing is live until the module is active. */
    void register(ModuleContext context);
}
