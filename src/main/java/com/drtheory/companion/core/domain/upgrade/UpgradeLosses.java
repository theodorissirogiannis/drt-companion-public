package com.drtheory.companion.core.domain.upgrade;

import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt.Kind;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt.Outcome;
import java.util.Comparator;
import java.util.List;

/** Which attempts cost the player an item, and how to word it. Pure. */
public final class UpgradeLosses {

    private UpgradeLosses() {}

    /**
     * Whether the attempt lost its item: an Orb of Chaos that destroyed it, or a failed scroll without a protection scroll
     * (a failed scroll that a protection scroll saved keeps the item and is not a loss).
     */
    public static boolean isLoss(UpgradeAttempt a) {
        if (a.kind() == Kind.CHAOS) return a.outcome() == Outcome.CHAOS_DESTROYED;
        return a.outcome() == Outcome.DESTROYED && !a.protectedBefore();
    }

    /** The lost items, newest first. */
    public static List<UpgradeAttempt> losses(List<UpgradeAttempt> attempts) {
        return attempts.stream()
                .filter(UpgradeLosses::isLoss)
                .sorted(Comparator.comparingLong(UpgradeAttempt::t).reversed())
                .toList();
    }

    /** "lost to chaos" or "lost at +N" (the level the scroll aimed at). */
    public static String reason(UpgradeAttempt a) {
        return a.kind() == Kind.CHAOS ? "lost to chaos" : "lost at +" + a.target();
    }
}
