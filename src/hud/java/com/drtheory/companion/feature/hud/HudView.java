package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.hud.HudVisibility;
import org.jspecify.annotations.Nullable;

/**
 * The module's view of the host's layout ({@code ModuleContext.Ui.layout()}, bound at registration): whether the layout editor is
 * open (an element then draws sample data even when it has nothing to show) and an element's visibility mode.
 */
final class HudView {

    private static volatile @Nullable UiLayout layout;

    static void bind(UiLayout l) {
        layout = l;
    }

    /** Whether the Move HUD editor is open. */
    static boolean editing() {
        UiLayout l = layout;
        return l != null && l.editing();
    }

    /** The visibility mode of an element (Always for an unknown one or with no layout). */
    static HudVisibility mode(String id) {
        UiLayout l = layout;
        return l == null ? HudVisibility.ALWAYS : HudVisibility.of(l.mode(id));
    }

    /** The element's scale in percent (100 with no layout). */
    static int pct(String id) {
        UiLayout l = layout;
        return l == null ? 100 : l.pct(id);
    }

    /** Whether the element is in Preview mode: it draws sample data instead of the real one. */
    static boolean preview(String id) {
        return mode(id).sample();
    }

    /** Steps the element's visibility mode to the next ({@code up}) or the previous one and saves it. */
    static void stepMode(String id, boolean up) {
        UiLayout l = layout;
        if (l == null) return;
        HudVisibility now = mode(id);
        l.setMode(id, (up ? now.next() : now.previous()).stored());
    }

    private HudView() {}
}
