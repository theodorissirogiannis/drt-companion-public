package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.feature.map.LabelLayout;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.obs.RegionAttr;
import com.drtheory.companion.feature.map.obs.RegionCheck;
import com.drtheory.companion.feature.map.obs.RegionColors;
import com.drtheory.companion.feature.map.obs.RegionDev;
import com.drtheory.companion.feature.map.obs.RegionDevStore;
import com.drtheory.companion.feature.map.obs.RegionGeneral;
import com.drtheory.companion.feature.map.obs.RegionGrid;
import com.drtheory.companion.feature.map.obs.RegionGrids;
import com.drtheory.companion.feature.map.obs.RegionMerge;
import com.drtheory.companion.feature.map.obs.RegionPaint;
import com.drtheory.companion.feature.map.obs.RegionPaintStore;
import com.drtheory.companion.feature.map.obs.RegionSelection;
import com.drtheory.companion.feature.map.obs.RegionStyle;
import com.drtheory.companion.feature.map.obs.RegionTiles;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * The paint tool's region display: sub-region outlines and fills (plan P7), through {@link MapOverlayView}, drawn only while
 * the paint tool is on ({@link #setForced}); the samples themselves keep being recorded and feed the statistics, but the map no
 * longer shows them on their own. Two sources, merged by the rule of
 * {@link RegionMerge}: where each sub-region of DR's region tab has been seen ({@link RegionGrid}, learned from
 * {@code regions.jsonl}; a thin border coloured by zone type: safe green, wild yellow, chaotic red, warzone purple, anything
 * else grey) and the chunks painted by hand ({@link RegionPaint}, {@code regions-painted.json}; a border in the region's own
 * colour). Both get a translucent fill in a stable hash colour per (area, sub-region), painted chunks a little stronger.
 * A chunk the samples cover is drawn from the samples; a painted chunk that disagrees with them is a conflict, marked by a red
 * dashed, hatched box. Names sit at the centre of each region's ground between {@value #LABEL_MIN_ZOOM} and
 * {@value #LABEL_MAX_ZOOM} pixels per block, de-cluttered by {@link LabelLayout}. On a height band only samples whose heights
 * overlap the band count, and painted entries for that band (or for all heights) apply.
 * <p>
 * Both parts are built on a background thread into per-512-block-tile geometry ({@link RegionTiles}): the samples at most every
 * {@value #REBUILD_MS} ms (and when the world or layer changes), the painted part whenever the painted data changes. A frame
 * draws only the cached tiles the view touches: one fill per run of same-coloured chunks and per run of edges.
 */
public final class MapRegionOverlay {

    private static final double LABEL_MIN_ZOOM = 0.25, LABEL_MAX_ZOOM = 2.0;
    private static final long REBUILD_MS = 2000L;
    private static final int SAMPLE_ALPHA = 0x2C,
            PAINT_ALPHA = 0x58,
            CONFLICT = 0xFFFF3B3B,
            UNALIGNED = 0xF0FBBF24,
            UNALIGNED_FILL = 0x50FBBF24,
            MAX_HATCH = 600,
            LANDMARK_LINE = 0xF0F5C451;

    private record Label(String text, double x, double z, int colour, int weight) {}

    /** One source's cached drawing data: the geometry per 512-block tile, and the (few) labels. */
    private static final class Part {
        Map<Long, RegionTiles.Geom> tiles = Map.of();
        List<Label> labels = List.of();
    }

    /** What a background build produced for a world, layer and the data versions it read. */
    private record Built(
            String world,
            String layer,
            boolean dev,
            String view,
            int gridVersion,
            int paintVersion,
            long at,
            Part samples,
            Part painted,
            Map<Long, RegionTiles.Geom> conflictTiles,
            Set<Long> conflicts,
            int paintedChunks,
            Map<Long, RegionTiles.Geom> unalignedTiles) {}

    private static volatile Built built;
    private static final AtomicBoolean BUILDING = new AtomicBoolean();
    private static final ExecutorService POOL =
            Workers.register("drt-region-overlay", "map", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-region-overlay");
                t.setDaemon(true);
                return t;
            }));

    private static boolean forced, forcedDev, showObserved, check;
    private static String onlyArea, onlySub;
    private static final LabelLayout LAYOUT = new LabelLayout(2);

    /** The paint tool shows the layer whatever the Layers switch says (and on the caves layer). */
    public static void setForced(boolean f) {
        forced = f;
    }

    /**
     * The paint panel's switches: {@code observed} draws the samples (DR's region tab), and a non-null {@code onlyArea} ("Selected only") draws
     * just that region (and {@code onlySub} within it, when set): its samples, its painted / dev chunks and nothing else.
     */
    public static void setView(boolean observed, String onlyArea, String onlySub) {
        showObserved = observed;
        MapRegionOverlay.onlyArea = onlyArea;
        MapRegionOverlay.onlySub = onlyArea == null ? null : onlySub;
    }

    /** The paint tool's "Show missing": the dev view's chunks without an alignment are hatched in amber. */
    public static void setCheck(boolean on) {
        check = on;
    }

    private static String viewKey() {
        return forcedDev + "|" + showObserved + "|" + onlyArea + "|" + onlySub + "|" + check;
    }

    /**
     * Shows the development view ({@link RegionDevStore}) instead of the samples and the painting: its own chunks only, no conflicts. Set with
     * {@link #setForced}, by the paint tool's Dev target or the Regions button's Dev state.
     */
    public static void setDev(boolean dev) {
        forcedDev = dev;
    }

    /** Painted chunks (of the last drawn world and layer) that disagree with the samples. */
    public static int conflictCount() {
        Built b = built;
        return b == null ? 0 : b.conflicts().size();
    }

    /** The border colour of a zone type (ARGB, translucent). */
    public static int zoneColour(String zone) {
        String z = zone == null ? "" : zone.toLowerCase(Locale.ROOT);
        if (z.contains("safe")) return 0xC055FF55;
        if (z.contains("wild")) return 0xC0FFFF55;
        if (z.contains("chaos")) return 0xC0FF5555;
        if (z.contains("war")) return 0xC0B07CFF;
        return 0xC09CA3AF;
    }

    public static void draw(Painter g, MapOverlayView v) {
        if (v.world() == null) return;
        if (!forced)
            return; // the sample outlines are background data now; only the paint tool draws them (the atlas layers are
        // MapAtlasOverlay)
        long perfT = Perf.start();
        try {
            draw0(g, v);
        } finally {
            Perf.end(MapPerfKeys.OV_REGIONS, perfT);
        }
    }

    private static void draw0(Painter g, MapOverlayView v) {
        Built b = refresh(v);
        if (b == null) return;
        double[] r = MapIndexes.rect(v, 4);
        int[] tr = RegionTiles.tileRange(r[0], r[1], r[2], r[3]);
        forTiles(b.samples().tiles, tr, geom -> drawRuns(g, v, geom.runs));
        forTiles(b.painted().tiles, tr, geom -> drawRuns(g, v, geom.runs));
        forTiles(b.samples().tiles, tr, geom -> drawSegs(g, v, geom.segs));
        forTiles(b.painted().tiles, tr, geom -> drawSegs(g, v, geom.segs));
        forTiles(b.conflictTiles(), tr, geom -> drawConflicts(g, v, geom.conflicts, CONFLICT));
        forTiles(
                b.unalignedTiles(),
                tr,
                geom -> drawRuns(
                        g, v, geom.runs)); // one translucent fill per row run and one outline, like the painting
        forTiles(b.unalignedTiles(), tr, geom -> drawSegs(g, v, geom.segs));
        if (v.zoom() < LABEL_MIN_ZOOM || v.zoom() > LABEL_MAX_ZOOM) return;
        LAYOUT.clear();
        drawLabels(g, v, b.samples().labels);
        drawLabels(g, v, b.painted().labels);
    }

    /** Calls {@code each} for the cached tiles inside the tile range, walking whichever is smaller: the range or the cache. */
    private static void forTiles(Map<Long, RegionTiles.Geom> tiles, int[] tr, Consumer<RegionTiles.Geom> each) {
        if (tiles.isEmpty()) return;
        long span = (long) (tr[2] - tr[0] + 1) * (tr[3] - tr[1] + 1);
        if (span > tiles.size()) {
            for (Map.Entry<Long, RegionTiles.Geom> e : tiles.entrySet()) {
                int tx = (int) (e.getKey() >> 32), tz = (int) (long) e.getKey();
                if (tx >= tr[0] && tx <= tr[2] && tz >= tr[1] && tz <= tr[3]) each.accept(e.getValue());
            }
            return;
        }
        for (int tz = tr[1]; tz <= tr[3]; tz++) {
            for (int tx = tr[0]; tx <= tr[2]; tx++) {
                RegionTiles.Geom geom = tiles.get(RegionTiles.key(tx, tz));
                if (geom != null) each.accept(geom);
            }
        }
    }

    // ------------------------------------------------------------------ drawing

    private static void drawRuns(Painter g, MapOverlayView v, List<RegionTiles.Run> runs) {
        int l = v.left(), tp = v.top(), r = l + v.width(), b = tp + v.height();
        for (RegionTiles.Run run : runs) {
            int y0 = (int) Math.round(v.screenY(run.cz() * 16.0)),
                    y1 = (int) Math.round(v.screenY((run.cz() + 1) * 16.0));
            if (y1 < tp || y0 >= b) continue;
            int x0 = (int) Math.round(v.screenX(run.cx0() * 16.0)),
                    x1 = (int) Math.round(v.screenX((run.cx1() + 1) * 16.0));
            if (x1 < l || x0 >= r) continue;
            MapDraw.rect(
                    g, Math.max(x0, l), Math.max(y0, tp), Math.min(x1, r), Math.min(y1, b), MapTokens.data(run.argb()));
        }
    }

    private static void drawSegs(Painter g, MapOverlayView v, Map<Integer, List<RegionGrid.Seg>> byColour) {
        int t = v.zoom() >= 2 ? 2 : 1;
        int l = v.left(), tp = v.top(), r = l + v.width(), b = tp + v.height();
        for (Map.Entry<Integer, List<RegionGrid.Seg>> e : byColour.entrySet()) {
            int col = e.getKey();
            for (RegionGrid.Seg s : e.getValue()) {
                int x0 = (int) Math.round(v.screenX(s.x0())), x1 = (int) Math.round(v.screenX(s.x1()));
                int y0 = (int) Math.round(v.screenY(s.z0())), y1 = (int) Math.round(v.screenY(s.z1()));
                if (!v.overlaps(x0 - t, y0 - t, x1 + t, y1 + t)) continue;
                ColourToken tok = MapTokens.data(col);
                if (s.z0() == s.z1()) MapDraw.rect(g, Math.max(x0, l), y0, Math.min(x1, r), y0 + t, tok);
                else MapDraw.rect(g, x0, Math.max(y0, tp), x0 + t, Math.min(y1, b), tok);
            }
        }
    }

    /** Red dashed box (and diagonal hatching on chunks big enough) around each painted chunk the samples contradict. */
    private static void drawConflicts(Painter g, MapOverlayView v, List<Long> conflicts, int colour) {
        int drawn = 0;
        int l = v.left(), tp = v.top(), r = l + v.width(), b = tp + v.height();
        for (long c : conflicts) {
            int cx = RegionPaint.cx(c), cz = RegionPaint.cz(c);
            int x0 = (int) Math.round(v.screenX(cx * 16.0)), x1 = (int) Math.round(v.screenX((cx + 1) * 16.0));
            int y0 = (int) Math.round(v.screenY(cz * 16.0)), y1 = (int) Math.round(v.screenY((cz + 1) * 16.0));
            if (x1 < l || x0 >= r || y1 < tp || y0 >= b) continue;
            if (++drawn > MAX_HATCH) break;
            int size = x1 - x0;
            for (int d = 0; d < size; d += 4) { // dashes along the four sides, clipped to the viewport
                int dx = Math.min(x0 + d + 2, x1);
                dash(g, x0 + d, y0, dx, y0 + 1, l, tp, r, b, colour);
                dash(g, x0 + d, y1 - 1, dx, y1, l, tp, r, b, colour);
                int dy = Math.min(y0 + d + 2, y1);
                dash(g, x0, y0 + d, x0 + 1, dy, l, tp, r, b, colour);
                dash(g, x1 - 1, y0 + d, x1, dy, l, tp, r, b, colour);
            }
            if (size >= 10 && size <= 128) {
                int spacing = Math.max(6, size / 6);
                for (int d = spacing; d < 2 * size; d += spacing) { // diagonals running up to the right
                    for (int tt = Math.max(0, d - size); tt <= Math.min(d, size) - 1; tt += 3) {
                        int px = x0 + tt, py = y0 + d - tt - 1;
                        dash(g, px, py, px + 2, py + 2, l, tp, r, b, colour);
                    }
                }
            }
        }
    }

    private static void dash(Painter g, int x0, int y0, int x1, int y1, int l, int tp, int r, int b, int colour) {
        x0 = Math.max(x0, l);
        y0 = Math.max(y0, tp);
        x1 = Math.min(x1, r);
        y1 = Math.min(y1, b);
        if (x1 > x0 && y1 > y0) MapDraw.rect(g, x0, y0, x1, y1, MapTokens.data(colour));
    }

    private static void drawLabels(Painter g, MapOverlayView v, List<Label> labels) {
        for (Label lb : labels) {
            int sx = (int) Math.round(v.screenX(lb.x())), sy = (int) Math.round(v.screenY(lb.z()));
            int w = MapDraw.width(g, lb.text());
            if (!v.overlaps(sx - w / 2, sy - 4, sx + w / 2, sy + 5)) continue;
            if (!LAYOUT.place(sx - w / 2, sy - 4, sx + (w + 1) / 2, sy + 5)) continue;
            MapDraw.text(g, lb.text(), sx - w / 2, sy - 4, MapTokens.data(lb.colour()), true);
        }
    }

    // ------------------------------------------------------------------ cache

    private static Integer[] band(String layer) {
        Integer b = MapLayers.bandNumber(layer);
        return b == null ? new Integer[] {null, null} : new Integer[] {MapLayers.bandMinY(b), MapLayers.bandMaxY(b)};
    }

    /**
     * The cached geometry for the view's world and layer, or null before the first build. A build runs on a background thread
     * (never on the render thread) when the world / layer changed, the painted data changed, or the samples changed and the
     * cache is older than {@value #REBUILD_MS} ms; until it lands the previous geometry keeps drawing.
     */
    private static Built refresh(MapOverlayView v) {
        String world = v.world(), layer = v.layer();
        RegionGrid grid = RegionGrids.get(world);
        boolean dev = forcedDev;
        RegionPaint paint = dev ? RegionDevStore.get(world).paint() : RegionPaintStore.get(world);
        Built b = built;
        String vk = viewKey();
        boolean same = b != null
                && world.equals(b.world())
                && layer.equals(b.layer())
                && dev == b.dev()
                && vk.equals(b.view());
        int ver = dev
                ? RegionDevStore.get(world).version()
                : paint.version(); // the dev view's version also moves with its attributes
        boolean stale = !same
                || ver != b.paintVersion()
                || (!dev && grid.version() != b.gridVersion() && System.currentTimeMillis() - b.at() >= REBUILD_MS);
        if (stale && BUILDING.compareAndSet(false, true)) {
            int gv = grid.version(), pv = ver;
            POOL.execute(() -> {
                long perfT = Perf.start();
                try {
                    built = build(world, layer, dev, grid, paint, gv, pv, same ? b : null);
                } catch (RuntimeException err) {
                    Failures.boundary("MapRegionOverlay.refresh", err);
                    // the next frame tries again
                } finally {
                    Perf.end(MapPerfKeys.REGION_BUILD, perfT);
                    BUILDING.set(false);
                }
            });
        }
        return same ? b : null;
    }

    private static Built build(
            String world, String layer, boolean dev, RegionGrid grid, RegionPaint paint, int gv, int pv, Built prev) {
        Integer[] y = band(layer);
        // samples (kept as they are while only the painting changed)
        String vk = viewKey();
        boolean observed = showObserved, checking = check;
        String oa = onlyArea, os = onlySub;
        Map<Long, RegionGrid.Key> observedChunks = grid.chunkMap(y[0], y[1]);
        Map<Long, RegionGrid.Key> sampled =
                dev ? Map.of() : observedChunks; // the development view stands alone: no samples to disagree with
        Part samples;
        if (!observed) {
            samples = new Part(); // hidden: not drawn (they still decide the painted regions' conflicts)
        } else if (prev != null && prev.gridVersion() == gv && vk.equals(prev.view())) {
            samples = prev.samples();
        } else {
            Map<Long, RegionGrid.Key> shown = observedChunks;
            if (oa != null) {
                shown = new HashMap<>();
                for (Map.Entry<Long, RegionGrid.Key> en : observedChunks.entrySet())
                    if (RegionSelection.matches(
                            oa, os, en.getValue().area(), en.getValue().region()))
                        shown.put(en.getKey(), en.getValue());
            }
            samples = buildSamples(grid, y, shown, oa, os);
        }

        // painted chunks (the samples win; a disagreement is a conflict)
        Map<Long, RegionPaint.Entry> all = paint.effective(y[0]);
        RegionDev devView = dev ? RegionDevStore.get(world) : null;
        Map<Long, List<RegionPaint.Entry>> every =
                new HashMap<>(); // the dev view keeps overlapping sub-regions: every entry of a chunk draws
        if (dev) every.putAll(paint.effectiveAll(y[0]));
        else all.forEach((pos, e) -> every.put(pos, List.of(e)));
        Set<Long> conflicts = RegionMerge.conflicts(all, sampled);
        if (oa != null)
            conflicts.removeIf(pos -> !RegionSelection.matches(
                    oa, os, all.get(pos).area(), all.get(pos).subregion()));
        Map<Long, Integer> pcolours = new HashMap<>();
        Map<String, Set<Long>> groups = new HashMap<>();
        Map<String, String[]> names = new HashMap<>();
        every.forEach((pos, es) -> {
            if (sampled.containsKey(pos)) return;
            for (RegionPaint.Entry e : es) {
                if (!RegionSelection.matches(oa, os, e.area(), e.subregion())) continue; // "Selected only"
                String n = e.area() + "|" + e.subregion();
                groups.computeIfAbsent(n, k -> new HashSet<>()).add(pos);
                names.putIfAbsent(n, new String[] {e.area(), e.subregion()});
            }
        });
        Map<Integer, List<RegionGrid.Seg>> psegs = new HashMap<>();
        List<Label> plabels = new ArrayList<>();
        List<String> order = new ArrayList<>(groups.keySet());
        order.sort((p, q) -> Boolean.compare(
                isLandmark(devView, names.get(p)),
                isLandmark(devView, names.get(q)))); // landmarks last: they never take a chunk's fill
        for (String n : order) {
            Set<Long> chunks = groups.get(n);
            String[] nm = names.get(n);
            RegionAttr at = devView == null ? null : devView.attr(nm[0], nm[1]);
            boolean landmark = at != null && at.kind() == RegionAttr.Kind.LANDMARK;
            int fill = RegionColors.argb(nm[0], nm[1], PAINT_ALPHA), line = RegionColors.argb(nm[0], nm[1], 0xE0);
            if (at != null
                    && at.effectiveAlignment() != null
                    && !RegionGeneral.isGeneral(
                            nm[1])) { // a sub-region with an alignment draws in its colour (the general one stays grey)
                fill = (PAINT_ALPHA << 24) | at.effectiveAlignment().rgb;
                line = 0xE0000000 | at.effectiveAlignment().rgb;
            }
            if (landmark) line = LANDMARK_LINE;
            double sx = 0, sz = 0;
            Set<Long> sq = new HashSet<>();
            for (long c : chunks) {
                if (!landmark) pcolours.put(c, fill);
                sq.add(c);
                sx += RegionPaint.cx(c) * 16.0 + 8;
                sz += RegionPaint.cz(c) * 16.0 + 8;
            }
            List<RegionGrid.Seg> outline = RegionGrid.outlineOfSquares(sq, 16);
            psegs.computeIfAbsent(line, c -> new ArrayList<>())
                    .addAll(landmark ? RegionStyle.dashed(outline, 8, 6) : outline);
            String text = nm[1] != null && !nm[1].isBlank() ? nm[1] : nm[0];
            plabels.add(new Label(text, sx / chunks.size(), sz / chunks.size(), line | 0xFF000000, chunks.size()));
        }
        Part painted = new Part();
        painted.tiles = RegionTiles.bucket(runs(pcolours), psegs);
        plabels.sort((a, b) -> Integer.compare(b.weight(), a.weight()));
        painted.labels = plabels;
        Map<Long, RegionTiles.Geom> conflictTiles = new HashMap<>();
        for (long c : conflicts) RegionTiles.addConflict(conflictTiles, RegionPaint.cx(c), RegionPaint.cz(c), c);
        Map<Long, RegionTiles.Geom> unalignedTiles = Map.of();
        if (dev && checking) { // "Show missing": the chunks no aligned sub-region covers, as merged runs plus one
            // outline (a box per chunk froze the game)
            Set<Long> un = RegionCheck.unaligned(every, devView::attr, oa, os);
            Map<Long, Integer> ucol = new HashMap<>();
            for (long c : un) ucol.put(c, UNALIGNED_FILL);
            unalignedTiles = RegionTiles.bucket(runs(ucol), Map.of(UNALIGNED, RegionGrid.outlineOfSquares(un, 16)));
        }
        return new Built(
                world,
                layer,
                dev,
                vk,
                gv,
                pv,
                System.currentTimeMillis(),
                samples,
                painted,
                conflictTiles,
                conflicts,
                all.size(),
                unalignedTiles);
    }

    private static boolean isLandmark(RegionDev dev, String[] nm) {
        return dev != null && dev.attr(nm[0], nm[1]).kind() == RegionAttr.Kind.LANDMARK;
    }

    private static Part buildSamples(
            RegionGrid grid, Integer[] y, Map<Long, RegionGrid.Key> sampled, String oa, String os) {
        Map<Integer, List<RegionGrid.Seg>> segs = new HashMap<>();
        List<Label> labels = new ArrayList<>();
        for (RegionGrid.Key k : grid.keys()) {
            if (!RegionSelection.matches(oa, os, k.area(), k.region())) continue;
            List<RegionGrid.Seg> s = grid.outline(k, RegionGrid.OUTLINE_SHIFT, y[0], y[1]);
            if (s.isEmpty()) continue;
            segs.computeIfAbsent(zoneColour(k.zone()), c -> new ArrayList<>()).addAll(s);
            double[] c = grid.centroid(k, y[0], y[1]);
            if (c != null && !k.shortName().isEmpty())
                labels.add(
                        new Label(k.shortName(), c[0], c[1], (zoneColour(k.zone()) & 0xFFFFFF) | 0xFF000000, s.size()));
        }
        Map<Long, Integer> colours = new HashMap<>();
        Map<String, Integer> cache = new HashMap<>();
        sampled.forEach((pos, k) -> colours.put(
                pos,
                cache.computeIfAbsent(
                        k.area() + "|" + k.region(), n -> RegionColors.argb(k.area(), k.region(), SAMPLE_ALPHA))));
        Part samples = new Part();
        samples.tiles = RegionTiles.bucket(runs(colours), segs);
        labels.sort((a, b) -> Integer.compare(b.weight(), a.weight()));
        samples.labels = labels;
        return samples;
    }

    /** Joins chunks of one row and colour that sit side by side into runs. */
    static List<RegionTiles.Run> runs(Map<Long, Integer> chunks) {
        List<Long> pos = new ArrayList<>(chunks.keySet());
        pos.sort((a, b) -> {
            int c = Integer.compare(RegionPaint.cz(a), RegionPaint.cz(b));
            return c != 0 ? c : Integer.compare(RegionPaint.cx(a), RegionPaint.cx(b));
        });
        List<RegionTiles.Run> out = new ArrayList<>();
        int cz = 0, x0 = 0, x1 = 0, col = 0;
        boolean open = false;
        for (long p : pos) {
            int x = RegionPaint.cx(p), z = RegionPaint.cz(p), c = chunks.get(p);
            if (open && z == cz && x == x1 + 1 && c == col) {
                x1 = x;
                continue;
            }
            if (open) out.add(new RegionTiles.Run(cz, x0, x1, col));
            cz = z;
            x0 = x1 = x;
            col = c;
            open = true;
        }
        if (open) out.add(new RegionTiles.Run(cz, x0, x1, col));
        return out;
    }

    /** Number of painted chunks that apply on the last drawn layer (for the paint panel). */
    public static int paintedCount() {
        Built b = built;
        return b == null ? 0 : b.paintedChunks();
    }

    private MapRegionOverlay() {}
}
