package com.drtheory.companion.feature.orbing.model;

import com.drtheory.companion.feature.orbing.OrbRun;
import com.drtheory.companion.feature.orbing.OrbType;

/** What may be marked as the item to orb (pure). */
public final class OrbMarking {

    /** The status for a protected item. */
    public static final String PROTECTED = "§cProtected — unprotect it first";

    private OrbMarking() {}

    /**
     * Why the item in a slot cannot be marked, or null when it can.
     *
     * @param empty the slot is empty
     * @param slotIndex the menu slot
     * @param isOrb the item is an orb
     * @param dupeId the item's dupe id, or null
     * @param refused the item is protected
     * @param reforge the item has Reforge lines
     * @param divinity the item has Divinity lines
     */
    public static String refusal(
            boolean empty,
            int slotIndex,
            boolean isOrb,
            String dupeId,
            boolean refused,
            boolean reforge,
            boolean divinity) {
        if (!empty && !OrbRun.markable(slotIndex)) return "§cMove the item into your inventory";
        if (empty || isOrb) return "§cThat is not an item to orb";
        if (dupeId == null) return "§cThat item has no dupe id";
        if (refused) return PROTECTED;
        if (!reforge && !divinity) return "§cThat item has no rollable lines";
        return null;
    }

    /** The orb type to show for a newly marked item: the current one unless the item has none of its lines. */
    public static OrbType typeFor(OrbType current, boolean reforge, boolean divinity) {
        if (current == OrbType.REFORGE && !reforge) return OrbType.DIVINITY;
        if (current == OrbType.DIVINITY && !divinity) return OrbType.REFORGE;
        return current;
    }
}
