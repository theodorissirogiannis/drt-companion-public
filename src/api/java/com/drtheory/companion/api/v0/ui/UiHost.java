package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.core.id.Id;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * What a UI host implements: the core calls it at each surface point and the host draws the contributions of
 * {@link UiRegistry} into the frame's {@link Painter}. A module offers a host with {@code ui().host(...)}; the core binds
 * exactly one (config {@code ui.host}, default {@link #STANDARD}) at launch. Every call is made under the failure guard and
 * the profiler zone {@code drtcompanion:<host module>/ui}; a host isolates each contribution's model and canvas itself, so
 * one broken contribution does not blank the others. {@code UiHostConformance} (the test-kit jar) checks the contract. Experimental (API v0).
 */
public interface UiHost {

    /** The id of the standard host, the default of the config {@code ui.host}. */
    Id STANDARD = Id.of("ui_host");

    /** The host's id (what {@code ui.host} names). */
    Id id();

    /** The name shown in the Modules tab. */
    Component displayName();

    /** Called once when the core binds this host, before any draw. */
    void bind(UiRegistry registry);

    /** Draws the OVERLAY contributions of HUD phase {@code phase} ({@link com.drtheory.companion.api.v0.HudPhase}). */
    void renderOverlay(Id phase, UiFrame frame);

    /** Draws the SCREEN_SIDE contributions that accept {@code frame.screen()}, docked to the container bounds in the frame. */
    void renderScreenSide(UiFrame frame);

    /** Draws the SLOT contributions on {@code slot}, whose top-left corner is {@code (x, y)} in the frame. */
    void renderSlot(UiFrame frame, UiSlot slot, int x, int y);

    /** Draws the WORLD contributions. */
    void renderWorld(UiFrame frame);

    /** Draws the TOAST contributions. */
    void renderToasts(UiFrame frame);

    /** A click at {@code (x, y)}: returns true when a contribution used it. */
    boolean mouseClicked(UiFrame frame, double x, double y, int button);

    /** The mouse moved with {@code button} held; {@code (dx, dy)} is the movement since the last call. Reaches a Canvas via {@link UiInput#drag}. */
    boolean mouseDragged(UiFrame frame, double x, double y, int button, double dx, double dy);

    /** {@code button} was released at {@code (x, y)}: ends a drag. */
    boolean mouseReleased(UiFrame frame, double x, double y, int button);

    boolean keyPressed(UiFrame frame, int keyCode, int modifiers);

    boolean charTyped(UiFrame frame, int codePoint);

    boolean mouseScrolled(UiFrame frame, double x, double y, double amount);

    /** The host's runner of the SCREEN contribution {@code contribution}: what its game screen forwards to, and what a test drives. */
    UiScreen session(UiContribution contribution);

    /**
     * The game screen of the SCREEN contribution {@code contribution}, which returns to {@code parent} (null: the screen
     * open now) when it closes (Escape or a Close button) and calls {@link UiInput#closed}; null when the host cannot show it.
     */
    @Nullable
    Screen screen(UiContribution contribution, @Nullable Screen parent);

    /** Opens {@link #screen} over the current screen. */
    default void openScreen(UiContribution contribution, @Nullable Screen parent) {
        Screen s = screen(contribution, parent);
        if (s != null) net.minecraft.client.Minecraft.getInstance().gui.setScreen(s);
    }

    /** Moves {@code contribution} to {@code anchor} (the layout editor, or a test); the host stores it and calls {@link UiRegistry#layoutChanged}. */
    void move(Id contribution, UiAnchor anchor);

    /** The host's layout: where each contribution (and each legacy HUD element) sits, how big it is, when it shows. */
    UiLayout layout();

    /** The host's layout editor (Move HUD), a screen that returns to {@code parent} when it closes; null when the host has none. */
    @Nullable
    Screen layoutEditor(Screen parent);

    /** Opens the host's layout editor over the current screen (a host without one does nothing). */
    void openLayoutEditor();
}
