package com.drtheory.companion.feature.map.obs.ponds;

import com.drtheory.companion.core.domain.Fish;
import java.util.List;
import java.util.Locale;

/**
 * Which tropical fish variant is which DR fish, and so which tier. Confirmed from 598 distinct fish in recorded debug
 * entity logs joined with catch-labelled ponds: every variant lives only in its own areas and every pond with catches matches.
 * The variant is the pattern, the base colour and the pattern colour (Minecraft's own names). One table, here. Pure (no
 * Minecraft types).
 * <ul>
 * <li>Sardine T1 = sunstreak, light_gray, white</li>
 * <li>Herring T2 = brinely, light_blue, white</li>
 * <li>Cod T3 = spotty, brown, white</li>
 * <li>Tuna T4 = kob, blue, yellow</li>
 * <li>Swordfish T5 = dasher, black, light_blue (Avalon)</li>
 * </ul>
 */
public final class FishVariants {

    /** A known variant: its key ("sunstreak/light_gray/white"), DR species and tier. */
    public record Known(String key, String species, int tier) {}

    private static Known known(String key, int tier) {
        return new Known(key, Fish.name(tier), tier);
    }

    public static final List<Known> TABLE = List.of(
            known("sunstreak/light_gray/white", 1),
            known("brinely/light_blue/white", 2),
            known("spotty/brown/white", 3),
            known("kob/blue/yellow", 4),
            known("dasher/black/light_blue", 5));

    /**
     * Vanilla's default {@code TropicalFish} variant (kob, white, white): what a client shows before the server's entity data arrives. It is
     * no real DR fish, so it is never recorded; the fish is read again on a later poll.
     */
    public static final String DEFAULT = "kob/white/white";

    /** Whether the key is the not-yet-synced default variant. */
    public static boolean isDefault(String key) {
        return DEFAULT.equals(key);
    }

    /** The key of a variant: {@code pattern/base/patternColor}, as Minecraft names them ("sunstreak/light_gray/white"). */
    public static String key(String pattern, String base, String patternColor) {
        return (pattern + "/" + base + "/" + patternColor).toLowerCase(Locale.ROOT);
    }

    /** The known variant for a key, or null (unknown variant, or none read). */
    public static Known of(String key) {
        if (key == null) return null;
        for (Known k : TABLE) if (k.key().equals(key)) return k;
        return null;
    }

    /** The known variant of a DR fish species ("Sardine", any case), or null. */
    public static Known ofSpecies(String species) {
        if (species == null) return null;
        for (Known k : TABLE) if (k.species().equalsIgnoreCase(species)) return k;
        return null;
    }

    private FishVariants() {}
}
