package com.drtheory.companion.platform.session;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The named elites' dry counts (kills since one of the elite's items dropped, see {@code core.dry.DryModel}): the capture module's live
 * model writes them, the objectives card reads them, so the HUD does not depend on capture. Empty while the dry tracker is off, the
 * history is still being read or there is no character; cleared on disconnect.
 */
public final class SharedDry {

    private static volatile @Nullable Map<String, Long> elites;

    private static volatile @Nullable Map<Integer, Long> tiers;

    private SharedDry() {}

    /** Replaces the tiers' dry counts (tier 1..5, kills since an item of the tier last dropped). */
    public static void setTiers(Map<Integer, Long> counts) {
        tiers = Map.copyOf(counts);
    }

    /** The dry count of a tier (kills since an item of it last dropped), or -1 when it is not known. */
    public static long tierDry(int tier) {
        Map<Integer, Long> m = tiers;
        if (m == null) return -1;
        Long v = m.get(tier);
        return v == null ? 0 : v;
    }

    /** Replaces the counts (elite name as the dry model keys it, kills since its last drop). */
    public static void setElites(Map<String, Long> counts) {
        elites = Map.copyOf(counts);
    }

    /** Forgets every count (the tracker is off, the character is unknown, the world was left). */
    public static void clear() {
        elites = null;
        tiers = null;
    }

    /**
     * The dry count of the elite an objectives card is titled with ("Mitsuki, The Dominator", also "Active Mitsuki, The Dominator"),
     * or -1 when it is not known. An elite with no recorded kill is 0 once the counts are known.
     */
    public static long eliteDry(@Nullable String cardTitle) {
        Map<String, Long> m = elites;
        if (m == null || cardTitle == null) return -1;
        String t = cardTitle.trim().replaceAll("\\s+", " ");
        if (t.startsWith("Active ")) t = t.substring(7);
        if (t.isEmpty()) return -1;
        Map<String, Long> byName = new HashMap<>();
        for (Map.Entry<String, Long> e : m.entrySet()) byName.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue());
        Long v = byName.get(t.toLowerCase(Locale.ROOT));
        return v == null ? 0 : v;
    }
}
