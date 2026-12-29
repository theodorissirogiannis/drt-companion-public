package com.drtheory.companion.core.domain.profile;

/**
 * One node of the Profile menu's skill tree.
 *
 * @param name the node's name ({@code Grave Robber}; for an active or modifier the name after the prefix)
 * @param kind a ranked passive, an active ability or a skill modifier
 * @param rank points put in (0 for an active or modifier)
 * @param max the most points ({@code 0} for an active or modifier)
 * @param current the {@code Current:} value as shown ({@code 5}, {@code 40%}, {@code 6/s}), empty when none
 * @param next the {@code Next Level:} value as shown, empty at the maximum
 * @param tree the tree it sits in ({@code The Rogue}), empty when not known
 */
public record SkillNode(String name, Kind kind, int rank, int max, String current, String next, String tree) {

    public SkillNode(String name, Kind kind, int rank, int max, String current, String next) {
        this(name, kind, rank, max, current, next, "");
    }

    /** This node in {@code treeName}. */
    public SkillNode inTree(String treeName) {
        return new SkillNode(name, kind, rank, max, current, next, treeName);
    }

    /** What a node is. */
    public enum Kind {
        PASSIVE,
        ACTIVE,
        MODIFIER
    }

    /** The number in {@link #current}, 0 when it has none. */
    public double currentValue() {
        return ProfileText.number(current);
    }
}
