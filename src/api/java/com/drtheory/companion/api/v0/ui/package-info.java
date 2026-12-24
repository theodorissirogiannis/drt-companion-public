/**
 * The UI host contract: what a module contributes to the screen ({@link com.drtheory.companion.api.v0.ui.UiContribution}:
 * a tree of shared components, or a {@code Canvas} it draws with a {@link com.drtheory.companion.api.v0.ui.Painter}) and
 * what a host that draws it implements ({@link com.drtheory.companion.api.v0.ui.UiHost}). A module never touches
 * Minecraft's renderer for a contributed surface. Experimental (API v0).
 */
@NullMarked
@Status(Status.Level.EXPERIMENTAL)
package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.api.Status;
import org.jspecify.annotations.NullMarked;
