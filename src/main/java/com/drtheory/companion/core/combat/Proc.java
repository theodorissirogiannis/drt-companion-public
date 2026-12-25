package com.drtheory.companion.core.combat;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The procs Dungeon Realms announces with a centred notice ("* CRIT *", "* OPPONENT DODGED (name) *") and a sound. {@code OUT_*} are
 * yours on a target, {@code IN_*} theirs on you, {@code MY_*} your defence, {@code OPP_*} the opponent's defence against you. Pure.
 */
public enum Proc {
    OUT_CRIT("Critical hit", "Crit"),
    OUT_EXECUTE("Execute"),
    OUT_SHATTER("Shatter"),
    OUT_CLEAVE("Cleave"),
    OUT_CRUSH("Crush"),
    OUT_SCORCH("Scorch"),
    OUT_PURIFY("Purify"),
    OUT_SHOCK("Shock"),
    OUT_VOID("Void"),
    OUT_POISON("Poison"),
    OUT_GLOW("Glowing", "Glow"),
    OUT_CHILL("Chill"),
    OUT_SLOW("Slow"),
    OUT_SILENCE("Silence"),
    /** Your hit went through a dodge or block: DR plays a sound and prints no notice. */
    OUT_ACCURACY("Accuracy"),
    IN_EXECUTE("Executed"),
    IN_SHATTER("Shattered"),
    IN_CLEAVE("Cleaved"),
    IN_CRUSH("Crushed"),
    IN_SCORCH("Scorched"),
    IN_PURIFY("Purified"),
    IN_CHILL("Chilled"),
    IN_SHOCK("Shocked"),
    IN_VOID("Voided"),
    IN_POISON("Poisoned"),
    IN_SLOW("Slowed"),
    IN_GLOW("Glowing"),
    IN_SILENCE("Silenced"),
    /** A crit on you, told by the hit line's crit mark (DR prints no crit notice for it). */
    IN_CRIT("Critical hit", "Crit"),
    MY_DODGE("Dodged"),
    MY_BLOCK("Blocked"),
    MY_REFLECT("Reflected"),
    /** "* GUARDED N DMG (N GUARD) *": your guard took the hit. */
    MY_GUARD("Guarded"),
    /** "* GUARD +N *": you gained guard. */
    MY_GUARD_GAIN("Guard gained"),
    OPP_DODGE("Dodged"),
    OPP_BLOCK("Blocked"),
    OPP_REFLECT("Reflected"),
    OPP_GUARD("Guarded");
    private final String label, shortLabel;

    Proc(String label) {
        this(label, label);
    }

    Proc(String label, String shortLabel) {
        this.label = label;
        this.shortLabel = shortLabel;
    }

    /** The stored key, e.g. {@code out.crit}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '.');
    }

    /** The full name, for the combat menu: "Critical hit". */
    public String label() {
        return label;
    }

    /** The name for the small combat HUD lines: "Crit". */
    public String shortLabel() {
        return shortLabel;
    }

    public boolean mine() {
        return name().startsWith("OUT_");
    }

    public boolean theirs() {
        return name().startsWith("IN_");
    }

    /** The proc with this stored key, or null. */
    public static @Nullable Proc ofKey(String key) {
        for (Proc p : values()) if (p.key().equals(key)) return p;
        return null;
    }

    /** A proc that makes its hit bigger (crit, execute, shatter, cleave, crush); the others are effects, not damage. */
    public boolean addsDamage() {
        return switch (this) {
            case OUT_CRIT, OUT_EXECUTE, OUT_SHATTER, OUT_CLEAVE, OUT_CRUSH -> true;
            default -> false;
        };
    }

    /** An ailment that lasts a while on its victim (and can change what hits do). */
    public boolean ailment() {
        return switch (this) {
            case OUT_SCORCH, OUT_PURIFY, OUT_SHOCK, OUT_VOID, OUT_POISON, OUT_GLOW, OUT_CHILL, OUT_SLOW -> true;
            default -> false;
        };
    }
}
