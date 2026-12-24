package com.drtheory.companion.hud;

import com.drtheory.companion.api.v0.ui.UiLayout;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import org.jspecify.annotations.Nullable;

/**
 * The layout of the UI host the core bound at launch ({@code UiHosts.bind}), the core's one path to it: where the player put
 * things, the visibility modes, whether the layout editor is open. With no host bound it is a layout of defaults that stores
 * nothing. A module reaches the same layout through {@code ModuleContext.Ui.layout()}, which is {@link #view()}.
 */
public final class HostLayout {

    private static final UiLayout NONE = new NoLayout();

    private static volatile UiLayout bound = NONE;

    private static final UiLayout VIEW = (UiLayout) Proxy.newProxyInstance(
            UiLayout.class.getClassLoader(), new Class<?>[] {UiLayout.class}, (proxy, method, args) -> {
                try {
                    return method.invoke(bound, args);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            });

    /** Binds the layout of the bound UI host (null: none). */
    public static void bind(@Nullable UiLayout layout) {
        bound = layout == null ? NONE : layout;
    }

    public static UiLayout get() {
        return bound;
    }

    /** Whether a UI host (and so a layout) is bound. */
    public static boolean hosted() {
        return bound != NONE;
    }

    /** A layout that always answers for the host bound now: what a module keeps from registration on. */
    public static UiLayout view() {
        return VIEW;
    }

    /** The visibility mode of an element (Always for an unknown id). */
    public static HudVisibility mode(String id) {
        return HudVisibility.of(bound.mode(id));
    }

    /** Steps the element's visibility mode to the next ({@code up}) or the previous one and saves it. */
    public static void stepMode(String id, boolean up) {
        HudVisibility now = mode(id);
        bound.setMode(id, (up ? now.next() : now.previous()).stored());
    }

    private HostLayout() {}
}
