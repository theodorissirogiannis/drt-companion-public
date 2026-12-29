package com.drtheory.companion.feature.hud.status;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.hud.IconLayout;
import com.drtheory.companion.ui.CoreTokens;
import net.minecraft.network.chat.Component;

/** Draws the HP / XP frame's icon form: an icon with its seconds (or value) beside it, and a tag over its corner for a passive. */
final class FrameIcons {

    private FrameIcons() {}

    /** Draws an icon inside its {@link IconLayout#ICON_W} px square with the top left at {@code (x, y)}. */
    @FunctionalInterface
    interface IconDraw {
        void draw(Painter g, int x, int y);
    }

    /**
     * One icon: what to draw, the small text beside it (seconds, stacks, a value; empty for none) in {@code colour}, and a 1 to 2
     * letter {@code tag} over its bottom right corner (empty for none).
     */
    record Cell(IconDraw icon, String text, ColourToken colour, String tag) {

        static Cell of(IconDraw icon, String text, ColourToken colour) {
            return new Cell(icon, text, colour, "");
        }
    }

    /** The cell with its icon's top left at {@code (x, y)}, in {@code cellW} px: the text shrinks to fit rather than pass the cell. */
    static void draw(Painter g, Cell c, int x, int y, int cellW) {
        c.icon().draw(g, x, y);
        if (!c.tag().isEmpty()) {
            Component t = Component.literal(c.tag());
            int tx = x + IconLayout.ICON_W - (int) Math.ceil(g.width(t) * TAG_SCALE) + 1;
            int ty = y + IconLayout.ICON_W - 5;
            g.pushScale(tx, ty, TAG_SCALE);
            g.text(t, tx, ty, CoreTokens.WHITE, true);
            g.popScale();
        }
        if (c.text().isEmpty()) return;
        Component t = Component.literal(c.text());
        float sc = IconLayout.textScale(cellW, g.width(t));
        int tx = x + IconLayout.ICON_W + 1;
        int ty = y + Math.round((IconLayout.ICON_W - 8 * sc) / 2F);
        g.pushScale(tx, ty, sc);
        g.text(t, tx, ty, c.colour(), true);
        g.popScale();
    }

    private static final float TAG_SCALE = 0.5F;
}
