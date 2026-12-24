package com.drtheory.companion.core.theme;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How the colours of text the mod draws follow the active theme. The neutral legacy
 * colours (white {@code §f}, gray {@code §7}, dark gray {@code §8}, black {@code §0}) become the theme's {@code text},
 * {@code text_dim} and {@code text_faint} roles; every other colour keeps its exact value on a dark theme (they double as DR's tier
 * and rarity colours) and is darkened on a light one until it reads against the theme's {@code bg}. A role the theme leaves as
 * DRT Classic has it changes nothing, so DRT Classic draws exactly what the codes say. The values are pure ints (no Minecraft).
 */
public final class TextTheme {

    /** The least contrast ratio (WCAG) a coloured run is darkened to on a light theme. */
    public static final double MIN_CONTRAST = 3.0;

    private static final int WHITE = 0xFFFFFF;
    private static final int GRAY = 0xAAAAAA;
    private static final int DARK_GRAY = 0x555555;
    private static final int BLACK = 0x000000;
    /** One step on each of red, green and blue. */
    private static final int ONE_STEP = 0x010101;

    private static final State IDENTITY = new State(false, false, WHITE, GRAY, DARK_GRAY, BLACK, 0);

    private static volatile State state = IDENTITY;

    /** Whether the render thread is drawing over the game (the HUD), see {@link #world(boolean)}. */
    private static boolean world;

    private TextTheme() {}

    private record State(
            boolean remap,
            boolean light,
            int text,
            int dim,
            int faint,
            int black,
            int bg,
            ConcurrentHashMap<Integer, Integer> darkened) {
        State(boolean remap, boolean light, int text, int dim, int faint, int black, int bg) {
            this(remap, light, text, dim, faint, black, bg, new ConcurrentHashMap<>());
        }
    }

    /** Sets the rule for {@code active}, measured against DRT Classic ({@code base}). */
    static void install(ThemeDef base, ThemeDef active) {
        boolean light = !active.dark();
        int text = pick(base, active, ThemeRole.TEXT, WHITE);
        int dim = pick(base, active, ThemeRole.TEXT_DIM, GRAY);
        int faint = pick(base, active, ThemeRole.TEXT_FAINT, DARK_GRAY);
        int black = light ? (active.colour(ThemeRole.TEXT) & 0xFFFFFF) : BLACK;
        int bg = active.colour(ThemeRole.BG) & 0xFFFFFF;
        boolean remap = light || text != WHITE || dim != GRAY || faint != DARK_GRAY;
        state = new State(remap, light, text, dim, faint, black, bg);
    }

    /** Back to the legacy colours (no theme installed). */
    static void reset() {
        state = IDENTITY;
    }

    private static int pick(ThemeDef base, ThemeDef active, ThemeRole role, int legacy) {
        int a = active.colour(role);
        return a == base.colour(role) ? legacy : a & 0xFFFFFF;
    }

    /**
     * Switches the world context, the one place the rule for text over the game is decided: while it is on (the HUD elements,
     * name plates and world overlays draw) the neutral codes keep their legacy colours, coloured codes and data colours stay
     * exact, and the tokens resolve for the world ({@link ColourToken#world}: the theme's accent on a dark panel, DRT Classic's
     * text and status colours). Screens draw with it off. Returns the previous value, to put back in a {@code finally}.
     */
    public static boolean world(boolean on) {
        boolean was = world;
        world = on;
        ColourToken.world(on);
        return was;
    }

    /** Whether the world context is on. */
    public static boolean inWorld() {
        return world;
    }

    /** Whether any text colour differs from the legacy codes under the active theme (false lets a caller skip the work). */
    public static boolean active() {
        return state.remap && !world;
    }

    /** The colour (RGB, no alpha) the mod draws a text run in when the text asks for {@code rgb}. */
    public static int map(int rgb) {
        State s = state;
        if (!s.remap || world) return rgb;
        rgb &= 0xFFFFFF;
        if (rgb == WHITE) return s.text;
        if (rgb == GRAY) return s.dim;
        if (rgb == DARK_GRAY) return s.faint;
        if (rgb == BLACK) return s.black;
        if (!s.light) return rgb;
        return s.darkened.computeIfAbsent(rgb, c -> darken(c, s.bg, MIN_CONTRAST));
    }

    /**
     * {@code argb} moved one step off the four neutral colours {@link #map} replaces (white, gray, dark gray, black), so a colour
     * picked for its contrast with a fill is drawn as picked.
     */
    public static int unmapped(int argb) {
        int rgb = argb & 0xFFFFFF;
        if (rgb != WHITE && rgb != GRAY && rgb != DARK_GRAY && rgb != BLACK) return argb;
        return (argb & ~WHITE) | (rgb == BLACK ? ONE_STEP : rgb - ONE_STEP);
    }

    /** {@code rgb} scaled toward black until its contrast against {@code bg} is at least {@code min} (it keeps its hue). */
    public static int darken(int rgb, int bg, double min) {
        int c = rgb & 0xFFFFFF;
        for (int i = 0; i < 40 && contrast(c, bg) < min; i++) {
            int r = (int) (((c >> 16) & 0xFF) * 0.9);
            int g = (int) (((c >> 8) & 0xFF) * 0.9);
            int b = (int) ((c & 0xFF) * 0.9);
            c = (r << 16) | (g << 8) | b;
        }
        return c;
    }

    /** The WCAG contrast ratio (1 to 21) of two RGB colours. */
    public static double contrast(int a, int b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** {@code a} moved toward {@code b} by {@code t} (0 to 1), as RGB. */
    public static int mix(int a, int b, double t) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int ca = (a >> shift) & 0xFF, cb = (b >> shift) & 0xFF;
            out |= (int) Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    private static double luminance(int rgb) {
        return 0.2126 * linear((rgb >> 16) & 0xFF) + 0.7152 * linear((rgb >> 8) & 0xFF) + 0.0722 * linear(rgb & 0xFF);
    }

    private static double linear(int channel) {
        double v = channel / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
}
