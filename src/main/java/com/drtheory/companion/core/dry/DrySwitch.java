package com.drtheory.companion.core.dry;

import com.drtheory.companion.core.config.Setting;

/**
 * The Dry tab's switch, declared in the core so the module that registers it and the module that reads it need not know each other: the
 * Capture module registers it (its place in the config file's section order is Capture's) and the Dry module reads it.
 */
public final class DrySwitch {

    /** The Dry tab (beside Combat): kills since your last gear drop per tier, tier and rarity, named elite and dungeon mythic roll. Off: it counts nothing and the tab is hidden. */
    public static final Setting<Boolean> TRACKER = Setting.bool("dry", "dryTracker", true);

    private DrySwitch() {}
}
