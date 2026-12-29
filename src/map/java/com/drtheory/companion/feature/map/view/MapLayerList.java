package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.chests.api.ChestLayer;
import com.drtheory.companion.feature.map.obs.live.api.LiveLayer;
import com.drtheory.companion.feature.map.obs.ores.api.OreLayer;
import com.drtheory.companion.feature.map.obs.places.api.PlaceLayers;
import com.drtheory.companion.feature.map.obs.ponds.api.PondLayer;
import com.drtheory.companion.feature.map.obs.routes.api.RouteLayer;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLayer;
import com.drtheory.companion.feature.map.region.api.RegionLayer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * The map's layers in draw order (the {@link MapLayer} contract): the ones that sit in the map module's own order
 * between the atlas and marker overlays. Each feature adds its layers through its {@code api} entry point;
 * the list is sorted by {@link MapLayer.Slot} then {@link MapLayer#order()}, so the draw order does not depend on
 * the order they are added here.
 */
public final class MapLayerList {

    private static final List<MapLayer> ALL = sorted();

    private static List<MapLayer> sorted() {
        List<MapLayer> l = new ArrayList<>();
        l.add(RegionLayer.layer());
        l.add(PondLayer.layer());
        l.add(OreLayer.layer());
        l.add(RouteLayer.layer());
        l.addAll(PlaceLayers.layers());
        l.add(ChestLayer.layer());
        l.add(SpawnLayer.layer());
        l.add(LiveLayer.layer());
        l.sort(Comparator.comparing(MapLayer::slot).thenComparingInt(MapLayer::order));
        return List.copyOf(l);
    }

    static void drawBig(MapLayer.Slot slot, Painter g, MapOverlayView v, boolean live) {
        for (MapLayer l : ALL) if (l.slot() == slot) l.drawBig(g, v, live);
    }

    static void drawMini(MapLayer.Slot slot, Painter g, MapOverlayView v) {
        for (MapLayer l : ALL) if (l.slot() == slot) l.drawMini(g, v);
    }

    /** The routes, the panel under them and the points, last on the fullscreen map. */
    static void drawTop(Painter g, MapOverlayView v, boolean live, int vx, int vy, int vw, int mx, int my) {
        drawBig(MapLayer.Slot.ROUTES, g, v, live);
        if (live) for (MapLayer l : ALL) l.drawPanel(g, vx, vy, vw, mx, my, v.world());
        drawBig(MapLayer.Slot.POINTS, g, v, live);
    }

    // Input: the first layer that takes it wins (the order of the list).

    static boolean panelOver(double mx, double my) {
        for (MapLayer l : ALL) if (l.panelOver(mx, my)) return true;
        return false;
    }

    static boolean panelClick(double mx, double my, boolean left, MouseButtonEvent e) {
        for (MapLayer l : ALL) if (l.panelClick(mx, my, left, e)) return true;
        return false;
    }

    static boolean panelScrolled(double mx, double my, double dy) {
        for (MapLayer l : ALL) if (l.panelScrolled(mx, my, dy)) return true;
        return false;
    }

    static boolean panelKey(KeyEvent e, String world) {
        for (MapLayer l : ALL) if (l.panelKey(e, world)) return true;
        return false;
    }

    static boolean panelChar(CharacterEvent e) {
        for (MapLayer l : ALL) if (l.panelChar(e)) return true;
        return false;
    }

    static boolean panelTyping() {
        for (MapLayer l : ALL) if (l.panelTyping()) return true;
        return false;
    }

    static void panelClosed() {
        for (MapLayer l : ALL) l.panelClosed();
    }

    static MapLayer.Use press(MapOverlayView v, String world, double x, double y, boolean left, boolean right) {
        for (MapLayer l : ALL) {
            MapLayer.Use u = l.press(v, world, x, y, left, right);
            if (u != null) return u;
        }
        return null;
    }

    static MapLayer.Use clickHovered(Supplier<Screen> parent, String world, boolean left, boolean right) {
        for (MapLayer l : ALL) {
            MapLayer.Use u = l.clickHovered(parent, world, left, right);
            if (u != null) return u;
        }
        return null;
    }

    static void release(MapOverlayView v, String world, double x, double y) {
        for (MapLayer l : ALL) l.release(v, world, x, y);
    }

    /** Whether a layer is moving something with the dragged pointer. */
    static boolean dragging() {
        for (MapLayer l : ALL) if (l.dragging()) return true;
        return false;
    }

    static void dragged(MapOverlayView v, String world, double x, double y) {
        for (MapLayer l : ALL) if (l.dragging()) l.dragged(v, world, x, y);
    }

    static void panned(double dx, double dy) {
        for (MapLayer l : ALL) l.panned(dx, dy);
    }

    static boolean editing(String world) {
        for (MapLayer l : ALL) if (l.editing(world)) return true;
        return false;
    }

    static void stopEditing() {
        for (MapLayer l : ALL) l.stopEditing();
    }

    private MapLayerList() {}
}
