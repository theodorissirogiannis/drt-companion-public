package com.drtheory.companion.feature.capture;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;

/**
 * Text size rules of the run HUD at a given HUD scale (pure). The whole panel is drawn under {@code scale(hudScale)}, so its cell text
 * ({@link ScaledText#TEXT} = 0.8 of the font) ends up at 0.8 x hudScale: 0.48 of a font at 60 %, where the pixel font turns to mush. The text is
 * therefore drawn larger the smaller the HUD is, until it reaches {@link #MIN_EFFECTIVE} on screen (capped at the font's own size, so the panel
 * grows at most a quarter and the layout re-flows by itself), and a small HUD gets a text shadow, brighter labels / headers and one more pixel per row.
 */
public final class HudTextScale {

    /** The smallest on-screen text scale (cell text x HUD scale) the panel aims for. */
    public static final float MIN_EFFECTIVE = 0.7F;
    /** Normal cell text scale (ScaledText.TEXT) and the biggest one used. */
    public static final float BASE = 0.8F, MAX = 1.0F;
    /** Below this HUD scale labels get a shadow and brighter colours. */
    public static final float BOOST_BELOW = 0.9F;

    public static final ColourToken LABEL = CoreTokens.MUTED,
            MUTED = CoreTokens.FAINT,
            LABEL_BOOST = RunTokens.LABEL_BOOST,
            MUTED_BOOST = RunTokens.MUTED_BOOST;

    /** Cell text scale for the HUD scale. */
    public static float text(float hudScale) {
        if (!(hudScale > 0F)) return BASE;
        return Math.max(BASE, Math.min(MAX, MIN_EFFECTIVE / hudScale));
    }

    public static boolean boost(float hudScale) {
        return hudScale > 0F && hudScale < BOOST_BELOW;
    }

    /** Pixels per cell row: 11 normally, 12 when the text is at the biggest size. */
    public static int row(float hudScale) {
        return 11 + Math.round((text(hudScale) - BASE) * 5F);
    }

    public static int label(float hudScale) {
        return boost(hudScale) ? LABEL_BOOST.argb() : LABEL.argb();
    }

    public static int muted(float hudScale) {
        return boost(hudScale) ? MUTED_BOOST.argb() : MUTED.argb();
    }

    private HudTextScale() {}
}
