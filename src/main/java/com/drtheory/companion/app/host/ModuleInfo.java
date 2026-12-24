package com.drtheory.companion.app.host;

import com.drtheory.companion.core.id.Id;
import org.jspecify.annotations.Nullable;

/**
 * The outcome for one discovered module.
 *
 * @param id the module id, or null when its descriptor could not be read
 * @param origin where it came from (the entrypoint's mod id)
 * @param state its state after start-up
 * @param reason why it is not active; empty when it is
 */
public record ModuleInfo(@Nullable Id id, String origin, ModuleState state, String reason) {}
