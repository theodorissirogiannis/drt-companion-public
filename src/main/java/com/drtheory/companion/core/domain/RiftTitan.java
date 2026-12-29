package com.drtheory.companion.core.domain;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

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

    private static final Pattern TRINKET =
            Pattern.compile("\\b(Ring|Amulet|Glove|Lure|Relic)\\b", Pattern.CASE_INSENSITIVE);

    /** Canonical grade adjective, including legacy rarity labels. */
    public static String grade(String value) {
        if (value == null) return "unknown";
        return switch (value.strip().toLowerCase(Locale.ROOT)) {
            case "monstrous", "uncommon" -> "Monstrous";
            case "colossal", "rare" -> "Colossal";
            case "menacing", "epic" -> "Menacing";
            case "malevolent", "legendary" -> "Malevolent";
            default -> "unknown";
        };
    }

    /** Reward hovers sometimes omit their type and rarity tags. */
    public static String rewardRarity(String type, String name, String rarity, List<String> lore) {
        if (!"TRINKET".equals(type) && (name == null || !TRINKET.matcher(name).find())) return null;
        if (rarity != null) {
            String normalized = rarity.toUpperCase(Locale.ROOT);
            if (List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY").contains(normalized)) return normalized;
        }
        if (lore == null) return null;
        for (String line : lore.subList(0, Math.min(4, lore.size()))) {
            String cleaned = line.replaceFirst("(?i) \\[Lv \\d+\\]$", "");
            String found = SlotBox.rarity("TRINKET", name, List.of(cleaned));
            if (found != null
                    && List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY")
                            .contains(found)) return found;
        }
        return null;
    }

    private RiftTitan() {}
}
