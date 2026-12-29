package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.waypoints.api.WaypointsPanel;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The map's extension point for the maintainer map tools (the {@code maptools} module, which requires this one). The module installs
 * a {@link Tools} once at registration; until then, and in a jar without the module, every answer is "no tools": no paint mode, no
 * extra buttons, no tool overlays. The map reads the tools only through this class and {@link MapScreenTools}.
 */
public final class MapToolsHook {

    /** A button of the menu row's tools group: the label (it may change, such as an export's progress), whether it shows as on, and its action. */
    public record MenuButton(Supplier<String> label, BooleanSupplier active, Runnable action) {}

    /** The module's side: the answers the map reads while it draws. */
    public interface Tools {
        /** A screen's tools. */
        MapScreenTools newScreen();

        /** Whether the paint tool is allowed (its setting): off hides its button and the Dev view of the regions. */
        boolean paintEnabled();

        /** Whether the tile-source debug overlay (and its legend) is on. */
        boolean showSources();

        boolean showObserved();

        boolean selectedOnly();

        boolean checkOn();

        boolean reviewOn();

        boolean devTarget();

        @Nullable
        String selectedArea();

        @Nullable
        String selectedSub();

        /** The tools' buttons in the menu row (empty while the setting is off). */
        List<MenuButton> menuButtons();

        /** The top of the waypoints panel, pushed below the paint button while it is shown. */
        int panelOffset(int top);
    }

    private static volatile @Nullable Tools tools;

    private MapToolsHook() {}

    /** Installs the tools (the {@code maptools} module); {@code null} removes them (tests). */
    public static void install(@Nullable Tools t) {
        tools = t;
    }

    /** Whether the maptools module is installed. */
    public static boolean installed() {
        return tools != null;
    }

    public static MapScreenTools newScreen() {
        Tools t = tools;
        return t == null ? MapScreenTools.NONE : t.newScreen();
    }

    /** Whether the paint tool is allowed (the Dev view of the regions needs it). */
    public static boolean paintEnabled() {
        Tools t = tools;
        return t != null && t.paintEnabled();
    }

    public static boolean showSources() {
        Tools t = tools;
        return t != null && t.showSources();
    }

    static boolean showObserved() {
        Tools t = tools;
        return t != null && t.showObserved();
    }

    static boolean selectedOnly() {
        Tools t = tools;
        return t != null && t.selectedOnly();
    }

    static boolean checkOn() {
        Tools t = tools;
        return t != null && t.checkOn();
    }

    static boolean reviewOn() {
        Tools t = tools;
        return t != null && t.reviewOn();
    }

    static boolean devTarget() {
        Tools t = tools;
        return t != null && t.devTarget();
    }

    static @Nullable String selectedArea() {
        Tools t = tools;
        return t == null ? null : t.selectedArea();
    }

    static @Nullable String selectedSub() {
        Tools t = tools;
        return t == null ? null : t.selectedSub();
    }

    public static List<MenuButton> menuButtons() {
        Tools t = tools;
        return t == null ? List.of() : t.menuButtons();
    }

    /** The top of the waypoints panel below the map's top edge: {@code top} without tools, below the paint button with them. */
    public static int panelOffset(int top) {
        Tools t = tools;
        return t == null ? top : t.panelOffset(top);
    }

    /** The waypoints panel's width and its margin at the map's right edge (the paint button lines up with it). */
    public static int waypointsWidth() {
        return WaypointsPanel.WIDTH;
    }

    public static int waypointsMargin() {
        return WaypointsPanel.MARGIN;
    }

    /** The top of the waypoints panel before the paint button pushes it down (it clears the zoom readout, and the sources legend line). */
    public static int waypointsTop() {
        return showSources() ? 30 : 18;
    }
}
