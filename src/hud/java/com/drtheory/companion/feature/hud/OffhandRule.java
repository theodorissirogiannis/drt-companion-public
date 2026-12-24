package com.drtheory.companion.feature.hud;

/** When vanilla's off-hand hotbar slot is hidden: the setting is on and the off-hand item is a crossbow (any other off-hand item still draws). Pure. */
public final class OffhandRule {

    public static boolean hide(boolean setting, boolean offhandIsCrossbow) {
        return setting && offhandIsCrossbow;
    }

    private OffhandRule() {}
}
