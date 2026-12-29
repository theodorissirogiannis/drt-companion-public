package com.drtheory.companion.platform.stats;

import com.drtheory.companion.core.domain.stats.Find;
import java.util.Map;

/**
 * The player's Item, Gem and Key Find right now, offered by the capture module (the tracking contract): the Profile menu's
 * breakdown, kept up to date by gear swaps, guild perks, skill passives and timed buffs. Statistics reads it at each kill, pick and
 * catch. Ask from the client thread.
 */
public interface PlayerFinds {

    /** The find in percent now, buffs included; 0 before anything is known. */
    double total(Find find);

    /** True until the Profile menu was read this session: the value is then the last saved breakdown or only the known sources. */
    boolean estimate(Find find);

    /** Where the value comes from, label to percent (permanent sources first, then the buffs running now). */
    Map<String, Double> sources(Find find);
}
