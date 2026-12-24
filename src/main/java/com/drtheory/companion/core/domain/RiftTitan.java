package com.drtheory.companion.core.domain;

import java.util.Locale;

/**
 * The rift-stone boss "Monstrous / Colossal / Menacing / Malevolent Rift Titan": its adjective is its rarity, and the name is drawn in that
 * rarity's colour (uncommon green, rare aqua, epic purple, legendary gold). Only a name that ends in "Rift Titan" counts; a mob like
 * "Menacing Wall Bandit" is not one. Pure.
 */
public final class RiftTitan {

    /** The legacy colour code ({@code §} and a letter) of the title's rarity, or null when {@code name} is no Rift Titan. */
    public static String colour(String name) {
        if (name == null) return null;
        String n = name.trim().toLowerCase(Locale.ROOT);
        if (!n.endsWith("rift titan")) return null;
        if (n.contains("monstrous")) return "§a";
        if (n.contains("colossal")) return "§b";
        if (n.contains("menacing")) return "§5";
        if (n.contains("malevolent")) return "§6";
        return null;
    }

    /** {@code name} behind its rarity colour when it is a Rift Titan, else behind {@code fallback}. */
    public static String styled(String name, String fallback) {
        String c = colour(name);
        return (c != null ? c : fallback) + name;
    }

    private RiftTitan() {}
}
