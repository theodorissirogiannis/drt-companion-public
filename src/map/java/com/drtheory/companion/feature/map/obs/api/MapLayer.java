package com.drtheory.companion.feature.map.obs.api;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.MiniMapConfig;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * One observation category's part of the map: what it draws on the fullscreen map and the minimap, and the input it
 * handles. The map view holds the ordered list ({@code MapLayers}) and calls every layer; a layer's code and state stay
 * inside its feature. Every method but {@link #slot()} has a no-op default, so a layer implements only what it does.
 * <p>
 * Draw order: layers are grouped by {@link Slot} (the view draws a slot at a fixed place between its own overlays) and,
 * inside a slot, by {@link #order()}.
 */
public interface MapLayer {

    /**
     * Where a layer draws, in draw order. Big map: {@code AREAS} right after the region outlines, {@code ENTITIES} after
     * the markers and the perf line, {@code LABELS} after the menu row, {@code ROUTES} then {@code POINTS} last (with
     * the routes panel between them), {@code CHESTS} then {@code SPAWNS} between the areas and the markers. Minimap:
     * {@code AREAS}, {@code CHESTS} and {@code POINTS} in that order, {@code ROUTES} before {@code SPAWNS}, {@code ENTITIES}
     * after the markers, {@code LABELS} last.
     */
    enum Slot {
        AREAS,
        CHESTS,
        SPAWNS,
        ROUTES,
        POINTS,
        ENTITIES,
        LABELS
    }

    /** What a layer did with a pointer press on the map: the tag for the click log, and whether the map now pans. */
    record Use(String tag, boolean pan) {}

    Slot slot();

    /** The order inside the slot, lowest first. */
    int order();

    /**
     * Draws on the fullscreen map. {@code live} is false for the faded map shown under a popup (nothing is being
     * edited there).
     */
    default void drawBig(Painter g, MapOverlayView v, boolean live) {}

    /** Draws on the minimap; the layer checks its own minimap switch and the world's table. */
    default void drawMini(Painter g, MapOverlayView v) {}

    /** The layer's side panel, drawn after the {@link Slot#ROUTES} layers on the live fullscreen map. */
    default void drawPanel(Painter g, int vx, int vy, int vw, int mx, int my, String world) {}

    // The side panel's input.

    default boolean panelOver(double mx, double my) {
        return false;
    }

    default boolean panelClick(double mx, double my, boolean left, MouseButtonEvent e) {
        return false;
    }

    default boolean panelScrolled(double mx, double my, double dy) {
        return false;
    }

    default boolean panelKey(KeyEvent e, String world) {
        return false;
    }

    default boolean panelChar(CharacterEvent e) {
        return false;
    }

    /** Whether a text box of the panel has the keyboard. */
    default boolean panelTyping() {
        return false;
    }

    /** The map screen closed: forget the panel's screen areas. */
    default void panelClosed() {}

    // The pointer on the map itself.

    /** A press while the layer edits the map (a route being edited); null when the layer does not take it. */
    default Use press(MapOverlayView v, String world, double x, double y, boolean left, boolean right) {
        return null;
    }

    /** A click on what the pointer hovers (a point of interest); null when the layer has nothing under it. */
    default Use clickHovered(Supplier<Screen> parent, String world, boolean left, boolean right) {
        return null;
    }

    /** The left button went up. */
    default void release(MapOverlayView v, String world, double x, double y) {}

    /** Whether the layer is moving something with the dragged pointer. */
    default boolean dragging() {
        return false;
    }

    default void dragged(MapOverlayView v, String world, double x, double y) {}

    /** The map was panned by the drag. */
    default void panned(double dx, double dy) {}

    /** Whether the layer is in an edit mode that Escape ends first. */
    default boolean editing(String world) {
        return false;
    }

    default void stopEditing() {}

    /** The minimap family {@code f} is on and this world's table has it (the condition of the minimap overlays). */
    static boolean mini(String world, MiniMapConfig.Flag f) {
        return MiniMapConfig.on(f) && WorldOptions.minimapAllows(world, f.id);
    }
}
