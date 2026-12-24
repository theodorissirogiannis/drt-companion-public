package com.drtheory.companion.platform.wiki;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import java.util.List;

/**
 * What the wiki's text builders need from the game: the font (to measure and wrap), the text scale of the small print,
 * the waypoints' coordinate text and marks, the map's level ranges and the sub-region densities. The screen supplies them, so the
 * builders run without a game.
 */
public interface WikiEnv {

    /** One mob tier of a sub-region with its density name (null when the tier has none). */
    record TierDensity(int tier, String density) {}

    /** The player's own sampled densities of a sub-region. */
    record Live(String tiers, int samples) {}

    /** Width of a text at full font size. */
    int width(String s);

    /** Word-wrap a coloured text to a width in unscaled pixels, carrying the colour codes over. */
    List<String> wrap(String s, int maxWidth);

    /** The scale of the small print of the right pane. */
    float textScale();

    /** A place's coordinates as the waypoints print them. */
    String coords(WorldCatalog.Place p);

    /** The level ranges of a region (sub null) or sub-region. */
    String levelText(String region, String sub);

    /** "3:Mid,4:High" as its tiers. */
    List<TierDensity> parseTiers(String tiers);

    /** The highest tier of such a text. */
    int highestTier(String tiers);

    /** Whether a waypoint of that place is on the HUD. */
    boolean isMarked(WorldCatalog.Place p);

    /** Puts the place's waypoint on the HUD, or takes it off when it is there. */
    void toggleMark(WorldCatalog.Place p);

    /** The player's sampled densities of a sub-region when they beat the bundled ones, else null. */
    Live liveDensity(String subName, int bundledSamples);
}
