package com.drtheory.companion.api.v0;

import com.drtheory.companion.core.id.Id;
import java.util.List;

/**
 * The layers of the HUD, bottom to top. A UI contribution names the phase it draws in ({@code UiContribution.inPhase}); the core draws
 * the phases in this order, all after vanilla's own layers. Experimental (API v0).
 */
public final class HudPhase {

    /** The player frame and the gear row (the first elements the mod draws). */
    public static final Id FRAME = Id.of("hud", "frame");

    /** Markers and bars attached to the world: waypoints, shop markers, name plates, the target's health. */
    public static final Id WORLD_OVERLAY = Id.of("hud", "world_overlay");

    /** The panels and meters. */
    public static final Id PANELS = Id.of("hud", "panels");

    /** What draws over the panels: the mini map, then messages (the death message). */
    public static final Id FOREGROUND = Id.of("hud", "foreground");

    /** The topmost layer: vanilla chat and the chat sections. */
    public static final Id CHAT_TOP = Id.of("hud", "chat_top");

    /** Every phase, in draw order. */
    public static final List<Id> ORDER = List.of(FRAME, WORLD_OVERLAY, PANELS, FOREGROUND, CHAT_TOP);

    private HudPhase() {}
}
