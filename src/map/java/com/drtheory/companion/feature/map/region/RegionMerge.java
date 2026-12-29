package com.drtheory.companion.feature.map.region;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The data priority per chunk: what DR's region tab said while you walked ({@link RegionGrid} samples) wins over what was
 * painted ({@link RegionPaint}), which wins over the wiki / database. A painted chunk that contradicts a sample is a
 * conflict: it is shown (red hatched outline, a count in paint mode) and never replaces the sample. Pure.
 */
public final class RegionMerge {

    public enum Source {
        SAMPLE,
        PAINTED,
        NONE
    }

    /** The winning value of a chunk; {@code subregion} may be null (area only). */
    public record Resolved(String area, String subregion, Source source, boolean conflict) {
        public static final Resolved NONE = new Resolved(null, null, Source.NONE, false);

        public String label() {
            boolean sub = subregion != null && !subregion.isBlank();
            return (area == null ? "" : area) + (sub ? (area == null || area.isBlank() ? "" : " › ") + subregion : "");
        }
    }

    /** Sample first, else painted, else none. */
    public static Resolved resolve(RegionGrid.Key sample, RegionPaint.Entry painted) {
        if (sample != null)
            return new Resolved(
                    sample.area(), sample.region(), Source.SAMPLE, painted != null && disagree(sample, painted));
        if (painted != null) return new Resolved(painted.area(), painted.subregion(), Source.PAINTED, false);
        return Resolved.NONE;
    }

    /** Whether painted contradicts the sample: a name both give differs (case aside); a part only one gives is not a contradiction. */
    public static boolean disagree(RegionGrid.Key sample, RegionPaint.Entry painted) {
        return differ(sample.area(), painted.area()) || differ(sample.region(), painted.subregion());
    }

    private static boolean differ(String a, String b) {
        if (a == null || a.isBlank() || b == null || b.isBlank()) return false;
        return !a.trim().equalsIgnoreCase(b.trim());
    }

    /** The painted chunks whose sample says something else. {@code samples} is {@link RegionGrid#chunkMap}. */
    public static Set<Long> conflicts(Map<Long, RegionPaint.Entry> painted, Map<Long, RegionGrid.Key> samples) {
        Set<Long> out = new HashSet<>();
        painted.forEach((pos, e) -> {
            RegionGrid.Key s = samples.get(pos);
            if (s != null && disagree(s, e)) out.add(pos);
        });
        return out;
    }

    private RegionMerge() {}
}
