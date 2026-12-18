package com.drtheory.companion.feature.hud;

/**
 * The pure positioning math of the party frames / objectives stack ({@code PanelsHud}), no Minecraft types.
 * <p>
 * Both elements have their own fixed unmoved top ({@link #objectivesTop}), independent of how many party members show (Move HUD always
 * draws the party preview of 3 members, the live game draws no party frame outside a party); the stack's top edge is where the owner
 * put it and extra bars only extend downward.
 */
public final class PanelsLayout {

    /** Width of the objective bars, and of the party frame when the minimap is off. */
    public static final int OBJECTIVE_W = 124;
    /** The narrowest the party frame goes (a small minimap at a small scale), so name, effects and HP bar stay readable. */
    public static final int MIN_PARTY_W = 80;
    /** Header, three member rows and the gap: the room the party frames take at the unmoved spot (the Move HUD preview's height). */
    public static final int PARTY_SLOT = 11 + 3 * 22 + 6;

    /** The unmoved top of the objectives stack: where it always was (a bit above the screen's middle). */
    public static int objectivesTop(int guiHeight) {
        return guiHeight / 2 - 70;
    }

    /** The unmoved top of the party frames: in the slot just above the objectives, kept on screen. Fixed, whatever the party shows. */
    public static int partyTop(int guiHeight) {
        return Math.max(4, objectivesTop(guiHeight) - PARTY_SLOT);
    }

    /**
     * The party frame's width in its own (unscaled) units so that on screen it is as wide as the minimap's frame.
     *
     * @param minimapOn   whether the minimap is drawn at all
     * @param minimapW    the minimap frame's width before its HUD scale
     * @param minimapPct  the minimap element's HUD scale in percent
     * @param partyPct    the party element's HUD scale in percent
     */
    public static int partyWidth(boolean minimapOn, int minimapW, int minimapPct, int partyPct) {
        if (!minimapOn || minimapW <= 0 || partyPct <= 0) return OBJECTIVE_W;
        int w = Math.round(minimapW * (minimapPct / 100F) / (partyPct / 100F));
        return Math.max(MIN_PARTY_W, w);
    }

    /**
     * Shift (pixels, + = down) that keeps an element of screen height {@code height} whose top is at {@code top} on screen: down when its top is
     * above the screen (never above y=0), up only as far as the bottom needs but never past y=0. When it cannot fit, the top wins.
     */
    public static int fit(int top, int height, int guiHeight) {
        if (top < 0) return -top;
        int over = top + height - guiHeight;
        return over > 0 ? -Math.min(over, top) : 0;
    }

    /** Same as {@link #fit} along x: the shift that keeps an element of screen width {@code width} with its left edge at {@code left} on screen. */
    public static int fitX(int left, int width, int guiWidth) {
        return fit(left, width, guiWidth);
    }

    /** The lowest / highest offset a drag may store so {@link #fit} never has to shift (no dead zone when dragging back). */
    public static int clampDy(int dy, int y, int height, int guiHeight) {
        int max = height <= guiHeight ? guiHeight - height - y : Integer.MAX_VALUE;
        return Math.max(-y, Math.min(max, dy));
    }

    /** {@link #clampDy} along x. */
    public static int clampDx(int dx, int x, int width, int guiWidth) {
        return clampDy(dx, x, width, guiWidth);
    }

    private PanelsLayout() {}
}
