package com.drtheory.companion.core.domain.upgrade;

import com.drtheory.companion.core.domain.event.DomainEvent;

/**
 * One enchant scroll or Orb of Chaos used on an item. Each one written is also published as a fact for the modules that react to
 * upgrades.
 *
 * @param id          identifies the attempt across folders (the item's dupe id and the time)
 * @param t           when it was seen, epoch ms
 * @param kind        the scroll or the orb
 * @param itemType    {@code dr:type} of the item
 * @param tier        its tier
 * @param rarity      its rarity name, or ""
 * @param target      the plus level the scroll was after (the item's level before, plus one); 0 for an orb
 * @param protectedBefore whether a protection scroll was on the item
 * @param outcome     what happened
 * @param levelAfter  the item's level after a success, else the level it had
 * @param improvement what an Orb of Chaos changed (null for the other outcomes)
 * @param detail      the stat lines it changed, short, or ""
 * @param snbt        the post-enchant item snapshot for a success, the pre-attempt snapshot for a loss, or ""
 * @param mythic      {@code dr:mythic} of the item before (0 a normal item, 1 or 2 a mythic one), -1 when an old row does not say
 */
public record UpgradeAttempt(
        String id,
        long t,
        Kind kind,
        String itemType,
        int tier,
        String rarity,
        int target,
        boolean protectedBefore,
        Outcome outcome,
        int levelAfter,
        ChaosImprovement improvement,
        String detail,
        String snbt,
        int mythic)
        implements DomainEvent {

    public UpgradeAttempt {
        snbt = snbt == null ? "" : snbt;
    }

    /** An attempt whose mythic tag is not known. */
    public UpgradeAttempt(
            String id,
            long t,
            Kind kind,
            String itemType,
            int tier,
            String rarity,
            int target,
            boolean protectedBefore,
            Outcome outcome,
            int levelAfter,
            ChaosImprovement improvement,
            String detail,
            String snbt) {
        this(
                id,
                t,
                kind,
                itemType,
                tier,
                rarity,
                target,
                protectedBefore,
                outcome,
                levelAfter,
                improvement,
                detail,
                snbt,
                -1);
    }

    /** An attempt that keeps no item snapshot. */
    public UpgradeAttempt(
            String id,
            long t,
            Kind kind,
            String itemType,
            int tier,
            String rarity,
            int target,
            boolean protectedBefore,
            Outcome outcome,
            int levelAfter,
            ChaosImprovement improvement,
            String detail) {
        this(
                id,
                t,
                kind,
                itemType,
                tier,
                rarity,
                target,
                protectedBefore,
                outcome,
                levelAfter,
                improvement,
                detail,
                "");
    }

    /** Whether the item was a mythic one; false for a normal item and for an old row that does not say (see {@link #mythicKnown()}). */
    public boolean isMythic() {
        return mythic > 0;
    }

    /** Whether the row says if the item was mythic. */
    public boolean mythicKnown() {
        return mythic >= 0;
    }

    /** The plus levels the summary shows. */
    public static final int FIRST_COUNTED = 4;

    public static final int LAST_COUNTED = 8;

    public enum Kind {
        ENCHANT,
        CHAOS
    }

    public enum Outcome {
        SUCCESS,
        SAVED,
        DESTROYED,
        CHAOS_IMPROVED,
        CHAOS_DESTROYED
    }

    /** Whether the summary's +4 to +8 table counts it. */
    public boolean counted() {
        return kind == Kind.ENCHANT && target >= FIRST_COUNTED && target <= LAST_COUNTED;
    }
}
