package com.drtheory.companion.api.v0.ui;

import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * One open SCREEN contribution as a host runs it: the host's screen forwards its events here, and {@code UiHostConformance} (the test-kit jar)
 * drives it without a game. The geometry of the last {@link #draw} is what clicks, drags and scrolls hit. Every method
 * calls the contribution under the host's failure guard. A host never pauses the game for a screen. Experimental (API v0).
 */
public interface UiScreen {

    /** Rebuilds the model when it is due (tick rate, or after {@code markDirty}). */
    void tick();

    /** Draws the frame, tabs, body and footer into {@code frame.painter()}, sized to {@code frame.width()} x {@code frame.height()}. */
    void draw(UiFrame frame);

    /** The title of the current model (the window title). */
    Component title();

    /** The main-tab key to mark in the module strip, or null. */
    @Nullable
    String menuTab();

    boolean click(double x, double y, int button);

    boolean drag(double x, double y, int button, double dx, double dy);

    boolean release(double x, double y, int button);

    /** The wheel at {@code (x, y)}: a list or scroll region under it scrolls (the host keeps its offset across rebuilds). */
    boolean scroll(double x, double y, double amount);

    /** A key: Escape first leaves a focused field and is then not used (the screen closes on the next one). */
    boolean key(int keyCode, int modifiers);

    boolean typed(int codePoint);

    /** True once a click hit a footer button with the key {@link UiScreenModel#CLOSE}: the game screen should close. */
    boolean closeRequested();

    /** The screen is closing (Escape or Close): calls {@link UiInput#closed}. Safe to call twice. */
    void close();
}
