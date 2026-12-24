package com.drtheory.companion.platform.hudtext;

import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import org.jspecify.annotations.Nullable;

/**
 * A module's block at the end of the objectives stack (the refinery's). The HUD asks it while the module is active and draws
 * what it returns in the objectives' style; no block is drawn while no module provides one.
 */
public interface ObjectivesEntry {

    /** The entry to draw, or null when there is nothing to show; {@code sample} asks for the Move HUD / Preview lines. */
    DrPanels.@Nullable Objective entry(boolean sample, long now);
}
