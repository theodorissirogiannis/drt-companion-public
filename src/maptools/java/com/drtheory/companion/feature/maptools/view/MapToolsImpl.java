package com.drtheory.companion.feature.maptools.view;

import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.feature.map.view.MapScreenTools;
import com.drtheory.companion.feature.map.view.MapToolsHook;
import com.drtheory.companion.feature.maptools.export.PackExport;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The maintainer tools as the map asks for them ({@link MapToolsHook.Tools}): the paint mode per screen, the menu row's buttons, the debug overlays. */
public final class MapToolsImpl implements MapToolsHook.Tools {

    @Override
    public MapScreenTools newScreen() {
        return new MapRegionPaint();
    }

    @Override
    public boolean paintEnabled() {
        return MapRegionPaint.enabled();
    }

    @Override
    public boolean showSources() {
        return MapTools.showSources();
    }

    @Override
    public boolean showObserved() {
        return MapRegionPaint.showObserved();
    }

    @Override
    public boolean selectedOnly() {
        return MapRegionPaint.selectedOnly();
    }

    @Override
    public boolean checkOn() {
        return MapRegionPaint.checkOn();
    }

    @Override
    public boolean reviewOn() {
        return MapRegionPaint.reviewOn();
    }

    @Override
    public boolean devTarget() {
        return MapRegionPaint.devTarget();
    }

    @Override
    public @Nullable String selectedArea() {
        return MapRegionPaint.selectedArea();
    }

    @Override
    public @Nullable String selectedSub() {
        return MapRegionPaint.selectedSub();
    }

    @Override
    public List<MapToolsHook.MenuButton> menuButtons() {
        if (!AdvancedMapSettings.MAP_TOOLS.on()) return List.of();
        return List.of(
                new MapToolsHook.MenuButton(
                        () -> {
                            var p = PackExport.export();
                            return p != null ? "Exporting " + p.done + "/" + p.total : "EXPORT";
                        },
                        () -> PackExport.export() != null,
                        MapTools::export),
                new MapToolsHook.MenuButton(() -> "RESCAN 5x5", () -> false, MapTools::rescan),
                new MapToolsHook.MenuButton(() -> "SOURCES", MapTools::showSources, MapTools::toggleShowSources));
    }

    @Override
    public int panelOffset(int top) {
        return PaintButtonLayout.panelOffset(top, MapRegionPaint.enabled());
    }
}
