package com.drtheory.companion.feature.hud;

/**
 * The pure positioning math of the party frames / objectives stack ({@code PanelsHud}), no Minecraft types.
 * <p>
 * Both elements have their own fixed unmoved top ({@link #OBJECTIVES_DY}), independent of how many party members show (Move HUD always
 * draws the party preview of 3 members, the live game draws no party frame outside a party); the stack's top edge is where the owner
 * put it and extra bars only extend downward.
 */
public final class PanelsLayout {

    /** Width of the objective bars, and of the party frame when the minimap is off. */
    public static final int OBJECTIVE_W = 124;
    /** The narrowest the party frame goes (a small minimap at a small scale), so name, effects and HP bar stay readable. */
    public static final int MIN_PARTY_W = 80;
    /** The party frame's header, a member's row (name over the HP bar) and the place line a row gains under the name. */
    public static final int HEAD_H = 11, ROW_H = 22, PLACE_H = 8;

    /** Header, three member rows with their place lines and the gap: the room the party frames take at the unmoved spot (the Move HUD preview's height). */
    public static final int PARTY_SLOT = partyHeight(3, true) + 6;

    /** One member's row: {@link #ROW_H}, plus {@link #PLACE_H} when the place line shows. */
    public static int rowHeight(boolean placeLine) {
        return ROW_H + (placeLine ? PLACE_H : 0);
    }

    /** The party frame's height for {@code members} rows. */
    public static int partyHeight(int members, boolean placeLine) {
        return HEAD_H + members * rowHeight(placeLine);
    }

    /** The panels' left margin. */
    public static final int LEFT = 4;

    /** The objectives' unmoved top: this far from the screen's middle (a bit above it), where it always was. */
    public static final int OBJECTIVES_DY = -70;

    /** The party frames' unmoved top: in the slot just above the objectives. Fixed, whatever the party shows. */
    public static final int PARTY_DY = OBJECTIVES_DY - PARTY_SLOT;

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

    /** The room kept free at the bottom of the screen when parchment cards are stacked under the objectives. */
    public static final int BOTTOM_MARGIN = 4;

    /**
     * How many parchment cards fit under the objectives: the cards are added in order while the column (the bars' {@code used} height plus
     * the cards, {@code gap} apart) ends above the screen's bottom margin. The column's top is {@link #OBJECTIVES_DY} from the screen's middle.
     *
     * @param cardHeights the cards' heights, in order
     * @param used        the height of the bars above (0 when there are none)
     */
    public static int cardsThatFit(int[] cardHeights, int used, int gap, int screenHeight) {
        int room = screenHeight - (screenHeight / 2 + OBJECTIVES_DY) - BOTTOM_MARGIN;
        int total = used, n = 0;
        for (int h : cardHeights) {
            total += (total > 0 ? gap : 0) + h;
            if (total > room) break;
            n++;
        }
        return n;
    }

    private PanelsLayout() {}
}
