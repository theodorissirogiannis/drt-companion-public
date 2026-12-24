package com.drtheory.companion.api.v0.ui;

/**
 * A contribution's input handlers, by the {@code key} of the component that was hit (a {@code Button}, a {@code Field},
 * a {@code Canvas}; the contribution's id for a click on nothing in particular). The host hit-tests; a module never sees screen
 * coordinates: a {@code Canvas} gets canvas-local ones, other components get (0,0). Each returns true when it used the input. A click on a panel's background (inside its bounds, on no component) is consumed by the host and reaches no handler. A press that a Canvas handler used starts a drag: later {@link #drag} calls reach that Canvas in its local coordinates (with the movement since the last call) until the release.
 * {@code button} is Minecraft's {@code InputConstants.MOUSE_BUTTON_*} number: left is 1, middle 2, right 3 (not GLFW's 0/2/1).
 */
public interface UiInput {

    /** No handlers. */
    UiInput NONE = new UiInput() {};

    default boolean click(String key, double x, double y, int button) {
        return false;
    }

    default boolean drag(String key, double x, double y, int button, double dx, double dy) {
        return false;
    }

    /**
     * The mouse button was released after a press that a Canvas handler used ({@link #click} returned true): {@code key} is
     * that Canvas, {@code x}/{@code y} are canvas-local (also outside the canvas when the pointer left it). Pairs with
     * {@link #drag} so a module can end a drag. Only SCREEN contributions get it (a HUD has no mouse).
     */
    default boolean release(String key, double x, double y, int button) {
        return false;
    }

    default boolean key(String key, int keyCode, int modifiers) {
        return false;
    }

    /**
     * A typed character. {@code key} is a focused {@code Field}'s key; with no field focused, a SCREEN contribution gets it under
     * the contribution's own id (as {@link #key} does), so a canvas screen can read text.
     */
    default boolean typed(String key, int codePoint) {
        return false;
    }

    /** The wheel over the contribution; {@code key} is the node under the mouse, or empty over the panel's background. */
    default boolean scroll(String key, double x, double y, double amount) {
        return false;
    }

    /** An option of a {@link UiNode.Choice} named {@code key} was picked ({@code index} into its options). */
    default boolean choose(String key, int index) {
        return false;
    }

    /** A SCREEN contribution's screen closed (Escape or a {@link UiScreenModel#CLOSE} button; not when another screen opens over it): forget what the screen held. */
    default void closed() {}
}
