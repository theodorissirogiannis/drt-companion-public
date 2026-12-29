package com.drtheory.companion.core.domain.upgrade;

import com.drtheory.companion.core.domain.Chaos;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt.Kind;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt.Outcome;
import java.util.Optional;

/**
 * Turns what was seen of one item (before, after or gone, a failure line, an Orb of Chaos used) into an {@link UpgradeAttempt}.
 * DR prints no line for a success, so it is read from the item. Pure.
 *
 * <p>Observed signals (2026-12-26): an enchant success is a higher {@code dr:enchant_level}; a destroyed item is gone with "While dealing
 * with magical enchants, your item VANISHED."; a protected fail prints "Your enchantment scroll FAILED but ... your item was saved."
 * and the item stays at its level; an Orb of Chaos sets the Chaotic flag and line (read before the level, since "+3 enchants" raises it) and its
 * result is one of {@link ChaosImprovement}'s results; a chaos loss prints "Your item became unstable and VANISHED." (the tracker
 * reads it as the Orb of Chaos used within the window).
 */
public final class UpgradeClassifier {

    /** The failure line seen within the window. */
    public enum Failure {
        NONE,
        /** "Your enchantment scroll FAILED but ... your item was saved." */
        SAVED,
        /** "While dealing with magical enchants, your item VANISHED." or "Item destroyed." */
        DESTROYED
    }

    private UpgradeClassifier() {}

    /** The plus levels gained between two levels whose step is one the line-80 streak and the +4 to +8 table count (+4 and up). */
    public static int countedSteps(int levelBefore, int levelAfter) {
        int steps = 0;
        for (int lv = levelBefore + 1; lv <= levelAfter; lv++) if (lv >= UpgradeAttempt.FIRST_COUNTED) steps++;
        return steps;
    }

    /** Whether the Chaos flag was newly set between two flag words. */
    public static boolean chaosGained(int flagsBefore, int flagsAfter) {
        return Chaos.flagged(flagsAfter) && !Chaos.flagged(flagsBefore);
    }

    /**
     * @param after null when the item is gone from the inventory
     * @param orbUsed a stack of Orbs of Chaos lost one within the window
     * @param snbt the resulting item snapshot for an enchant success, or the pre-attempt snapshot for a loss
     * @return the attempt, or empty when the change is no upgrade (the item moved, was stored or dropped, or nothing changed)
     */
    public static Optional<UpgradeAttempt> classify(
            String id, long t, UpgradeItem before, UpgradeItem after, Failure failure, boolean orbUsed, String snbt) {
        if (after == null) {
            if (orbUsed && !Chaos.chaosed(before.flags(), before.lore()))
                return Optional.of(
                        make(id, t, before, Kind.CHAOS, Outcome.CHAOS_DESTROYED, before.level(), null, "", snbt));
            if (failure == Failure.DESTROYED)
                return Optional.of(
                        make(id, t, before, Kind.ENCHANT, Outcome.DESTROYED, before.level(), null, "", snbt));
            return Optional.empty();
        }
        // An Orb of Chaos result is read first: a "+3 enchants" raises the enchant level too.
        if (chaosGained(before.flags(), after.flags())
                || (!Chaos.loreLine(before.lore()) && Chaos.loreLine(after.lore())))
            return Optional.of(make(
                    id,
                    t,
                    before,
                    Kind.CHAOS,
                    Outcome.CHAOS_IMPROVED,
                    after.level(),
                    ChaosImprovement.of(before, after),
                    ChaosImprovement.detail(before, after),
                    ""));
        if (after.level() > before.level())
            return Optional.of(make(id, t, before, Kind.ENCHANT, Outcome.SUCCESS, after.level(), null, "", snbt));
        // A protected scroll that failed: the failure line, the item still there at its level, a protection scroll on
        // it.
        if (after.level() == before.level()
                && before.protectedItem()
                && (failure == Failure.SAVED || !after.protectedItem()))
            return Optional.of(make(id, t, before, Kind.ENCHANT, Outcome.SAVED, before.level(), null, "", ""));
        return Optional.empty();
    }

    /** The same without a snapshot. */
    public static Optional<UpgradeAttempt> classify(
            String id, long t, UpgradeItem before, UpgradeItem after, Failure failure, boolean orbUsed) {
        return classify(id, t, before, after, failure, orbUsed, "");
    }

    private static UpgradeAttempt make(
            String id,
            long t,
            UpgradeItem b,
            Kind kind,
            Outcome outcome,
            int levelAfter,
            ChaosImprovement improvement,
            String detail,
            String snbt) {
        int target = kind == Kind.ENCHANT ? b.level() + 1 : 0;
        return new UpgradeAttempt(
                id,
                t,
                kind,
                b.type(),
                b.tier(),
                b.rarity(),
                target,
                b.protectedItem(),
                outcome,
                levelAfter,
                improvement,
                detail,
                snbt,
                b.mythic());
    }
}
