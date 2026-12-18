package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.feature.map.atlas.Alignment;
import com.drtheory.companion.feature.map.obs.PaintHistory;
import com.drtheory.companion.feature.map.obs.RegionAttr;
import com.drtheory.companion.feature.map.obs.RegionDev;
import com.drtheory.companion.feature.map.obs.RegionGeneral;
import com.drtheory.companion.feature.map.obs.RegionGrid;
import com.drtheory.companion.feature.map.obs.RegionPaint;
import com.drtheory.companion.feature.map.obs.RegionRanges;
import com.drtheory.companion.feature.map.obs.RegionRenames;
import com.drtheory.companion.feature.map.obs.RegionReview;
import com.drtheory.companion.feature.map.obs.RegionSeed;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Bulk edits of the development view that the Paint regions panel starts: seeding from the borders and the "(general)" fill. */
public final class PaintDevOps {

    private PaintDevOps() {}

    /** Copies what the map resolves for every chunk into the dev view's gaps (runs off the main thread); returns the status line. */
    public static String seed(
            PaintStores st,
            String world,
            RegionDev dev,
            Map<Long, RegionGrid.Key> samples,
            Map<Long, RegionPaint.Entry> painted,
            long now) {
        Map<Long, String[]> outline = RegionSeed.outlineChunks(st.atlas(), world);
        Map<Long, RegionPaint.Entry> merged = RegionSeed.merge(samples, painted, outline, now);
        int n = 0;
        RegionRenames ren = RegionRenames.bundled();
        for (Map.Entry<Long, RegionPaint.Entry> e : merged.entrySet()) {
            if (dev.paint().lookup(RegionPaint.cx(e.getKey()), RegionPaint.cz(e.getKey()), null) != null)
                continue; // never over the owner's own painting
            String[] m = ren.map(
                    e.getValue().area(),
                    e.getValue().subregion()); // retired names are not seeded, moved ones under their new name
            if (m == null) continue;
            dev.paint()
                    .paint(
                            e.getKey(),
                            new RegionPaint.Entry(
                                    m[0],
                                    m[1],
                                    e.getValue().ts(),
                                    e.getValue().yMin(),
                                    e.getValue().yMax()));
            n++;
        }
        int al = 0;
        for (Map.Entry<String, Alignment> a :
                RegionSeed.alignments(samples).entrySet()) { // the zone icon, when the whole sub-region agrees
            String[] k = a.getKey().split("\\|", 2);
            if (RegionRenames.bundled().retired(a.getKey())) continue;
            if (dev.attr(k[0], k[1]).alignment() == null && dev.attr(k[0], k[1]).kind() == RegionAttr.Kind.SUB_REGION) {
                dev.setAlignment(k[0], k[1], a.getValue());
                al++;
            }
        }
        st.changed(world);
        return "Seeded " + n + " chunks, " + al + " alignments (existing dev chunks kept; not undoable)";
    }

    /** Paints "&lt;Region&gt; (general)" on the region's chunks that have no sub-region and the gaps between its chunks; returns the status line. */
    public static String fillGeneral(PaintStores st, String world, String selArea, PaintHistory h, long now) {
        if (selArea == null) return "Select a region first";
        RegionPaint paint = st.dev(world).paint();
        RegionDev devView = st.dev(world);
        Map<Long, RegionPaint.Entry> add =
                RegionGeneral.fillAll(paint.effectiveAll(null), now, devView::isLandmark, selArea);
        if (add.isEmpty()) return "No gaps to fill in " + selArea;
        h.begin();
        for (Map.Entry<Long, RegionPaint.Entry> e : add.entrySet()) {
            h.touch(paint, e.getKey());
            paint.erase(
                    e.getKey(),
                    null,
                    null,
                    e.getValue().area(),
                    null); // the region-only entry the general one replaces
            paint.paint(e.getKey(), e.getValue());
        }
        if (h.end(paint)) st.changed(world);
        return "General filled " + add.size() + " chunks of " + selArea;
    }

    /** Runs {@link #seed} on a daemon thread; {@code say} gets the status line, {@code done} runs at the end either way. */
    public static void seedAsync(
            PaintStores st,
            String world,
            RegionDev dev,
            Map<Long, RegionGrid.Key> samples,
            Map<Long, RegionPaint.Entry> painted,
            Consumer<String> say,
            Runnable done) {
        Thread t = new Thread(
                () -> {
                    try {
                        say.accept(seed(st, world, dev, samples, painted, System.currentTimeMillis()));
                    } catch (RuntimeException ex) {
                        say.accept("Seeding failed");
                    } finally {
                        done.run();
                    }
                },
                "drt-region-seed");
        t.setDaemon(true);
        t.start();
    }

    /** The selected sub-region / landmark switches between the two kinds. */
    public static void cycleKind(PaintStores st, String world, String area, String sub) {
        RegionDev dev = st.dev(world);
        RegionAttr at = dev.attr(area, sub);
        dev.setKind(
                area,
                sub,
                at.kind() == RegionAttr.Kind.LANDMARK ? RegionAttr.Kind.SUB_REGION : RegionAttr.Kind.LANDMARK);
        st.changed(world);
    }

    public static void cycleLayer(PaintStores st, String world, String area, String sub) {
        RegionDev dev = st.dev(world);
        dev.setLayer(area, sub, dev.attr(area, sub).layer().next());
        st.changed(world);
    }

    /** Sets the alignment; a second click on the same one clears it. */
    public static void toggleAlignment(PaintStores st, String world, String area, String sub, Alignment a) {
        RegionDev dev = st.dev(world);
        dev.setAlignment(area, sub, a == dev.attr(area, sub).alignment() ? null : a);
        st.changed(world);
    }

    public static void toggleRange(PaintStores st, String world, String area, String sub, RegionRanges.Tier t) {
        st.dev(world).setDisabled(area, sub, t.tier(), t.enabled());
        st.changed(world);
    }

    /** Approves (or flags as an issue, with {@code note}) a placed name. */
    public static void verdict(PaintStores st, String world, RegionReview.Item it, boolean approve, String note) {
        st.dev(world)
                .setVerdict(
                        it.area(),
                        it.sub(),
                        new RegionReview.Verdict(
                                approve ? RegionReview.Status.APPROVED : RegionReview.Status.ISSUE,
                                it.fingerprint(),
                                note == null || note.isEmpty() ? null : note));
        st.changed(world);
    }

    /** The index of the next name that is not approved after the selected one, or -1 when everything is. */
    public static int nextToReview(List<RegionReview.Item> items, String selArea, String selSub) {
        int cur = -1;
        for (int i = 0; i < items.size(); i++)
            if (items.get(i).key().equals(selArea == null ? "" : RegionRanges.key(selArea, selSub))) cur = i;
        return RegionReview.next(items, cur);
    }
}
