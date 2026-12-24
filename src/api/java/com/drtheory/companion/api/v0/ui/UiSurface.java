package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.core.id.Id;
import java.util.List;

/** The places a contribution can appear. A host accepts every one of them (a surface it cannot show draws nothing). */
public final class UiSurface {

    /** The in-game HUD, drawn per {@link com.drtheory.companion.api.v0.HudPhase}. */
    public static final Id OVERLAY = Id.of("ui", "overlay");

    /** A panel docked to the left or right of a container screen, chosen by the contribution's screen predicate. A {@link UiAnchor#fill()} contribution is instead a frame layer over the whole frame, drawn after the docked panels. */
    public static final Id SCREEN_SIDE = Id.of("ui", "screen_side");

    /** A decoration on an item slot of an open container. */
    public static final Id SLOT = Id.of("ui", "slot");

    /** World-space markers and bars (name plates, shop markers). */
    public static final Id WORLD = Id.of("ui", "world");

    /** Short messages that stack in a corner. */
    public static final Id TOAST = Id.of("ui", "toast");

    /**
     * A full screen of the module's own, opened with {@code ui().openScreen(id)}. Its model builds a {@link UiScreenModel}
     * (see {@link UiContribution#screen}); the host draws the frame, tabs, lists and scroll bars.
     */
    public static final Id SCREEN = Id.of("ui", "screen");

    /** Every surface. */
    public static final List<Id> ALL = List.of(OVERLAY, SCREEN_SIDE, SLOT, WORLD, TOAST, SCREEN);

    private UiSurface() {}
}
