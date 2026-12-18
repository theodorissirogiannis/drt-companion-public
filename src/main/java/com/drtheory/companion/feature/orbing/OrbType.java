package com.drtheory.companion.feature.orbing;

/** The two rerolling orbs: which {@code dr:type} marks the stack and which custom-data section it rerolls. */
public enum OrbType {
    /** Orb of Reforging (magma cream): rerolls every rolled entry of dr:modifiers (permanent stats). */
    REFORGE("REFORGING_ORB", "modifiers", "Reforge"),
    /** Orb of Divinity (paper): rerolls every rolled entry of dr:temp_modifiers (bonus stats). */
    DIVINITY("DIVINE_ORB", "temp_modifiers", "Divinity");

    /** The orb stack's {@code dr:type}. */
    public final String drType;
    /** The custom-data key (without {@code dr:}) whose rolled entries this orb rerolls. */
    public final String section;

    public final String label;

    OrbType(String drType, String section, String label) {
        this.drType = drType;
        this.section = section;
        this.label = label;
    }

    /** The orb for a {@code dr:type} value, or null when it is not one of the two. */
    public static OrbType fromDrType(String drType) {
        for (OrbType t : values()) if (t.drType.equals(drType)) return t;
        return null;
    }
}
