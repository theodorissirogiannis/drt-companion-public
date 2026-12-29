package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.obs.NoteWrap;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.feature.map.view.MapIcons;
import com.drtheory.companion.feature.map.view.MapLayerToggles;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.feature.map.view.MapText;
import com.drtheory.companion.feature.map.waypoints.api.Waypoints;
import com.drtheory.companion.platform.session.Session;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The points of interest of a dungeon map (the fullscreen map and the minimap, through {@link MapOverlayView}): the nether star
 * item on every layer. Shown while the "Points of interest" row of the MARKERS menu is on on the big map
 * (the minimap draws them whatever that row says, like its other own families). Hover: name, note, coordinates, distance. Left click sets a waypoint; right click is
 * handled by the map screen ({@link PoiEditor}: edit or delete). Small on the minimap.
 */
public final class MapPoiOverlay implements MapLayer {

    public static final MapLayer INSTANCE = new MapPoiOverlay();

    @Override
    public Slot slot() {
        return Slot.POINTS;
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public void drawBig(Painter g, MapOverlayView v, boolean live) {
        draw(g, v);
    }

    @Override
    public void drawMini(Painter g, MapOverlayView v) {
        if (WorldOptions.minimapAllows(v.world(), WorldOptions.MM_POIS)) draw(g, v);
    }

    @Override
    public Use clickHovered(Supplier<Screen> parent, String world, boolean left, boolean right) {
        if (hovered == null || !(left || right)) return null;
        if (left) click(true, world);
        else PoiEditor.open(parent.get(), world, hovered);
        return new Use("map:poi", false);
    }

    private static final int ICON = 16, ICON_MINI = 8, COMPACT_BELOW = 300, TIP_WIDTH = 200;
    private static Poi hovered;

    public static void draw(Painter g, MapOverlayView v) {
        boolean fullscreen = v.mouseX()
                > Integer.MIN_VALUE / 4; // the minimap has no pointer and must not clear the map screen's hover
        if (fullscreen) hovered = null;
        if (!Pois.allowed(v.world()) || !MarkerFilter.groupOn(v.world(), MarkerGroup.POIS)) return;
        List<Poi> all = Pois.list(v.world());
        if (all.isEmpty()) return;
        int size = v.width() < COMPACT_BELOW ? ICON_MINI : ICON, half = size / 2 + 2;
        boolean hoverOk = v.mouseInside() && !MapLayerToggles.over(v.mouseX(), v.mouseY());
        for (Poi p : all) {
            int sx = (int) Math.round(v.screenX(p.x() + 0.5)), sy = (int) Math.round(v.screenY(p.z() + 0.5));
            if (!v.overlaps(sx - half, sy - half, sx + half, sy + half)) continue;
            MapIcons.group(g, MarkerGroup.POIS, 0, sx, sy, size);
            if (fullscreen && hoverOk && Math.abs(v.mouseX() - sx) <= half && Math.abs(v.mouseY() - sy) <= half)
                hovered = p;
        }
        if (fullscreen && hovered != null)
            g.hoverTooltip(
                    tooltip(hovered, Math.max(80, Math.min(TIP_WIDTH, g.frameWidth() - 40)), s -> MapDraw.width(g, s)),
                    v.mouseX(),
                    v.mouseY());
    }

    /** The point under the mouse in the last drawn frame, or null. */
    static Poi hovered() {
        return hovered;
    }

    /** Left click on a point: a waypoint to it (again removes it). Returns whether the click was used. */
    static boolean click(boolean left, String world) {
        Poi p = hovered;
        if (p == null || !left) return false;
        WorldCatalog.Place place = new WorldCatalog.Place(
                p.name(), 0, p.x(), p.y(), p.z(), world); // tagged with the dungeon: it shows only there
        Waypoints.toggle(place);
        if (Waypoints.isActive(place))
            Session.chat("Waypoint set: §f" + p.name() + " §7(" + Waypoints.coords(place) + ")"
                    + (Settings.MODULE_WIKI.get() ? "" : " (turn the Wiki module on to see it)"));
        return true;
    }

    /** The hover text; the note wraps to {@code wrapPx} pixels (so a long note does not make one very wide line). */
    static List<Component> tooltip(Poi p, int wrapPx, ToIntFunction<String> width) {
        List<Component> l = new ArrayList<>();
        l.add(Component.literal(p.name()).withStyle(s -> s.withColor(0xFBBF24).withBold(true)));
        for (String line : NoteWrap.wrap(p.note(), wrapPx, width))
            l.add(Component.literal(line).withStyle(s -> s.withColor(0xE5E7EB)));
        l.add(Component.literal(
                p.x() + ", " + p.y() + ", " + p.z() + "  ·  " + MapText.distance(p.x() + 0.5, p.z() + 0.5)));
        l.add(Component.literal("Click: waypoint  ·  Right-click: edit").withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    private MapPoiOverlay() {}
}
