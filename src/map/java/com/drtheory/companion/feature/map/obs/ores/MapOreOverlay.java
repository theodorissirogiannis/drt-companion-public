package com.drtheory.companion.feature.map.obs.ores;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.MiniMapConfig;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.Ores;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.map.GroupKinds;
import com.drtheory.companion.feature.map.IconGroups;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.MapTooltipLines;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.ores.api.OreVein;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.feature.map.view.MapGroups;
import com.drtheory.companion.feature.map.view.MapIcons;
import com.drtheory.companion.feature.map.view.MapIndexes;
import com.drtheory.companion.feature.map.view.MapLayerToggles;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.feature.map.view.MapText;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.network.chat.Component;

/**
 * Ore veins on a map (the fullscreen map's marker pass and the minimap, through {@link MapOverlayView}, inside their scissor): the native block item of the vein's DR ore (with its tier glow) per vein of the viewed world, scaled by its block count (a lone block is small, a big vein is large; a
 * mined vein is greyed out). From {@value #CLUSTER_BELOW} px per block down, veins are grouped into one icon per 22 px
 * cell with a vein-count badge. Hover shows a tooltip: type, blocks, Y range, last seen, mined / back. Which veins
 * show: the "Ores" group and per-type switches of {@link MarkerFilter} (the Markers panel), and the layer rule of
 * {@link OreVein#visibleOn} (caves: all; a band: veins within its heights; surface: veins within 3 blocks of it, and all the others while the "Deep ores on the Surface layer" switch is on, as it is by default).
 */
public final class MapOreOverlay implements MapLayer {

    public static final MapLayer INSTANCE = new MapOreOverlay();

    @Override
    public Slot slot() {
        return Slot.AREAS;
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public void drawBig(Painter g, MapOverlayView v, boolean live) {
        draw(g, v);
    }

    @Override
    public void drawMini(Painter g, MapOverlayView v) {
        if (MapLayer.mini(v.world(), MiniMapConfig.Flag.ORES)) draw(g, v);
    }

    private static final ColourToken MINED_PLATE = MapTokens.ORE_MINED_PLATE, MINED_WASH = MapTokens.ORE_MINED_WASH;

    private static final double CLUSTER_BELOW = 0.5;
    private static final int ICON = 16, CELL_PX = 22;

    /** A group of veins drawn as one icon: at least one vein; {@code x}, {@code z} the mean centre. */
    private record Group(double x, double z, List<OreVein> veins) {}

    public static void draw(Painter g, MapOverlayView v) {
        long perfT = Perf.start();
        try {
            draw0(g, v);
        } finally {
            Perf.end(MapPerfKeys.OV_ORES, perfT);
        }
    }

    private static void draw0(Painter g, MapOverlayView v) {
        if (!MarkerFilter.groupOn(v.world(), MarkerGroup.ORES) || MapLayerToggles.pendingOnly()) return;
        String world = v.world(), layer = v.layer();
        boolean deep = MapLayerToggles.on(MapLayerToggles.Layer.DEEP_ORES);
        int vx = v.left(), vy = v.top(), vw = v.width(), vh = v.height(), mx = v.mouseX(), my = v.mouseY();
        boolean inMap = mx >= vx && mx < vx + vw && my >= vy && my < vy + vh;
        Group hover = null;
        List<Group> drawn = new ArrayList<>();
        int level = MapGroups.level(v);
        if (level >= 0) { // zoomed out on the fullscreen map: one icon per group of close veins of one ore (world-space
            // grid, stable while panning)
            int filter = Objects.hash(
                    layer,
                    deep,
                    Ores.TYPES.stream().map(MarkerFilter::acceptsOre).toList());
            IconGroups<OreVein> groups = CACHE.get(
                    world,
                    OreTracker.version(world),
                    filter,
                    () -> {
                        List<OreVein> l = new ArrayList<>();
                        for (OreVein vein : OreTracker.veins(world))
                            if (MarkerFilter.acceptsOre(vein.type()) && vein.visibleOn(world, layer, deep)) l.add(vein);
                        return l;
                    },
                    SPEC);
            double margin = 40 / Math.max(v.zoom(), 0.01);
            double[] rr = MapIndexes.rect(v, 40);
            for (IconGroups.Group<OreVein> grp :
                    groups.visible(level, rr[0] - margin, rr[1] - margin, rr[2] + margin, rr[3] + margin)) {
                if (grp.count() == 1)
                    drawn.add(new Group(
                            grp.members.get(0).centerX(), grp.members.get(0).centerZ(), grp.members));
                else
                    MapGroups.draw(
                            g,
                            v,
                            groups,
                            grp,
                            ICON,
                            ve -> MapIcons.ore(
                                    g,
                                    ve.type(),
                                    (int) Math.round(v.screenX(grp.x)),
                                    (int) Math.round(v.screenY(grp.z)),
                                    ICON),
                            "ore veins",
                            mx >= vx && mx < vx + vw && my >= vy && my < vy + vh && !MapLayerToggles.over(mx, my));
            }
        } else {
            List<OreVein> shown = new ArrayList<>();
            // Only veins that can reach the view: the view's world bounds plus a margin for the icon.
            double margin = Math.max(CELL_PX / Math.max(v.zoom(), 0.01), 24);
            double wl = v.worldX(vx) - margin, wr = v.worldX(vx + vw) + margin;
            double wt = Math.min(v.worldZ(vy), v.worldZ(vy + vh)) - margin,
                    wb = Math.max(v.worldZ(vy), v.worldZ(vy + vh)) + margin;
            MapIndexes.veins(world).query(wl - 1, wt - 1, wr, wb, vein -> {
                if (MarkerFilter.acceptsOre(vein.type()) && vein.visibleOn(world, layer, deep)) shown.add(vein);
            });
            shown.sort((p, q) ->
                    Integer.compare(p.id(), q.id())); // the list order of the set, so the draw order stays as it was
            if (shown.isEmpty()) return;
            drawn = groups(shown, v.zoom());
        }
        for (Group grp : drawn) {
            int sx = (int) Math.round(v.screenX(grp.x())), sy = (int) Math.round(v.screenY(grp.z()));
            OreVein lead = lead(grp);
            double s = grp.veins().size() > 1 ? 1.0 : scale(lead);
            int size = Math.max(6, (int) Math.round(ICON * s));
            if (sx + size < vx || sx - size > vx + vw || sy + size < vy || sy - size > vy + vh) continue;
            int ix = sx - size / 2, iy = sy - size / 2;
            boolean mined = allMined(grp);
            MapDraw.rect(g, ix - 1, iy - 1, ix + size + 1, iy + size + 1, mined ? MINED_PLATE : MapTokens.PLATE_DARKER);
            MapIcons.ore(g, lead.type(), ix + size / 2, iy + size / 2, size);
            if (mined) MapDraw.rect(g, ix, iy, ix + size, iy + size, MINED_WASH);
            if (grp.veins().size() > 1) {
                String n = Integer.toString(grp.veins().size());
                int nw = MapDraw.width(g, n);
                MapDraw.rect(g, ix + size - nw - 1, iy + size - 8, ix + size + 3, iy + size + 2, MapTokens.BADGE_BG);
                MapDraw.text(g, n, ix + size - nw + 1, iy + size - 7, CoreTokens.TEXT, false);
            }
            if (inMap && mx >= ix - 1 && mx < ix + size + 1 && my >= iy - 1 && my < iy + size + 1) hover = grp;
        }
        if (hover != null) {
            long tipT = Perf.start();
            g.hoverTooltip(tooltip(hover), mx, my);
            Perf.end(MapPerfKeys.TOOLTIP, tipT);
        }
    }

    /** Icon scale for one vein from its block count: 0.6 for a lone block, +0.15 per doubling, at most 1.3. */
    static double scale(OreVein v) {
        int n = Math.max(1, v.mined() ? 4 : v.count());
        return Math.min(1.3, 0.6 + 0.15 * (Math.log(n) / Math.log(2)));
    }

    private static final MapGroups.Cache<OreVein> CACHE = new MapGroups.Cache<>();
    private static final IconGroups.Spec<OreVein> SPEC = new IconGroups.Spec<>() {
        public String kind(OreVein ve) {
            return GroupKinds.ore(ve.type());
        }

        public String icon(OreVein ve) {
            return ve.type() + (ve.mined() ? "|mined" : "");
        }

        public String label(OreVein ve) {
            return Ores.label(ve.type()) + (Ores.tier(ve.type()) > 0 ? " T" + Ores.tier(ve.type()) : "");
        }

        public double x(OreVein ve) {
            return ve.centerX();
        }

        public double z(OreVein ve) {
            return ve.centerZ();
        }

        public int tier(OreVein ve) {
            return Ores.tier(ve.type());
        }

        public boolean pending(OreVein ve) {
            return false;
        }
    };

    private static boolean allMined(Group grp) {
        for (OreVein v : grp.veins()) if (!v.mined()) return false;
        return true;
    }

    /** The vein that names the group's icon: the biggest one. */
    private static OreVein lead(Group grp) {
        OreVein best = grp.veins().get(0);
        for (OreVein v : grp.veins()) if (v.count() > best.count()) best = v;
        return best;
    }

    private static List<Group> groups(List<OreVein> veins, double zoom) {
        List<Group> out = new ArrayList<>();
        if (zoom >= CLUSTER_BELOW) {
            for (OreVein v : veins) out.add(new Group(v.centerX(), v.centerZ(), List.of(v)));
            return out;
        }
        double cell = CELL_PX / zoom;
        Map<Long, List<OreVein>> cells = new LinkedHashMap<>();
        for (OreVein v : veins) {
            long cx = (long) Math.floor(v.centerX() / cell), cz = (long) Math.floor(v.centerZ() / cell);
            cells.computeIfAbsent(cx * 4_000_003L + cz, k -> new ArrayList<>()).add(v);
        }
        for (List<OreVein> l : cells.values()) {
            double sx = 0, sz = 0;
            for (OreVein v : l) {
                sx += v.centerX();
                sz += v.centerZ();
            }
            out.add(new Group(sx / l.size(), sz / l.size(), l));
        }
        return out;
    }

    private static List<Component> tooltip(Group grp) {
        List<Component> l = new ArrayList<>();
        if (grp.veins().size() > 1) {
            l.add(Component.literal(grp.veins().size() + " ore veins")
                    .withStyle(s -> s.withColor(0x9CA3AF).withBold(true)));
            Map<String, Integer> byType = new LinkedHashMap<>();
            for (OreVein v : grp.veins()) byType.merge(v.type(), 1, Integer::sum);
            byType.forEach((t, n) -> l.add(Component.literal(Ores.label(t) + " ×" + n)));
            l.add(Component.literal("Zoom in for the veins").withStyle(s -> s.withColor(0x6B7280)));
            return l;
        }
        OreVein v = grp.veins().get(0);
        l.add(Component.literal(
                        Ores.of(v.type()) != null
                                ? Ores.of(v.type()).name() + " vein"
                                : Ores.label(v.type()) + " ore vein")
                .withStyle(s -> s.withColor(
                                Ores.tier(v.type()) > 0 ? Theme.tierGlow(Tier.of(Ores.tier(v.type()))) : 0xFBBF24)
                        .withBold(true)));
        if (Ores.tier(v.type()) > 0)
            l.add(Component.literal(
                    "Tier " + Ores.tier(v.type()) + "  ·  " + Ores.of(v.type()).kind()));
        l.add(Component.literal(MapTooltipLines.mined(v.minedCount())));
        l.add(Component.literal(
                v.mined() ? "Not seen on last scan" : v.count() + " block" + (v.count() == 1 ? "" : "s")));
        int[] b = v.box();
        l.add(Component.literal(b[2] == b[3] ? "Y " + b[2] : "Y " + b[2] + " to " + b[3]));
        l.add(Component.literal((int) Math.floor(v.centerX()) + ", " + (int) Math.floor(v.centerY()) + ", "
                + (int) Math.floor(v.centerZ())));
        if (v.mined()) l.add(Component.literal("Gone since: " + MapText.ago(v.minedAt())));
        if (v.backAt() > 0) l.add(Component.literal("Seen again: " + MapText.ago(v.backAt())));
        if (v.nearSurface()) l.add(Component.literal("Near the surface").withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    private MapOreOverlay() {}
}
