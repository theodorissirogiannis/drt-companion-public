package com.drtheory.companion.feature.map.obs.spawns;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.feature.map.GroupKinds;
import com.drtheory.companion.feature.map.IconGroups;
import com.drtheory.companion.feature.map.LabelLayout;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.MapTooltipLines;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.markers.LevelFilter;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.obs.EliteKinds;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLevels;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.feature.map.view.MapGroups;
import com.drtheory.companion.feature.map.view.MapIcons;
import com.drtheory.companion.feature.map.view.MapIndexes;
import com.drtheory.companion.feature.map.view.MapLayerToggles;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.feature.map.view.MapText;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.network.chat.Component;

/**
 * Observed spawns on a map (plan P7), through {@link MapOverlayView}:
 * <ul>
 * <li><b>Elites</b>: the observed spawn areas of elites that are not named elites ({@link EliteKinds}), drawn with the elite head and the
 *     glowing tier border; the webapp's "Elites" kind, filtered by {@link MarkerFilter#eliteOn} (kind switch, tier chips and the kind's own T1-T5).
 *     <b>Named elites</b> are markers.</li>
 * <li><b>Mob spawn areas</b> ({@link SpawnObserver}): the box of each area in its tier colour with the head of its mob type
 *     ({@link MapIcons#mobHead}: tier outline, glowing for an elite) and the peak number of mobs alive at once as a badge. The
 *     "Bandit 3" label shows only from {@value #LABEL_MIN_ZOOM} px per block and never over a head or label already drawn
 *     (areas with the most mobs claim their space first; hover always shows the details). Hover: name, types, levels,
 *     peak, seen, kills, estimated respawn time, last seen, distance. Shown on the surface and on bands that overlap the area's
 *     heights; hidden on the caves layer. Switch: "Spawn areas" in {@link MapLayerToggles}.</li>
 * <li>The spots where named elites were announced in chat are neither recorded nor drawn any more (the named-elite markers of the website stand
 *     for them).</li>
 * </ul>
 */
public final class MapSpawnOverlay implements MapLayer {

    public static final MapSpawnOverlay INSTANCE = new MapSpawnOverlay();

    @Override
    public Slot slot() {
        return Slot.SPAWNS;
    }

    @Override
    public int order() {
        return 0;
    }

    @Override
    public void drawBig(Painter g, MapOverlayView v, boolean live) {
        draw(g, v);
    }

    @Override
    public void drawMini(Painter g, MapOverlayView v) {
        draw(g, v, true, true);
    }

    private static final double BOX_MIN_ZOOM = 0.25, LABEL_MIN_ZOOM = 1.0;
    private static final int ICON = 16;
    /** The minimap is narrower than this: small heads, no labels. */
    private static final int COMPACT_BELOW = 300;
    /** Heads and labels already drawn this frame: later (less important) ones that would overlap are skipped. */
    private static final LabelLayout PLACED = new LabelLayout(1);

    private static final MapGroups.Cache<SpawnArea> GROUPS = new MapGroups.Cache<>();
    /** Spawn areas group only with identical ones: the same mob base name, tier and elite flag (different mobs can share a head, so the head is not the kind). */
    private static final IconGroups.Spec<SpawnArea> GROUP_SPEC = new IconGroups.Spec<>() {
        public String kind(SpawnArea a) {
            return GroupKinds.spawn(a.base(), a.tier(), a.elite());
        }

        public String icon(SpawnArea a) {
            return a.mainType() + "|" + a.elite();
        }

        public String label(SpawnArea a) {
            return a.base() + (a.elite() ? " (elite)" : "") + (a.tier() > 0 ? " T" + a.tier() : "");
        }

        public double x(SpawnArea a) {
            return a.centerX();
        }

        public double z(SpawnArea a) {
            return a.centerZ();
        }

        public int tier(SpawnArea a) {
            return a.tier();
        }

        public boolean pending(SpawnArea a) {
            return false;
        }
    };

    public static void draw(Painter g, MapOverlayView v) {
        draw(g, v, true, true);
    }

    /** {@code areas} / {@code elites}: whether the minimap wants the plain spawn areas / the elite ones (the {@link MapLayerToggles} switch of the areas still applies). */
    public static void draw(Painter g, MapOverlayView v, boolean areas, boolean elites) {
        long perfT = Perf.start();
        try {
            draw0(g, v, areas, elites);
        } finally {
            Perf.end(MapPerfKeys.OV_SPAWNS, perfT);
        }
    }

    private static void draw0(Painter g, MapOverlayView v, boolean areas, boolean elites) {
        boolean hoverOk = v.mouseInside() && !MapLayerToggles.over(v.mouseX(), v.mouseY());
        List<Component> tip = null;
        boolean plain = areas && MarkerFilter.groupOn(v.world(), MarkerGroup.MOBS);
        elites &= WorldOptions.allows(v.world(), MarkerGroup.ELITES)
                || WorldOptions.allows(v.world(), MarkerGroup.NAMED_ELITES);
        if ((plain || elites) && !onCaves(v) && !MapLayerToggles.pendingOnly())
            tip = drawAreas(g, v, hoverOk, plain, elites);
        if (tip != null) {
            long tipT = Perf.start();
            g.hoverTooltip(tip, v.mouseX(), v.mouseY());
            Perf.end(MapPerfKeys.TOOLTIP, tipT);
        }
    }

    /**
     * Whether an area is drawn: a plain mob area follows the Mobs kind and its tier switch ({@link MarkerFilter#mobOn}); an elite one is the webapp's "Elites" kind (the
     * observed spawn areas of elites that are not named elites) and follows {@link MarkerFilter#eliteOn}; the spawn areas of
     * named elites are not drawn (the named-elite points and markers stand for them).
     */
    static boolean shows(SpawnArea a, boolean plain, boolean elites) {
        return shows(a, plain, elites, false);
    }

    /**
     * As above; on a dungeon map ({@code dungeon}) the spawn areas of named elites (the dungeon's bosses) are drawn too, under the Named Elites kind
     * and its tier switches: a dungeon has no chat announcements and no website markers to stand for them.
     */
    static boolean shows(SpawnArea a, boolean plain, boolean elites, boolean dungeon) {
        return shows(null, a, plain, elites, dungeon);
    }

    /**
     * As above in a world: a plain mob area and a plain elite one must also pass their Level slider ({@link LevelFilter}; the dungeons and the
     * named elites have none).
     */
    static boolean shows(String world, SpawnArea a, boolean plain, boolean elites, boolean dungeon) {
        if (!a.elite()) return plain && MarkerFilter.mobOn(a.tier()) && levelOk(world, MarkerGroup.MOBS, a);
        if (dungeon && EliteKinds.isNamed(a, CompanionConfig.namedElites()))
            return elites && MarkerFilter.eliteOn(MarkerGroup.NAMED_ELITES, a.tier());
        return elites
                && EliteKinds.isPlainElite(a, CompanionConfig.namedElites())
                && MarkerFilter.eliteOn(MarkerGroup.ELITES, a.tier())
                && levelOk(world, MarkerGroup.ELITES, a);
    }

    /** The level lines of a group's hover: its areas' ranges merged per tier (a group holds one tier of one mob, but a member can also have a spawner of another). */
    private static List<Component> groupLevels(String world, IconGroups.Group<SpawnArea> grp) {
        if (!SpawnLevels.appliesTo(world)) return List.of();
        List<List<SpawnLevels.Tiered>> all = new ArrayList<>();
        for (SpawnArea a : grp.members) all.add(SpawnLevels.bundled().ofArea(world, a));
        List<SpawnLevels.Tiered> m = SpawnLevels.merge(all);
        List<Component> l = new ArrayList<>();
        for (SpawnLevels.Tiered t : m)
            l.add(Component.literal(m.size() == 1 ? t.range().label() : t.label())
                    .withStyle(s -> s.withColor(Theme.tierText(Tier.of(t.tier())))));
        return l;
    }

    private static boolean levelOk(String world, MarkerGroup g, SpawnArea a) {
        return !LevelFilter.narrowed(g)
                || LevelFilter.accepts(world, g, SpawnLevels.bundled().ofArea(world, a));
    }

    private static List<Component> drawAreas(
            Painter g, MapOverlayView v, boolean hoverOk, boolean plain, boolean elites) {
        boolean compact = v.width() < COMPACT_BELOW;
        boolean boxes = v.zoom() >= BOX_MIN_ZOOM && !compact, labels = v.zoom() >= LABEL_MIN_ZOOM && !compact;
        int size = compact ? 9 : 12;
        long now = System.currentTimeMillis();
        PLACED.clear();
        List<SpawnArea> order = new ArrayList<>();
        // Only areas that can reach the view are sorted and drawn: the index hands back the visible buckets (view
        // bounds plus a margin for the head and its label).
        boolean dungeon = MapWorld.isDungeon(v.world());
        double[] r = MapIndexes.rect(v, 40);
        int level = MapGroups.level(v);
        if (level >= 0) { // zoomed out on the fullscreen map: a group of close areas is one head with a count, a lone
            // area is drawn as ever
            int filter = Objects.hash(
                    v.layer(), plain, elites, CompanionConfig.namedElites().size(), MarkerFilter.version(), dungeon);
            IconGroups<SpawnArea> groups = GROUPS.get(
                    v.world(),
                    SpawnObserver.version(v.world()),
                    filter,
                    () -> {
                        List<SpawnArea> l = new ArrayList<>();
                        for (SpawnArea a : SpawnObserver.areas(v.world()))
                            if (a.visibleOn(v.world(), v.layer())
                                    && shows(v.world(), a, plain, elites, MapWorld.isDungeon(v.world()))) l.add(a);
                        return l;
                    },
                    GROUP_SPEC);
            long gnow = System.currentTimeMillis();
            for (IconGroups.Group<SpawnArea> grp : groups.visible(level, r[0] - 1, r[1] - 1, r[2], r[3])) {
                if (grp.count() == 1) {
                    order.add(grp.members.get(0));
                    continue;
                }
                int gs = size + 2;
                int gx = (int) Math.round(v.screenX(grp.x + 0.5)),
                        gy = (int) Math.round(v.screenY(grp.z + 0.5)),
                        gh = gs / 2 + 6;
                PLACED.add(gx - gh, gy - gh, gx + gh, gy + gh);
                MapGroups.draw(
                        g,
                        v,
                        groups,
                        grp,
                        gs,
                        a -> MapIcons.mobHead(g, a.mainType(), a.tier(), a.elite(), gx, gy, gs, gnow),
                        "spawn areas",
                        hoverOk,
                        () -> groupLevels(v.world(), grp));
            }
        } else {
            MapIndexes.areas(v.world()).query(r[0] - 1, r[1] - 1, r[2], r[3], a -> {
                if (a.visibleOn(v.world(), v.layer()) && shows(v.world(), a, plain, elites, dungeon)) order.add(a);
            });
        }
        if (order.isEmpty()) return null;
        order.sort((p, q) ->
                Integer.compare(p.id(), q.id())); // the set's order first, so ties below keep the old draw order
        order.sort((p, q) ->
                p.elite() != q.elite() ? (p.elite() ? -1 : 1) : Integer.compare(q.peakAlive(), p.peakAlive()));
        SpawnArea hover = null;
        double hoverSize = Double.MAX_VALUE;
        for (SpawnArea a : order) {
            int x0 = (int) Math.round(v.screenX(a.minX())),
                    x1 = Math.max((int) Math.round(v.screenX(a.maxX() + 1)), x0 + 5);
            int y0 = (int) Math.round(v.screenY(a.minZ())),
                    y1 = Math.max((int) Math.round(v.screenY(a.maxZ() + 1)), y0 + 5);
            int cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
            // The overlap decisions use the unrounded centre: rounding each head on its own made two close heads touch
            // and part again
            // as you moved a fraction of a pixel, so one of them flashed. Unrounded, their gap only depends on the
            // world and the zoom.
            double ux0 = v.screenX(a.minX()), uy0 = v.screenY(a.minZ());
            double ucx = (ux0 + Math.max(v.screenX(a.maxX() + 1), ux0 + 5)) / 2,
                    ucy = (uy0 + Math.max(v.screenY(a.maxZ() + 1), uy0 + 5)) / 2;
            int s = a.elite() ? MapIcons.eliteSize(size) : size, half = MapIcons.halfExtent(s, a.elite());
            boolean boxOn = boxes && v.overlaps(x0, y0, x1, y1);
            boolean iconInView = v.overlaps(cx - half, cy - half, cx + half, cy + half);
            if (!boxOn && !iconInView) continue;
            int rgb = 0xFF000000 | Theme.tierText(Tier.of(a.tier()));
            if (boxOn) {
                MapDraw.rect(g, x0, y0, x1, y1, MapTokens.data((rgb & 0xFFFFFF) | 0x1C000000));
                MapDraw.frame(
                        g, x0, y0, x1, y1, MapTokens.data((rgb & 0xFFFFFF) | (a.elite() ? 0xCC000000 : 0x88000000)));
            }
            boolean mouseOnIcon = hoverOk && Math.abs(v.mouseX() - cx) <= half && Math.abs(v.mouseY() - cy) <= half;
            boolean iconOn = iconInView
                    && (mouseOnIcon
                            ? PLACED.add(ucx - half, ucy - half, ucx + half, ucy + half)
                            : PLACED.place(ucx - half, ucy - half, ucx + half, ucy + half));
            if (iconOn) {
                MapIcons.mobHead(g, a.mainType(), a.tier(), a.elite(), cx, cy, size, now);
                String n = Integer.toString(a.peakAlive());
                int nw = MapDraw.width(g, n);
                int bx = cx + s / 2 - nw + 2, by = cy + s / 2 - 5;
                MapDraw.rect(g, bx - 1, by - 1, bx + nw + 1, by + 8, MapTokens.PLATE_DARKER);
                MapDraw.text(g, n, bx, by, MapTokens.data(rgb), false);
                if (labels) {
                    String text = a.base() + " " + n;
                    int tw = MapDraw.width(g, text), lx = cx - tw / 2, ly = cy + half + 1;
                    double ulx = ucx - tw / 2.0, uly = ucy + half + 1;
                    if (PLACED.place(ulx - 1, uly - 1, ulx + tw + 1, uly + 9)) {
                        MapDraw.rect(g, lx - 1, ly - 1, lx + tw + 1, ly + 9, MapTokens.PLATE_STRONG);
                        MapDraw.text(g, text, lx, ly, MapTokens.data(rgb), false);
                    }
                }
            }
            if (hoverOk) {
                int mx = v.mouseX(), my = v.mouseY();
                boolean in = iconOn && mouseOnIcon || boxOn && mx >= x0 && mx < x1 && my >= y0 && my < y1;
                double rank = mouseOnIcon ? -1 : (double) (x1 - x0) * (y1 - y0);
                if (in && rank < hoverSize) {
                    hoverSize = rank;
                    hover = a;
                }
            }
        }
        return hover == null ? null : areaTooltip(hover, v.world());
    }

    private static List<Component> areaTooltip(SpawnArea a, String world) {
        int rgb = Theme.tierText(Tier.of(a.tier()));
        List<Component> l = new ArrayList<>();
        l.add(Component.literal(a.base() + (a.elite() ? " (elite)" : ""))
                .withStyle(s -> s.withColor(rgb).withBold(true)));
        StringBuilder sb = new StringBuilder("Spawn area");
        if (a.tier() > 0) sb.append("  ·  Tier ").append(a.tier());
        List<SpawnLevels.Tiered> lv =
                SpawnLevels.bundled().ofArea(world, a); // the spawner levels, widened by the levels seen here
        if (lv.size() == 1) sb.append("  ·  ").append(lv.get(0).range().label());
        l.add(Component.literal(sb.toString()));
        if (lv.size() > 1)
            for (SpawnLevels.Tiered t : lv)
                l.add(Component.literal(t.label()).withStyle(s -> s.withColor(Theme.tierText(Tier.of(t.tier())))));
        l.add(Component.literal(MapTooltipLines.mobsPresent(a)));
        l.add(Component.literal("Kills: " + a.kills()));
        long est = a.respawnEstimate();
        l.add(Component.literal("Respawn: "
                + (est < 0
                        ? "not measured yet"
                        : "~" + MapDraw.duration(est) + " (" + a.respawnMs().size() + " measured)")));
        String types = MapTooltipLines.mobTypes(a);
        if (types != null) l.add(Component.literal(types));
        int shown = 0;
        StringBuilder names = new StringBuilder();
        for (Map.Entry<String, Integer> e : a.names().entrySet()) {
            if (shown++ == 3) {
                names.append(", …");
                break;
            }
            names.append(names.length() > 0 ? ", " : "").append(e.getKey());
        }
        if (names.length() > 0) l.add(Component.literal("Seen as: " + names).withStyle(s -> s.withColor(0x9CA3AF)));
        l.add(Component.literal(MapText.distance(a.centerX(), a.centerZ()) + "  ·  " + Math.round(a.centerX()) + ", "
                        + Math.round(a.centerY()) + ", " + Math.round(a.centerZ()))
                .withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    /** The caves layer shows no spawns, except in Avalon City where every layer shows everything. */
    private static boolean onCaves(MapOverlayView v) {
        return MapLayers.CAVE.equals(v.layer()) && !MapLayers.showsEverywhere(v.world());
    }

    private MapSpawnOverlay() {}
}
