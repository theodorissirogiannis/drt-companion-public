package com.drtheory.companion.feature.map.obs.routes;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.map.MapSettings;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * The drawn routes as a map layer: the lines on the fullscreen map and (thin) on the minimap, the Routes panel under the
 * Waypoints panel, and the route editor's pointer handling.
 */
public final class RoutesLayer implements MapLayer {

    public static final MapLayer INSTANCE = new RoutesLayer();

    @Override
    public Slot slot() {
        return Slot.ROUTES;
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public void drawBig(Painter g, MapOverlayView v, boolean live) {
        String w = v.world();
        RouteDraw.draw(g, v, RouteStore.get(w), live ? MapRoutesPanel.editor().editing(w) : -1, false);
    }

    @Override
    public void drawMini(Painter g, MapOverlayView v) {
        String w = v.world();
        if (MapSettings.MAP_ROUTES_MINI.get() && w != null)
            RouteDraw.draw(g, v, RouteStore.get(w), -1, true); // drawn routes, thin, under the markers
    }

    @Override
    public void drawPanel(Painter g, int vx, int vy, int vw, int mx, int my, String world) {
        MapRoutesPanel.draw(g, vx, vy, vw, mx, my, world);
    }

    @Override
    public boolean panelOver(double mx, double my) {
        return MapRoutesPanel.over(mx, my);
    }

    @Override
    public boolean panelClick(double mx, double my, boolean left, MouseButtonEvent e) {
        return MapRoutesPanel.click(mx, my, left, e);
    }

    @Override
    public boolean panelScrolled(double mx, double my, double dy) {
        return MapRoutesPanel.scrolled(mx, my, dy);
    }

    @Override
    public boolean panelKey(KeyEvent e, String world) {
        return world != null && MapRoutesPanel.key(e, world, RouteStore.get(world));
    }

    @Override
    public boolean panelChar(CharacterEvent e) {
        return MapRoutesPanel.chr(e);
    }

    @Override
    public boolean panelTyping() {
        return MapRoutesPanel.typing();
    }

    @Override
    public void panelClosed() {
        MapRoutesPanel.clearAreas();
    }

    @Override
    public Use press(MapOverlayView v, String world, double x, double y, boolean left, boolean right) {
        RouteEditor ed = MapRoutesPanel.editor();
        if (world == null || ed.editing(world) < 0) return null;
        RouteEditor.Proj p = RouteEditor.proj(v);
        Routes routes = RouteStore.get(world);
        if (left) {
            RouteEditor.Press pr = ed.press(routes, world, p, x, y);
            if (pr == RouteEditor.Press.NONE) return null;
            return new Use(pr == RouteEditor.Press.POINT ? "route:point" : "route:pan", pr == RouteEditor.Press.EMPTY);
        }
        if (right && ed.remove(routes, world, p, x, y)) {
            RouteStore.changed(world);
            return new Use("route:remove", false);
        }
        return null;
    }

    @Override
    public void release(MapOverlayView v, String world, double x, double y) {
        if (MapRoutesPanel.editor().release(RouteStore.get(world), world, RouteEditor.proj(v), x, y))
            RouteStore.changed(world);
    }

    @Override
    public boolean dragging() {
        return MapRoutesPanel.editor().dragging();
    }

    @Override
    public void dragged(MapOverlayView v, String world, double x, double y) {
        MapRoutesPanel.editor().drag(RouteStore.get(world), world, RouteEditor.proj(v), x, y);
    }

    @Override
    public void panned(double dx, double dy) {
        MapRoutesPanel.editor().panned(dx, dy);
    }

    @Override
    public boolean editing(String world) {
        return MapRoutesPanel.editor().editing(world) >= 0;
    }

    @Override
    public void stopEditing() {
        MapRoutesPanel.editor().stop();
    }
}
