package com.drtheory.companion.platform.input;

import com.drtheory.companion.core.text.LineKinds;

/**
 * Decides the {@link LineKind}s of a line once, from its type and text. The result is a bit mask (no allocation per
 * line); stateful questions (an equip block, ability timers, proc settings) are not kinds.
 */
public final class LineClassifier {

    private LineClassifier() {}

    /**
     * The kinds of a line as a bit mask of {@link LineKind#bit()}. An action-bar line (GAME_INFO) can only be
     * {@link LineKind#ACTION_BAR_OF_INTEREST}; a SYSTEM line any of the others; CHAT, TITLE and SUBTITLE lines none.
     */
    public static int classify(String type, String clean, String raw) {
        if ("GAME_INFO".equals(type))
            return LineKinds.actionBarOfInterest(clean) ? LineKind.ACTION_BAR_OF_INTEREST.bit() : 0;
        if (!"SYSTEM".equals(type)) return 0;
        int kinds = 0;
        if (LineKinds.isDropLine(clean)) kinds |= LineKind.DROP.bit();
        if (LineKinds.isExpLine(clean)) kinds |= LineKind.EXP.bit();
        if (LineKinds.isGuildLine(raw, clean.trim())) kinds |= LineKind.GUILD.bit();
        if (LineKinds.isPartyLine(raw, clean.trim())) kinds |= LineKind.PARTY.bit();
        if (LineKinds.isMessageLine(raw, clean.trim())) kinds |= LineKind.MESSAGE.bit();
        if (LineKinds.isCombatLine(clean)) kinds |= LineKind.COMBAT.bit();
        if (LineKinds.isFishBuff(clean)) kinds |= LineKind.FISH_BUFF.bit();
        if (LineKinds.isTeleportCountdown(clean)) kinds |= LineKind.TELEPORT_COUNTDOWN.bit();
        return kinds;
    }
}
