package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.core.id.Id;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * What the core hands a host for one draw or input call: the surface it draws on, as a {@link Painter} in absolute screen
 * coordinates (GUI-scaled pixels), so a host never needs the game's renderer. Experimental (API v0).
 */
public interface UiFrame {

    /** Where to draw. */
    Painter painter();

    /** The scaled width of the screen. */
    int width();

    /** The scaled height of the screen. */
    int height();

    /** The mouse position, scaled. */
    int mouseX();

    int mouseY();

    float partialTick();

    /**
     * The player's HUD margin (setting {@code ui.hudMargin}): the distance in scaled pixels a host keeps between an
     * OVERLAY contribution anchored at a screen edge and that edge. A frame that knows no setting answers 4.
     */
    default int hudMargin() {
        return 4;
    }

    /**
     * Whether the host's layout editor (Move HUD) is open: elements then draw even under a screen, with sample data where they
     * have no real content. A frame that knows no editor answers false.
     */
    default boolean editing() {
        return false;
    }

    /**
     * Projects a world point (block coordinates) onto the screen: {@code {x, y}} in scaled pixels, or null when it is behind
     * the camera or no camera is active (a frame without a world, a test, answers null).
     */
    default double @Nullable [] project(double x, double y, double z) {
        return null;
    }

    /**
     * The live bounds of a vanilla part ({@link VanillaPart}) as {@code {x, y, w, h}} in scaled pixels, from the same math
     * the game uses (the DRT hotbar and the lift of the parts above it included), or null when the part is not on screen or
     * the frame knows no geometry (a test).
     */
    default int @Nullable [] bounds(Id part) {
        return null;
    }

    /** The open screen, or null while only the HUD shows. */
    @Nullable
    Screen screen();

    /** For a SCREEN_SIDE surface: the container's left edge, top edge, width and height (zeros otherwise). */
    int containerX();

    int containerY();

    int containerWidth();

    int containerHeight();
}
