/**
 * The mod's public API, version 0 (experimental: it may change until the first stable API version). A module is a
 * {@link com.drtheory.companion.api.v0.DrtModule} found through the {@code drtcompanion:module} entrypoint. This package
 * depends only on {@link com.drtheory.companion.core.id.Id}, the JDK, JSpecify and the client types a HUD element draws with
 * ({@code GuiGraphicsExtractor}, {@code DeltaTracker}); never on the mod's own internals.
 */
@NullMarked
@Status(Status.Level.EXPERIMENTAL)
package com.drtheory.companion.api.v0;

import com.drtheory.companion.api.Status;
import org.jspecify.annotations.NullMarked;
