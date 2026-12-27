package com.drtheory.companion.core.skills;

/**
 * The skill-tree passives that act on the target's state (a plate shows an icon for each that applies): Frenzy (target under
 * 20 % HP), Cull The Weak (slowed target) and Potency (poisoned target). Each knows its node, its class tree (from the
 * {@link SkillCatalog}) and the condition. Pure.
 */
public enum TargetNodes {
    FRENZY("Frenzy"),
    CULL("Cull The Weak"),
    POTENCY("Potency");

    /** The share of max HP below which Frenzy applies. */
    public static final float LOW_HP = 0.2F;

    private final String node;

    TargetNodes(String node) {
        this.node = node;
    }

    /** The node's name in the skill tree. */
    public String node() {
        return node;
    }

    /** The class tree the node belongs to ("" when the catalog has none). */
    public String cls() {
        String c = SkillCatalog.classOf(node);
        return c == null ? "" : c;
    }

    /** Whether the target's state makes the node apply: {@code hpFraction} 0 to 1 (1 when unknown). */
    public boolean holds(float hpFraction, boolean slowed, boolean poisoned) {
        return switch (this) {
            case FRENZY -> hpFraction < LOW_HP;
            case CULL -> slowed;
            case POTENCY -> poisoned;
        };
    }
}
