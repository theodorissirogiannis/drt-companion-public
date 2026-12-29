package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.feature.map.atlas.Alignment;
import com.drtheory.companion.feature.map.region.api.RegionRanges;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The development view of the regions (plan region-dev-view): a painting of its own ({@link RegionPaint}, all heights, overlapping
 * sub-regions allowed), the attributes of each name ({@link RegionAttr}: kind, alignment, layer) and the level ranges the owner switched
 * off ({@link RegionRanges#offKey}). Local only, saved as {@code regions-dev.json} by {@link RegionDevStore}, never exported. Thread-safe.
 */
public final class RegionDev {

    private final RegionPaint paint = new RegionPaint(true);
    private final Set<String> off = new TreeSet<>();
    private final Map<String, RegionAttr> attrs = new TreeMap<>();
    private final Map<String, String[]> declared =
            new TreeMap<>(); // names added with "+ New", before any chunk is painted: key -> {area, sub or null}
    private final Map<String, RegionReview.Verdict> verdicts =
            new TreeMap<>(); // the review list's verdicts by RegionRanges.key
    private int metaVersion;

    public RegionPaint paint() {
        return paint;
    }

    public synchronized boolean isDisabled(String offKey) {
        return off.contains(offKey);
    }

    public synchronized boolean isDisabled(String area, String sub, int tier) {
        return off.contains(RegionRanges.offKey(area, sub, tier));
    }

    /** Switches one tier range of a region (sub null) or sub-region on or off. */
    public synchronized void setDisabled(String area, String sub, int tier, boolean disabled) {
        boolean changed = disabled
                ? off.add(RegionRanges.offKey(area, sub, tier))
                : off.remove(RegionRanges.offKey(area, sub, tier));
        if (changed) metaVersion++;
    }

    /** Adds a switched-off key as saved (loading). */
    synchronized void addOffKey(String offKey) {
        if (off.add(offKey)) metaVersion++;
    }

    public synchronized Set<String> disabledSnapshot() {
        return new TreeSet<>(off);
    }

    // ------------------------------------------------------------------ attributes

    /** The attributes of a region (sub null) or sub-region / landmark by name; defaults when none were set. */
    public synchronized RegionAttr attr(String area, String sub) {
        RegionAttr a = attrs.get(RegionRanges.key(area, sub));
        return a != null ? a : RegionAttr.defaults(sub);
    }

    public synchronized boolean isLandmark(String key) {
        RegionAttr a = attrs.get(key);
        return a != null && a.kind() == RegionAttr.Kind.LANDMARK;
    }

    public synchronized boolean isLandmark(RegionPaint.Entry e) {
        return isLandmark(RegionRanges.key(e.area(), e.subregion()));
    }

    private void put(String area, String sub, RegionAttr a) {
        String key = RegionRanges.key(area, sub);
        RegionAttr old = attrs.get(key);
        if (a.isDefault(sub)) attrs.remove(key);
        else attrs.put(key, a);
        if (!Objects.equals(old, attrs.get(key))) metaVersion++;
    }

    /** Sets a sub-region's kind (sub-region or landmark); a region (sub null) is always a region. */
    public synchronized void setKind(String area, String sub, RegionAttr.Kind kind) {
        if (sub == null || sub.isBlank()) return;
        put(area, sub, attr(area, sub).withKind(kind == RegionAttr.Kind.REGION ? RegionAttr.Kind.SUB_REGION : kind));
    }

    /** Sets a sub-region's alignment (null clears it); regions and landmarks have none, so the call is ignored for them. */
    public synchronized void setAlignment(String area, String sub, Alignment a) {
        if (sub == null || sub.isBlank() || attr(area, sub).kind() != RegionAttr.Kind.SUB_REGION) return;
        put(area, sub, attr(area, sub).withAlignment(a));
    }

    public synchronized void setLayer(String area, String sub, RegionAttr.Layer layer) {
        if (sub == null || sub.isBlank()) return;
        put(area, sub, attr(area, sub).withLayer(layer));
    }

    /** Loading: stores the attributes saved for a key as they are. */
    synchronized void loadAttr(String key, RegionAttr a) {
        if (!a.equals(attrs.get(key))) {
            attrs.put(key, a);
            metaVersion++;
        }
    }

    public synchronized Map<String, RegionAttr> attrSnapshot() {
        return new TreeMap<>(attrs);
    }

    // ------------------------------------------------------------------ declared names

    /** Declares a name (sub null = a region); false when it is already declared or painted. */
    public synchronized boolean declare(String area, String sub) {
        String key = RegionRanges.key(area, sub);
        if (declared.containsKey(key)) return false;
        for (List<RegionPaint.Entry> l : paint.snapshot().values())
            for (RegionPaint.Entry e : l)
                if (RegionRanges.key(e.area(), e.subregion()).equals(key)) return false;
        declared.put(key, new String[] {area.trim(), sub == null || sub.isBlank() ? null : sub.trim()});
        metaVersion++;
        return true;
    }

    /** Loading: a declared name as saved. */
    synchronized void loadDeclared(String area, String sub) {
        if (declared.putIfAbsent(RegionRanges.key(area, sub), new String[] {area, sub}) == null) metaVersion++;
    }

    /** The declared names as {area, sub or null}, sorted. */
    public synchronized List<String[]> declaredNames() {
        return new ArrayList<>(declared.values());
    }

    // ------------------------------------------------------------------ review

    /** Saves a verdict for a name (null clears it). */
    public synchronized void setVerdict(String area, String sub, RegionReview.Verdict v) {
        String key = RegionRanges.key(area, sub);
        RegionReview.Verdict old = v == null ? verdicts.remove(key) : verdicts.put(key, v);
        if (!Objects.equals(old, v)) metaVersion++;
    }

    /** Loading: a verdict as saved. */
    synchronized void loadVerdict(String key, RegionReview.Verdict v) {
        verdicts.put(key, v);
        metaVersion++;
    }

    public synchronized Map<String, RegionReview.Verdict> verdictSnapshot() {
        return new TreeMap<>(verdicts);
    }

    // ------------------------------------------------------------------ renames

    /**
     * Applies the retired and moved names ({@link RegionRenames}) to this view: removed names lose their chunk entries, attributes, declared
     * names, verdicts and switched-off ranges; renamed ones move (a chunk that already holds the target keeps one entry; the target's own
     * attributes win). Then the world's declared regions are added. Idempotent. Returns how many chunk entries changed.
     */
    public synchronized int applyRenames(RegionRenames r, String world) {
        int n = 0;
        for (Map.Entry<Long, List<RegionPaint.Entry>> c : paint.snapshot().entrySet()) {
            List<RegionPaint.Entry> out = new ArrayList<>();
            boolean changed = false;
            for (RegionPaint.Entry e : c.getValue()) {
                String[] m = r.map(e.area(), e.subregion());
                if (m == null) {
                    changed = true;
                    n++;
                    continue;
                }
                RegionPaint.Entry ne = e;
                if (!RegionRanges.key(m[0], m[1]).equals(RegionRanges.key(e.area(), e.subregion()))) {
                    ne = new RegionPaint.Entry(m[0], m[1], e.ts(), e.yMin(), e.yMax());
                    changed = true;
                    n++;
                }
                boolean dup = false;
                for (RegionPaint.Entry o : out)
                    if (RegionRanges.key(o.area(), o.subregion()).equals(RegionRanges.key(ne.area(), ne.subregion())))
                        dup = true;
                if (!dup) out.add(ne);
            }
            if (changed) paint.set(c.getKey(), out);
        }
        for (String k : new ArrayList<>(attrs.keySet())) {
            if (!r.retired(k)) continue;
            RegionAttr a = attrs.remove(k);
            String[] p = k.split("\\|", 2);
            String[] m = r.map(p[0], p[1].isEmpty() ? null : p[1]);
            if (m != null && m[1] != null) attrs.putIfAbsent(RegionRanges.key(m[0], m[1]), a);
            metaVersion++;
        }
        for (String k : new ArrayList<>(declared.keySet())) {
            if (!r.retired(k)) continue;
            String[] d = declared.remove(k);
            String[] m = r.map(d[0], d[1]);
            if (m != null) declared.putIfAbsent(RegionRanges.key(m[0], m[1]), new String[] {m[0], m[1]});
            metaVersion++;
        }
        if (verdicts.keySet().removeIf(r::retired)) metaVersion++;
        if (off.removeIf(k -> k.contains("#") && r.retired(k.substring(0, k.lastIndexOf('#'))))) metaVersion++;
        for (String region : r.regionsFor(world)) {
            String key = RegionRanges.key(region, null);
            if (declared.containsKey(key)) continue;
            boolean painted = false;
            for (List<RegionPaint.Entry> l : paint.snapshot().values())
                for (RegionPaint.Entry e : l)
                    if (RegionRanges.key(e.area(), null).equals(key)) {
                        painted = true;
                        break;
                    }
            if (!painted) {
                declared.put(key, new String[] {region, null});
                metaVersion++;
            }
        }
        return n;
    }

    /** Changes with every edit of the painting, the attributes or the switches (a cache key). */
    public synchronized int version() {
        return paint.version() + metaVersion;
    }

    public synchronized boolean isEmpty() {
        return paint.size() == 0;
    }
}
