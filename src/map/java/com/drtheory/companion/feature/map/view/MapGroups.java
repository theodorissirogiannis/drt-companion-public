package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.feature.map.IconGroups;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * The fullscreen map's zoom-based grouping ({@link IconGroups}) on the screen side: the per-kind caches of the groupings
 * (one per world, rebuilt only when the data version or the filter state moves, so a frame never builds groups), the
 * drawing of a group (the lead member's icon on a plate, an outline in the highest tier's colour, a dark count chip and a
 * "?" when a member is pending), the hover tooltip and the click that zooms in on a group until it splits.
 * The minimap never groups (its square shows a few dozen items at most).
 */
public final class MapGroups {

    /** Fullscreen only: the minimap is narrower than this. */
    private static final int MIN_WIDTH = 300;

    private static final ColourToken PLATE = MapTokens.PLATE_DARK, CHIP = MapTokens.GROUP_CHIP, TEXT = CoreTokens.WHITE;

    /** A group drawn this frame: its box on screen and what a click on it zooms to. */
    private record Hit(int x0, int y0, int x1, int y1, double x, double z, IntSupplier split) {
        boolean at(double mx, double my) {
            return mx >= x0 && mx < x1 && my >= y0 && my < y1;
        }
    }

    /** Where a click on a group goes: the view centre and the zoom (px per block) to reach. */
    record Target(double x, double z, double zoom) {}

    private static final List<Hit> HITS = new ArrayList<>();
    private static List<Component> hoverTip;
    private static double lastZoom = 1;

    /** One cached grouping per world: valid for the data version and filter state it was built for. */
    public static final class Cache<T> {
        private String world;
        private long version = Long.MIN_VALUE;
        private int filter;
        private Object atlas;
        private IconGroups<T> groups;

        /**
         * The grouping for the world, data version, filter state and the loaded atlas (a reload or the first load rebuilds it, so
         * the item to zone assignment is computed once per data version and atlas, not per frame).
         */
        public IconGroups<T> get(
                String world, long version, int filter, Supplier<List<T>> items, IconGroups.Spec<T> spec) {
            AtlasData atlasData = MapAtlasState.data();
            if (groups == null
                    || !world.equals(this.world)
                    || version != this.version
                    || filter != this.filter
                    || atlasData != atlas) {
                groups = new IconGroups<>(items.get(), atlasData == null ? spec : zoned(spec, world, atlasData));
                this.world = world;
                this.version = version;
                this.filter = filter;
                this.atlas = atlasData;
            }
            return groups;
        }
    }

    /** The spec with the atlas zone of each item as its region, so a group never spans two named regions (display grouping only). */
    private static <T> IconGroups.Spec<T> zoned(IconGroups.Spec<T> s, String world, AtlasData atlas) {
        return new IconGroups.Spec<>() {
            public String kind(T t) {
                return s.kind(t);
            }

            public String icon(T t) {
                return s.icon(t);
            }

            public String label(T t) {
                return s.label(t);
            }

            public double x(T t) {
                return s.x(t);
            }

            public double z(T t) {
                return s.z(t);
            }

            public int tier(T t) {
                return s.tier(t);
            }

            public boolean pending(T t) {
                return s.pending(t);
            }

            public String region(T t) {
                return atlas.zoneOf(world, s.x(t), s.z(t));
            }
        };
    }

    /** Called once a frame before the overlays draw. */
    static void beginFrame(MapOverlayView v) {
        HITS.clear();
        hoverTip = null;
        lastZoom = v.zoom();
    }

    /** The grouping level to draw at, or -1 when this view draws items one by one (the minimap, close zoom, the switch off). */
    public static int level(MapOverlayView v) {
        if (v.width() < MIN_WIDTH || !MapLayerToggles.on(MapLayerToggles.Layer.GROUP)) return -1;
        return IconGroups.levelFor(v.zoom());
    }

    /**
     * Draws one multi-member group at its centroid. {@code drawLead} paints the lead member's icon centred on the point it is
     * given; {@code unit} names the members in the tooltip ("spawn areas"). Returns whether the mouse is over it (the tooltip is then set).
     */
    public static <T> boolean draw(
            Painter g,
            MapOverlayView v,
            IconGroups<T> src,
            IconGroups.Group<T> grp,
            int size,
            Consumer<T> drawLead,
            String unit,
            boolean hoverOk) {
        return draw(g, v, src, grp, size, drawLead, unit, hoverOk, List::of);
    }

    /** As above; {@code extra} gives more tooltip lines (computed only while the group is hovered), e.g. the level ranges of spawn areas. */
    public static <T> boolean draw(
            Painter g,
            MapOverlayView v,
            IconGroups<T> src,
            IconGroups.Group<T> grp,
            int size,
            Consumer<T> drawLead,
            String unit,
            boolean hoverOk,
            Supplier<List<Component>> extra) {
        int sx = (int) Math.round(v.screenX(grp.x + 0.5)), sy = (int) Math.round(v.screenY(grp.z + 0.5));
        int half = size / 2 + 3;
        if (!v.overlaps(sx - half - 12, sy - half - 12, sx + half + 12, sy + half + 12)) return false;
        int rgb = Theme.tierGlow(Tier.of(grp.tier));
        // plate with a 2 px outline in the colour of the highest tier
        MapDraw.rect(g, sx - half, sy - half, sx + half, sy + half, MapTokens.data(0xFF000000 | rgb));
        MapDraw.rect(g, sx - half + 2, sy - half + 2, sx + half - 2, sy + half - 2, PLATE);
        if (grp.pending()) MapIcons.pendingPulse(g, sx, sy, size);
        drawLead.accept(grp.lead);
        if (grp.pending()) MapIcons.pendingBadge(g, sx, sy, size);
        String n = grp.count() > 999 ? "999+" : Integer.toString(grp.count());
        int nw = MapDraw.width(g, n), cw = nw + 5, ch = 10;
        int cx1 = sx + half + 3, cy1 = sy + half + 3, cx0 = cx1 - cw, cy0 = cy1 - ch;
        MapDraw.rect(g, cx0 + 1, cy0, cx1 - 1, cy1, CHIP); // rounded: the corners are left out
        MapDraw.rect(g, cx0, cy0 + 1, cx1, cy1 - 1, CHIP);
        MapDraw.text(g, n, cx0 + 3, cy0 + 1, TEXT, false);
        HITS.add(new Hit(sx - half, sy - half, sx + half, sy + half, grp.x, grp.z, () -> src.splitLevel(grp)));
        boolean over = hoverOk
                && v.mouseX() >= sx - half
                && v.mouseX() < sx + half
                && v.mouseY() >= sy - half
                && v.mouseY() < sy + half;
        if (over) hoverTip = tooltip(grp, unit, extra.get());
        return over;
    }

    private static <T> List<Component> tooltip(IconGroups.Group<T> grp, String unit, List<Component> extra) {
        int rgb = Theme.tierGlow(Tier.of(grp.tier));
        List<Component> l = new ArrayList<>();
        // a group holds only identical elements, so one name says what is in it
        String name =
                grp.breakdown(1).isEmpty() ? unit : grp.breakdown(1).get(0).getKey();
        l.add(Component.literal(name + " ×" + grp.count())
                .withStyle(s -> s.withColor(rgb).withBold(true)));
        if (grp.tier > 0) l.add(Component.literal("Tier " + grp.tier).withStyle(s -> s.withColor(0x9CA3AF)));
        l.addAll(extra);
        if (grp.pending())
            l.add(Component.literal(grp.pendingCount + " pending (?)").withStyle(s -> s.withColor(0xFFD34D)));
        String zone = AtlasData.zoneName(grp.region);
        if (!zone.isEmpty()) l.add(Component.literal("Sub-region: " + zone).withStyle(s -> s.withColor(0x9CA3AF)));
        l.add(Component.literal("x " + Math.round(grp.minX) + " to " + Math.round(grp.maxX) + ",  z "
                        + Math.round(grp.minZ) + " to " + Math.round(grp.maxZ) + "  (" + Math.round(grp.maxX - grp.minX)
                        + " × " + Math.round(grp.maxZ - grp.minZ) + " blocks)")
                .withStyle(s -> s.withColor(0x6B7280)));
        l.add(Component.literal("Click to zoom in").withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    /** Shows the hovered group's tooltip (after the overlays, so a single item's own tooltip is not overwritten by mistake: a group wins only when nothing else was hovered). */
    static void flush(Painter g, int mx, int my) {
        if (hoverTip != null) g.hoverTooltip(hoverTip, mx, my);
    }

    /** A left click on a drawn group: where to centre and how far to zoom in until it splits, or null when none is under the mouse. */
    static Target click(double mx, double my) {
        for (int i = HITS.size() - 1; i >= 0; i--) {
            Hit h = HITS.get(i);
            if (!h.at(mx, my)) continue;
            return new Target(
                    h.x(),
                    h.z(),
                    IconGroups.zoomToSplit(MapView.zooms(), lastZoom, h.split().getAsInt()));
        }
        return null;
    }

    private MapGroups() {}
}
