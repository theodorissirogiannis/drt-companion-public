package com.drtheory.companion.feature.map.obs.chests;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.MiniMapConfig;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.GroupKinds;
import com.drtheory.companion.feature.map.IconGroups;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.markers.ChestKeyFilter;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.markers.MarkerMenu;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.api.Pending;
import com.drtheory.companion.feature.map.obs.chests.api.Chest;
import com.drtheory.companion.feature.map.obs.chests.api.ChestKeys;
import com.drtheory.companion.feature.map.view.MapGroups;
import com.drtheory.companion.feature.map.view.MapIcons;
import com.drtheory.companion.feature.map.view.MapIndexes;
import com.drtheory.companion.feature.map.view.MapLayerToggles;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.feature.map.view.MapText;
import com.drtheory.companion.feature.map.waypoints.api.Waypoints;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.chat.Component;

/**
 * DR loot chests on a map (the fullscreen map's marker pass and the minimap, through {@link MapOverlayView}, inside their
 * scissor): the webapp's chest picture with its type badge at the bottom right ({@link MapIcons#chest}) and the tier glow
 * when the tier is known. Which show: the Chests flyout of the Markers menu ({@link MarkerFilter#chestOn}: type x tier, and the "Pending chests" row); the
 * layer rule of {@link Chest#visibleOn}. Hover: type, tier, position, last seen, times opened, distance. Small on the minimap.
 */
public final class MapChestOverlay implements MapLayer {

    public static final MapChestOverlay INSTANCE = new MapChestOverlay();

    @Override
    public Slot slot() {
        return Slot.CHESTS;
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
        if (MapLayer.mini(v.world(), MiniMapConfig.Flag.CHESTS)) draw(g, v);
    }

    private static final int ICON = 18, ICON_MINI = 9, COMPACT_BELOW = 300;

    public static void draw(Painter g, MapOverlayView v) {
        long perfT = Perf.start();
        try {
            draw0(g, v);
        } finally {
            Perf.end(MapPerfKeys.OV_CHESTS, perfT);
        }
    }

    private static void draw0(Painter g, MapOverlayView v) {
        if (!MarkerFilter.groupOn(v.world(), MarkerGroup.CHESTS)) return;
        int size = v.width() < COMPACT_BELOW ? ICON_MINI : ICON, half = size / 2 + 4;
        boolean hoverOk = v.mouseInside() && !MapLayerToggles.over(v.mouseX(), v.mouseY());
        Chest hover = null;
        double[] r = MapIndexes.rect(v, half + 2);
        int level = MapGroups.level(v);
        if (level >= 0) { // zoomed out on the fullscreen map: one icon with a count per group of close chests
            hover = drawGrouped(g, v, level, size, half, hoverOk, r);
        } else {
            // Only the chests whose icon can touch the view: the index hands back the visible buckets, oldest first as
            // before.
            VISIBLE.clear();
            MapIndexes.chests(v.world()).query(r[0] - 1, r[1] - 1, r[2], r[3], VISIBLE::add);
            if (VISIBLE.isEmpty()) return;
            VISIBLE.sort(BY_AGE);
            boolean pendingOnly = MapLayerToggles.pendingOnly();
            for (Chest c : VISIBLE) {
                if (!shows(c, v, pendingOnly)) continue;
                Chest h = one(g, v, c, size, half, hoverOk);
                if (h != null) hover = h;
            }
        }
        hovered = hover;
        if (hover != null) {
            long tipT = Perf.start();
            g.hoverTooltip(tooltip(hover, v.world()), v.mouseX(), v.mouseY());
            Perf.end(MapPerfKeys.TOOLTIP, tipT);
        }
    }

    /** The filters a chest has to pass to be drawn (the Markers menu's type and tier switches, the layer, the pending switches). */
    private static boolean shows(Chest c, MapOverlayView v, boolean pendingOnly) {
        if (c.plain) return false; // an ordinary trial spawner: never drawn
        boolean pending = Pending.chest(c) != null;
        if (pendingOnly && !pending) return false;
        if (!c.visibleOn(v.world(), v.layer())) return false;
        if (ChestKeys.active().hasData(v.world())
                && ChestKeyFilter.narrowed()
                && !ChestKeyFilter.accepts(ChestKeys.active().find(v.world(), c.x, c.y, c.z)))
            return false; // the key ranges (also on the minimap)
        return pending ? MarkerFilter.pendingChestsOn() : MarkerFilter.chestOn(c.type, c.tier);
    }

    /** One chest as before; returns it when the mouse is over it. */
    private static Chest one(Painter g, MapOverlayView v, Chest c, int size, int half, boolean hoverOk) {
        int sx = (int) Math.round(v.screenX(c.x + 0.5)), sy = (int) Math.round(v.screenY(c.z + 0.5));
        if (!v.overlaps(sx - half, sy - half, sx + half, sy + half)) return null;
        MapIcons.chest(g, c, sx, sy, size);
        if (Pending.chest(c) != null) {
            MapIcons.pendingPulse(g, sx, sy, size);
            MapIcons.pendingBadge(g, sx, sy, size);
        }
        return hoverOk && Math.abs(v.mouseX() - sx) <= half && Math.abs(v.mouseY() - sy) <= half ? c : null;
    }

    private static final MapGroups.Cache<Chest> CACHE = new MapGroups.Cache<>();
    private static final IconGroups.Spec<Chest> SPEC = new IconGroups.Spec<>() {
        public String kind(Chest c) {
            return GroupKinds.chest(c.type, c.tier, Pending.chest(c) != null);
        }

        public String icon(Chest c) {
            return c.type;
        }

        public String label(Chest c) {
            return isMisc(c) ? "Miscellaneous chest" : typeLabel(c.type) + " chest" + (c.tier > 0 ? " T" + c.tier : "");
        }

        public double x(Chest c) {
            return c.x + 0.5;
        }

        public double z(Chest c) {
            return c.z + 0.5;
        }

        public int tier(Chest c) {
            return c.tier;
        }

        public boolean pending(Chest c) {
            return Pending.chest(c) != null;
        }
    };

    private static Chest drawGrouped(
            Painter g, MapOverlayView v, int level, int size, int half, boolean hoverOk, double[] r) {
        boolean pendingOnly = MapLayerToggles.pendingOnly();
        int filter = Objects.hash(v.layer(), pendingOnly, MarkerFilter.version());
        IconGroups<Chest> groups = CACHE.get(
                v.world(),
                ChestObserver.version(v.world()),
                filter,
                () -> {
                    List<Chest> l = new ArrayList<>();
                    for (Chest c : ChestObserver.chests(v.world())) if (shows(c, v, pendingOnly)) l.add(c);
                    return l;
                },
                SPEC);
        Chest hover = null;
        for (IconGroups.Group<Chest> grp : groups.visible(level, r[0] - 1, r[1] - 1, r[2], r[3])) {
            if (grp.count() == 1) {
                Chest h = one(g, v, grp.members.get(0), size, half, hoverOk);
                if (h != null) hover = h;
            } else {
                MapGroups.draw(
                        g,
                        v,
                        groups,
                        grp,
                        size,
                        c -> MapIcons.chest(
                                g,
                                c,
                                (int) Math.round(v.screenX(grp.x + 0.5)),
                                (int) Math.round(v.screenY(grp.z + 0.5)),
                                size),
                        "chests",
                        hoverOk);
            }
        }
        return hover;
    }

    /** The chest under the mouse in the last drawn frame (the fullscreen map's), for {@link #click}. */
    private static Chest hovered;

    /**
     * A left click on a pending chest sets a waypoint to it (the Wiki module's, as for markers); clicking it again removes it.
     * Returns whether the click was used. Typed chests are not clickable.
     */
    public static boolean click(double mx, double my) {
        Chest c = hovered;
        if (c == null || Pending.chest(c) == null) return false;
        WorldCatalog.Place p = new WorldCatalog.Place("Pending chest", c.tier, c.x, c.y, c.z);
        Waypoints.toggle(p);
        if (Waypoints.isActive(p)) {
            Session.chat("Waypoint set: §fPending chest §7(" + Waypoints.coords(p) + ")"
                    + (Settings.MODULE_WIKI.get() ? "" : " (turn the Wiki module on to see it)"));
        }
        return true;
    }

    private static final List<Chest> VISIBLE = new ArrayList<>();
    private static final Comparator<Chest> BY_AGE = (a, b) -> Long.compare(a.firstSeen, b.firstSeen);

    private static List<Component> tooltip(Chest c, String world) {
        boolean misc = isMisc(c);
        int rgb = misc ? MarkerMenu.CHEST_MISC_COLOUR : Theme.tierGlow(Tier.of(c.tier));
        List<Component> l = new ArrayList<>();
        boolean known = !"Unknown".equals(typeLabel(c.type));
        l.add(Component.literal(misc ? "Miscellaneous" : known ? typeLabel(c.type) + " chest" : "Loot chest")
                .withStyle(s -> s.withColor(rgb).withBold(true)));
        String why = Pending.chest(c);
        if (why != null) {
            l.add(Component.literal("Pending: " + why).withStyle(s -> s.withColor(0xFFD34D)));
            l.add(Component.literal("Click to set a waypoint").withStyle(s -> s.withColor(0x6B7280)));
        }
        if (c.ominous) l.add(Component.literal("Ominous").withStyle(s -> s.withColor(0xFFAA00)));
        if (!misc)
            l.add(Component.literal(c.tier > 0 ? "Tier " + c.tier : "Tier unknown")); // Miscellaneous has no tier
        if (c.block != null) l.add(Component.literal("Block: " + c.block).withStyle(s -> s.withColor(0x6B7280)));
        ChestKeys.Key key = ChestKeys.active().find(world, c.x, c.y, c.z);
        if (key != null) {
            l.add(Component.literal(ChestKeys.describe(key)).withStyle(s -> s.withColor(0xFBBF24)));
            String more = ChestKeys.describeMore(key);
            if (more != null) l.add(Component.literal(more).withStyle(s -> s.withColor(0x6B7280)));
        }
        l.add(Component.literal(c.x + ", " + c.y + ", " + c.z + "  ·  " + MapText.distance(c.x + 0.5, c.z + 0.5)));
        l.add(Component.literal(
                c.timesOpened == 0
                        ? "Not opened yet"
                        : "Opened " + c.timesOpened + " time" + (c.timesOpened == 1 ? "" : "s") + ", last "
                                + MapText.ago(c.lastOpened)));
        return l;
    }

    private static boolean isMisc(Chest c) {
        return ChestSet.MISC.equals(c.type);
    }

    /** "food" to "Food", "normal" to "Normal", "elite" to "Elite"; anything else is "Unknown". */
    static String typeLabel(String type) {
        return type == null || type.isEmpty() || "unknown".equals(type)
                ? "Unknown"
                : Character.toUpperCase(type.charAt(0)) + type.substring(1);
    }

    private MapChestOverlay() {}
}
