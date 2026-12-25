package com.drtheory.companion.core.combat;

import java.util.Locale;

/** What a damage line's name is: the mob without DR's elite mark, or an environment source. Pure. */
public final class Names {

    private Names() {}

    /** The name without the elite mark in front and extra spaces: "☣ Pretty Bandit" is "Pretty Bandit"; null is "". */
    public static String clean(String name) {
        if (name == null) return "";
        String n = name.trim().replaceAll("\\s+", " ");
        int i = 0;
        while (i < n.length() && !Character.isLetterOrDigit(n.charAt(i))) i++;
        return n.substring(i);
    }

    /** Whether the name is a training dummy ("Player1's DPS Dummy"): its fights are their own records, outside the PvE total. */
    public static boolean dummy(String name) {
        return clean(name).toLowerCase(Locale.ROOT).endsWith("dps dummy");
    }

    /**
     * Whether the name is an environment source, not a mob: DR prints fall, lava, fire and the like in capitals ("FALL", "CONTACT",
     * "IN FIRE"). A name with a digit is not one. (A player is checked first by the caller.)
     */
    public static boolean environment(String name) {
        String n = clean(name);
        if (n.length() < 3) return false;
        boolean letter = false;
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (Character.isDigit(c)) return false;
            if (Character.isLetter(c)) letter = true;
        }
        return letter && n.equals(n.toUpperCase(Locale.ROOT));
    }
}
