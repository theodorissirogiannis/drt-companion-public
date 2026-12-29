package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.hud.HudVisibility;
import org.jspecify.annotations.Nullable;

/**
 * The module's view of the host's layout ({@code ModuleContext.Ui.layout()}, bound at registration): whether the layout editor is
 * open (an element then draws sample data even when it has nothing to show) and an element's visibility mode.
 */
public final class HudView {

    private static volatile @Nullable UiLayout layout;

    static void bind(UiLayout l) {
        layout = l;
    }

    /** Whether the Move HUD editor is open. */
    public static boolean editing() {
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

    /**
     * Whether element {@code id} still sits where the element {@code with} stacks it: the same offset and scale (a scale
     * other than 100 % moves the element's top-left pivot, so the offsets may differ by up to {@code pivot} px down).
     * True with no layout.
     */
    public static boolean stackedWith(String id, String with, int pivot) {
        UiLayout l = layout;
        if (l == null) return true;
        int pct = l.pct(id);
        if (pct != l.pct(with) || l.dx(id) != l.dx(with)) return false;
        int shift = (int) Math.round((pct / 100.0 - 1) * pivot);
        return Math.abs(l.dy(id) - l.dy(with) - shift) <= 2;
    }

    /** Whether the element is in Preview mode: it draws sample data instead of the real one. */
    public static boolean preview(String id) {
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
