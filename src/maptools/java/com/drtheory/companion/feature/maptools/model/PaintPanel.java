package com.drtheory.companion.feature.maptools.model;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.region.RegionCheck;
import com.drtheory.companion.feature.map.region.RegionDev;
import com.drtheory.companion.feature.map.region.RegionGeneral;
import com.drtheory.companion.feature.map.region.RegionGrid;
import com.drtheory.companion.feature.map.region.RegionNames;
import com.drtheory.companion.feature.map.region.RegionPaint;
import com.drtheory.companion.feature.map.region.RegionRenames;
import com.drtheory.companion.feature.map.region.RegionReview;
import com.drtheory.companion.feature.map.region.api.RegionRanges;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Paint regions panel: its name list and the data behind it (rows, missing flags, review items), its scroll state and the
 * y of each control in the last drawn frame, which the hit test reads. The view writes the geometry while drawing; fields are
 * public because the view and the paint tool share them.
 */
public final class PaintPanel {

    public static final int PW = 158, ROW = 11, BTN = 14;

    /** The control a click on the panel landed on, with an index where the control has several parts. */
    public enum Zone {
        NONE,
        TOOL,
        BRUSH,
        UNDO,
        BAND,
        TOGGLE,
        NEW,
        TARGET,
        CHECK,
        REVIEW,
        DEV_ROW,
        ATTR,
        LAYER,
        ALIGN,
        RANGE,
        LIST
    }

    public record Hit(Zone zone, int index) {}

    // geometry of the last drawn frame (hit tests)
    int scroll;
    /** The whole panel's scroll offset (px), its content height and the list's visible rows. */
    int panScroll, contentH, listVis = 1;

    public int panX,
            panY,
            panH,
            filterY,
            toolY,
            brushY,
            undoY,
            bandY,
            listY,
            listH,
            targetY,
            devY,
            rangeY,
            rangeN,
            attrY,
            alignY,
            toggleY,
            newY,
            checkY,
            reviewY = -1,
            layerY = -1;
    int unplacedN, unalignedN;
    List<RegionNames.Row> rows = List.of();
    String rowsWorld;
    long rowsAt;
    boolean rowsDev;
    Map<String, RegionCheck.Flag> flags = Map.of();
    List<RegionReview.Item> reviewItems = List.of();
    Map<String, RegionReview.Item> reviewByKey = Map.of();
    public List<RegionRanges.Tier> rangeTiers = List.of();
    public List<RegionNames.Row> shown = List.of();

    public boolean contains(double mx, double my) {
        return mx >= panX && mx < panX + PW && my >= panY && my < panY + panH;
    }

    private static boolean in(double my, int y, int h) {
        return my >= y && my < y + h;
    }

    private int third(double mx) {
        return (int) ((mx - panX - 4) / ((PW - 8) / 3.0));
    }

    private int half(double mx) {
        return mx < panX + PW / 2 ? 0 : 1;
    }

    /** Which control a click at (mx, my) hits; the order of the checks is the order of the controls' priority. */
    public Hit hit(double mx, double my, boolean devTarget, boolean reviewOn) {
        if (in(my, toolY, BTN)) return new Hit(Zone.TOOL, third(mx));
        if (in(my, brushY, BTN)) {
            int x = (int) mx - (panX + 4 + 40);
            return new Hit(Zone.BRUSH, x >= 0 ? x / 20 : -1);
        }
        if (in(my, undoY, BTN)) return new Hit(Zone.UNDO, half(mx));
        if (bandY >= 0 && in(my, bandY, ROW)) return new Hit(Zone.BAND, 0);
        if (in(my, toggleY, BTN)) return new Hit(Zone.TOGGLE, third(mx));
        if (devTarget && newY >= 0 && in(my, newY, BTN)) return new Hit(Zone.NEW, third(mx));
        if (in(my, targetY, BTN)) return new Hit(Zone.TARGET, half(mx));
        if (devTarget && checkY >= 0 && in(my, checkY, BTN)) return new Hit(Zone.CHECK, half(mx));
        if (devTarget && reviewOn && reviewY >= 0 && in(my, reviewY, BTN)) return new Hit(Zone.REVIEW, third(mx));
        if (devTarget && devY >= 0 && in(my, devY, BTN)) return new Hit(Zone.DEV_ROW, half(mx));
        if (devTarget && attrY >= 0 && in(my, attrY, BTN)) return new Hit(Zone.ATTR, 0);
        if (devTarget && layerY >= 0 && in(my, layerY, BTN)) return new Hit(Zone.LAYER, 0);
        if (devTarget && alignY >= 0 && in(my, alignY, BTN))
            return new Hit(Zone.ALIGN, Math.max(0, Math.min(3, (int) ((mx - panX - 4) / ((PW - 8) / 4.0)))));
        if (devTarget && rangeN > 0 && in(my, rangeY, rangeN * ROW))
            return new Hit(Zone.RANGE, (int) ((my - rangeY) / ROW));
        if (in(my, listY, listH)) return new Hit(Zone.LIST, scroll + (int) ((my - listY) / ROW));
        return new Hit(Zone.NONE, 0);
    }

    /** The wheel over the panel: over the list it scrolls the list, and the whole panel once the list is at its end in that direction. */
    public void wheel(double my, int dir) {
        if (in(my, listY, listH)) {
            int max = Math.max(0, shown.size() - listVis);
            int next = Math.max(0, Math.min(max, scroll - dir * 3));
            if (next != scroll) {
                scroll = next;
                return;
            }
        }
        panScroll = Math.max(0, Math.min(Math.max(0, contentH - panH), panScroll - dir * ROW * 3));
    }

    /** Whether a click on the filter box row. */
    public boolean onFilter(double my) {
        return in(my, filterY, BTN);
    }

    /** Re-reads the name list, the missing / review data for the world (at most every 1.5 s of {@code now} unless {@link #rowsAt} was reset). */
    public void refreshRows(PaintStores st, String world, boolean devTarget, long now) {
        if (world.equals(rowsWorld) && rowsDev == devTarget && now - rowsAt < 1500L) return;
        Map<String, Map<String, Integer>> all = new LinkedHashMap<>();
        for (WorldCatalog.Region r : WorldCatalog.regions()) {
            Map<String, Integer> subs = new LinkedHashMap<>();
            for (WorldCatalog.Subregion s : r.subregions())
                subs.put(s.place().name(), s.place().tier());
            all.put(r.place().name(), subs);
        }
        Map<String, Map<String, Integer>> wiki = RegionNames.withDungeons(
                RegionNames.wikiFor(world, all)); // Andalucia's areas, or Avalon City's one; plus "Dungeon"
        List<String[]> seen = new ArrayList<>();
        for (RegionGrid.Key k : st.gridKeys(world)) seen.add(new String[] {k.area(), k.region()});
        for (List<RegionPaint.Entry> l : (devTarget ? st.dev(world).paint() : st.painted(world))
                .snapshot()
                .values()) for (RegionPaint.Entry e : l) seen.add(new String[] {e.area(), e.subregion()});
        if (devTarget)
            for (String[] n : st.dev(world).declaredNames()) seen.add(n); // names added with "+ New", painted or not
        if (devTarget) { // the generic sub-region of every region ("<Region> (general)"), development view only
            List<String> areas = new ArrayList<>();
            for (String[] p : new ArrayList<>(seen))
                if (p[0] != null && !p[0].isBlank() && !areas.contains(p[0])) areas.add(p[0]);
            for (String a : wiki.keySet()) if (!areas.contains(a)) areas.add(a);
            seen.addAll(RegionGeneral.rows(areas));
        }
        RegionRenames ren =
                RegionRenames.bundled(); // retired names leave the list, moved ones show under their new region
        for (String r : ren.regionsFor(world)) seen.add(new String[] {r, null});
        rows = RegionNames.rows(ren.applyToWiki(wiki), ren.applyToPairs(seen));
        flags = Map.of();
        unplacedN = unalignedN = 0;
        if (devTarget) { // "Show missing": which names have no chunk, which placed sub-regions no alignment
            RegionDev dev = st.dev(world);
            Set<String> placed = RegionCheck.placed(dev.paint().snapshot());
            Map<String, RegionCheck.Flag> f = new HashMap<>();
            for (RegionNames.Row r : rows) {
                RegionCheck.Flag fl = RegionCheck.flag(r.area(), r.sub(), dev.attr(r.area(), r.sub()), placed);
                if (fl == RegionCheck.Flag.NONE) continue;
                f.put(RegionCheck.key(r.area(), r.sub()), fl);
                if (fl == RegionCheck.Flag.UNPLACED) unplacedN++;
                else unalignedN++;
            }
            flags = f;
            reviewItems = RegionReview.items(dev.paint().snapshot(), dev::attr, dev.verdictSnapshot());
            Map<String, RegionReview.Item> byKey = new HashMap<>();
            for (RegionReview.Item it : reviewItems) byKey.put(it.key(), it);
            reviewByKey = byKey;
        }
        rowsDev = devTarget;
        rowsWorld = world;
        rowsAt = now;
    }

    /** The flagged rows and the region rows above them (Show missing). */
    public List<RegionNames.Row> missingOnly(List<RegionNames.Row> in) {
        Set<String> areas = new HashSet<>();
        for (RegionNames.Row r : in)
            if (r.sub() != null && flags.containsKey(RegionCheck.key(r.area(), r.sub())))
                areas.add(RegionCheck.key(r.area(), null));
        List<RegionNames.Row> out = new ArrayList<>();
        for (RegionNames.Row r : in)
            if (r.sub() == null
                    ? areas.contains(RegionCheck.key(r.area(), null))
                    : flags.containsKey(RegionCheck.key(r.area(), r.sub()))) out.add(r);
        return out;
    }

    /** The placed names only (Review). */
    public List<RegionNames.Row> reviewOnly(List<RegionNames.Row> in) {
        List<RegionNames.Row> out = new ArrayList<>();
        for (RegionNames.Row r : in) if (reviewByKey.containsKey(RegionRanges.key(r.area(), r.sub()))) out.add(r);
        return out;
    }

    public int scroll() {
        return scroll;
    }

    public void setScroll(int v) {
        scroll = v;
    }

    public long rowsAt() {
        return rowsAt;
    }

    public void setRowsAt(long v) {
        rowsAt = v;
    }

    public Map<String, RegionReview.Item> reviewByKey() {
        return reviewByKey;
    }

    public List<RegionReview.Item> reviewItems() {
        return reviewItems;
    }

    public int unalignedN() {
        return unalignedN;
    }

    public int unplacedN() {
        return unplacedN;
    }

    public int contentH() {
        return contentH;
    }

    public void setContentH(int v) {
        contentH = v;
    }

    public int panScroll() {
        return panScroll;
    }

    public void setPanScroll(int v) {
        panScroll = v;
    }

    public List<RegionNames.Row> rows() {
        return rows;
    }

    public int listVis() {
        return listVis;
    }

    public void setListVis(int v) {
        listVis = v;
    }

    public Map<String, RegionCheck.Flag> flags() {
        return flags;
    }
}
