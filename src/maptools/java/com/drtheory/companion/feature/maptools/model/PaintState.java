package com.drtheory.companion.feature.maptools.model;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.feature.map.region.RegionAttr;
import com.drtheory.companion.feature.map.region.RegionMerge;

/**
 * What the Paint regions tool remembers while the game runs: the mode, tool, brush, target and the selected name, plus the two
 * panel switches that are saved in the config. The view and the tool share the fields.
 */
public final class PaintState {

    public boolean on;
    String selArea, selSub;
    PaintTool tool = PaintTool.BRUSH;
    public int brush = 1;
    /** "This band only": edits apply to the viewed band alone. */
    public boolean bandOnly;
    /** Edits go to the development view instead of the painted regions. */
    public boolean devTarget;
    /** Erase toggle (right-click erases the selected name instead of painting), runtime only. */
    public boolean eraseOn;
    /** "Show missing": the list keeps only unplaced and unaligned names (runtime only). */
    boolean checkOn;
    /** "Review": the list is every placed name with its verdict (runtime only). */
    boolean reviewOn;
    /** The kind "+ New" adds. */
    RegionAttr.Kind newKind = RegionAttr.Kind.LANDMARK;

    private Boolean observed, selectedOnly;

    /** Whether the observed (DR region tab) regions are drawn in paint mode and the Dev view. Off by default: the dev view starts blank. */
    public boolean showObserved() {
        if (observed == null) observed = CompanionConfig.raw("map", "regions.paint.observed", false);
        return observed;
    }

    /** Whether only the selected region / sub-region / landmark is drawn. */
    public boolean selectedOnly() {
        if (selectedOnly == null) selectedOnly = CompanionConfig.raw("map", "regions.paint.selectedOnly", false);
        return selectedOnly;
    }

    public void setObserved(boolean on) {
        observed = on;
        CompanionConfig.setMapKey("regions.paint.observed", on);
    }

    public void setSelectedOnly(boolean on) {
        selectedOnly = on;
        CompanionConfig.setMapKey("regions.paint.selectedOnly", on);
    }

    /** The Dev view's two list modes exclude each other: {@code which} 0 = Show missing, 1 = Review. */
    public void toggleListMode(int which) {
        if (which == 0) {
            checkOn = !checkOn;
            if (checkOn) reviewOn = false;
        } else {
            reviewOn = !reviewOn;
            if (reviewOn) checkOn = false;
        }
    }

    /** The kind "+ New" adds, cycled Landmark, Sub-region, Region. */
    public void cycleNewKind() {
        newKind = newKind == RegionAttr.Kind.LANDMARK
                ? RegionAttr.Kind.SUB_REGION
                : newKind == RegionAttr.Kind.SUB_REGION ? RegionAttr.Kind.REGION : RegionAttr.Kind.LANDMARK;
    }

    /** Selects a name; a Pick tool falls back to the brush. */
    public void select(String area, String sub) {
        selArea = area;
        selSub = sub;
    }

    /** Selects what the map resolved under the cursor and switches to the brush; returns its label, or null when there is nothing to pick. */
    public String pickFrom(RegionMerge.Resolved r) {
        if (r.source() == RegionMerge.Source.NONE
                || r.area() == null
                || r.area().isBlank()) return null;
        selArea = r.area();
        selSub = r.subregion() == null || r.subregion().isBlank() ? null : r.subregion();
        tool = PaintTool.BRUSH;
        return r.label();
    }

    public static Integer[] band(String layer) {
        Integer b = MapLayers.bandNumber(layer);
        return b == null ? new Integer[] {null, null} : new Integer[] {MapLayers.bandMinY(b), MapLayers.bandMaxY(b)};
    }

    /** The Y of lookups: the viewed band's floor, or null on the surface. */
    public static Integer lookupY(String layer) {
        return band(layer)[0];
    }

    /** The band an edit applies to: the viewed band when "this band only" is on, else all heights (null, null). */
    public Integer[] editBand(String layer) {
        return bandOnly && MapLayers.isBand(layer) ? band(layer) : new Integer[] {null, null};
    }

    public boolean reviewOn() {
        return reviewOn;
    }

    public PaintTool tool() {
        return tool;
    }

    public void setTool(PaintTool v) {
        tool = v;
    }

    public String selArea() {
        return selArea;
    }

    public void setSelArea(String v) {
        selArea = v;
    }

    public String selSub() {
        return selSub;
    }

    public void setSelSub(String v) {
        selSub = v;
    }

    public RegionAttr.Kind newKind() {
        return newKind;
    }

    public boolean checkOn() {
        return checkOn;
    }
}
