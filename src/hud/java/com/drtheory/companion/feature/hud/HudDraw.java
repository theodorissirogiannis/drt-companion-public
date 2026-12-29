package com.drtheory.companion.feature.hud;

import static com.drtheory.companion.feature.hud.EnergyHud.*;
import static com.drtheory.companion.feature.hud.EnergyRing.*;
import static com.drtheory.companion.feature.hud.UnitFrame.*;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.ui.CoreTokens;
import net.minecraft.network.chat.Component;

/** Drawing helpers the HUD elements share: the fill alpha, the HP / XP style bar and the scaled label. */
public final class HudDraw {

    /** The room a frame's canvas keeps round its content: 1 px bar surrounds and the icons' 2 px overhang. */
    public static final int PAD = 2;

    /** Frame fills are translucent so the world stays visible behind them (user). */
    static final int FILL_ALPHA = 0xA0;

    /** The token at the frame fills' alpha: a token derived from the themeable one. */
    public static ColourToken alpha(ColourToken t) {
        return t.withAlphaByte(FILL_ALPHA);
    }

    /** Framed bar: two-tone fill (darker lower half), % left and value right inside. */
    public static void bar(
            Painter p,
            int x,
            int y,
            int w,
            int h,
            float frac,
            ColourToken dark,
            ColourToken light,
            String left,
            String right) {
        p.fill(x - 1, y - 1, w + 2, h + 2, CoreTokens.SCRIM_50);
        p.fill(x, y, w, h, HudTokens.BAR_BACK);
        int fw = Math.round(w * Math.max(0, Math.min(1, frac)));
        p.fill(x, y, fw, h / 2, light);
        p.fill(x, y + h / 2, fw, h - h / 2, dark);
        float sc = h >= 11 ? 0.7F : 0.6F;
        int ty = y + (h - (int) (8 * sc)) / 2;
        label(p, left, x + 2, ty, sc, false);
        if (!right.isEmpty())
            label(p, right, x + w - 2 - (int) Math.ceil(p.width(Component.literal(right)) * sc), ty, sc, false);
    }

    /** A label at scale {@code sc} with its top-left at (x, y). */
    public static void label(Painter p, String s, int x, int y, float sc, boolean noShadow) {
        p.pushScale(x, y, sc);
        p.text(Component.literal(s), x, y, CoreTokens.WHITE, !noShadow);
        p.popScale();
    }

    private HudDraw() {}
}
