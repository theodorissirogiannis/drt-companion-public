package com.drtheory.companion.feature.maptools.view;

import static com.drtheory.companion.ui.CoreTokens.ACCENT;
import static com.drtheory.companion.ui.CoreTokens.MUTED;
import static com.drtheory.companion.ui.CoreTokens.TEXT;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.atlas.Alignment;
import com.drtheory.companion.feature.map.region.RegionAttr;
import com.drtheory.companion.feature.map.region.RegionCheck;
import com.drtheory.companion.feature.map.region.RegionColors;
import com.drtheory.companion.feature.map.region.RegionDevStore;
import com.drtheory.companion.feature.map.region.RegionNames;
import com.drtheory.companion.feature.map.region.RegionRangeFeed;
import com.drtheory.companion.feature.map.region.RegionReview;
import com.drtheory.companion.feature.map.region.api.RegionLayer;
import com.drtheory.companion.feature.map.region.api.RegionRanges;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.feature.maptools.model.PaintBrush;
import com.drtheory.companion.feature.maptools.model.PaintPanel;
import com.drtheory.companion.feature.maptools.model.PaintState;
import com.drtheory.companion.feature.maptools.model.PaintTool;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.Theme;

/** Draws the Paint regions panel from {@link PaintPanel} and a snapshot of the tool's state; writes the geometry the hit test reads. */
final class PaintPanelView {

    private static final ColourToken WARN = MapTokens.GOLD, BAD = MapTokens.ERROR;
    private static final ColourToken PANEL_FILL = MapTokens.PAINT_PANEL, SCROLL_TRACK = MapTokens.SCROLL_TRACK;
    private static final int MIN_LIST_ROWS = 14;

    /** The tool's state for one frame. */
    record Ui(
            PaintTool tool,
            int brush,
            boolean bandOnly,
            boolean eraseOn,
            boolean observed,
            boolean selectedOnly,
            boolean devTarget,
            boolean checkOn,
            boolean reviewOn,
            boolean seeding,
            boolean clearArmed,
            RegionAttr.Kind newKind,
            String selArea,
            String selSub,
            String filter,
            boolean filterFocus,
            String status,
            long statusUntil,
            int undo,
            int redo) {}

    private PaintPanelView() {}

    /** The side panel, left of the map under the search box. */
    static void draw(Painter g, MapOverlayView v, int mx, int my, PaintPanel p, Ui ui) {
        p.panX = v.left() + 4;
        p.panY = v.top() + 48;
        p.panH = Math.max(120, v.height() - 48 - 26);
        MapDraw.rect(g, p.panX - 1, p.panY - 1, p.panX + PaintPanel.PW + 1, p.panY + p.panH + 1, ACCENT);
        MapDraw.rect(g, p.panX, p.panY, p.panX + PaintPanel.PW, p.panY + p.panH, PANEL_FILL);
        g.pushClip(p.panX, p.panY, PaintPanel.PW, p.panH); // the panel scrolls as one column when it does not fit
        int y = p.panY + 3 - p.panScroll();
        MapDraw.text(g, "Paint regions", p.panX + 4, y, CoreTokens.WHITE, false);
        String hint = ui.tool() == PaintTool.BRUSH ? "paint" : ui.tool() == PaintTool.FILL ? "fill" : "pick";
        MapDraw.text(g, hint, p.panX + PaintPanel.PW - 4 - MapDraw.width(g, hint), y, MUTED, false);
        y += 11;
        p.filterY = y;
        MapDraw.rect(
                g,
                p.panX + 4,
                y,
                p.panX + PaintPanel.PW - 4,
                y + PaintPanel.BTN,
                ui.filterFocus() ? CoreTokens.POPUP : MapTokens.PANEL_DIM);
        MapDraw.rect(g, p.panX + 4, y, p.panX + PaintPanel.PW - 4, y + 1, ui.filterFocus() ? ACCENT : MapTokens.RULE);
        if (ui.filter().isEmpty() && !ui.filterFocus())
            MapDraw.text(g, "Filter areas / new name", p.panX + 8, y + 3, MapTokens.MUTED_GREY, false);
        else {
            String t = tail(g, ui.filter(), PaintPanel.PW - 20);
            MapDraw.text(g, t, p.panX + 8, y + 3, TEXT, false);
            if (ui.filterFocus() && (System.currentTimeMillis() / 500) % 2 == 0)
                MapDraw.rect(
                        g,
                        p.panX + 8 + MapDraw.width(g, t),
                        y + 2,
                        p.panX + 9 + MapDraw.width(g, t),
                        y + PaintPanel.BTN - 2,
                        TEXT);
        }
        y += PaintPanel.BTN + 3;
        p.toolY = y;
        String[] names = {"Brush", "Fill", "Pick"};
        int tw = (PaintPanel.PW - 8) / 3;
        for (int i = 0; i < 3; i++)
            button(g, p.panX + 4 + i * tw, y, tw - 2, names[i], ui.tool().ordinal() == i, mx, my);
        y += PaintPanel.BTN + 2;
        p.brushY = y;
        MapDraw.text(g, "Brush size", p.panX + 4, y + 3, MUTED, false);
        int[] sizes = {1, 3, 5};
        for (int i = 0; i < 3; i++)
            button(g, p.panX + 4 + 40 + i * 20, y, 18, Integer.toString(sizes[i]), ui.brush() == sizes[i], mx, my);
        y += PaintPanel.BTN + 2;
        p.undoY = y;
        button(g, p.panX + 4, y, PaintPanel.PW / 2 - 6, "Undo " + ui.undo(), false, mx, my);
        button(g, p.panX + PaintPanel.PW / 2 + 2, y, PaintPanel.PW / 2 - 6, "Redo " + ui.redo(), false, mx, my);
        y += PaintPanel.BTN + 2;
        p.bandY = -1;
        if (MapLayers.isBand(v.layer())) {
            p.bandY = y;
            Integer[] b = PaintState.band(v.layer());
            MapDraw.rect(g, p.panX + 4, y + 1, p.panX + 12, y + 9, ui.bandOnly() ? ACCENT : MapTokens.RULE);
            if (ui.bandOnly()) MapDraw.rect(g, p.panX + 6, y + 3, p.panX + 10, y + 7, CoreTokens.WHITE);
            MapDraw.text(g, "this band only (Y " + b[0] + "–" + b[1] + ")", p.panX + 16, y + 2, TEXT, false);
            y += PaintPanel.ROW + 1;
        }
        p.toggleY = y;
        int w3 = (PaintPanel.PW - 8) / 3;
        button(g, p.panX + 4, y, w3 - 2, "Erase", ui.eraseOn(), mx, my);
        button(g, p.panX + 4 + w3, y, w3 - 2, "Observed", ui.observed(), mx, my);
        button(g, p.panX + 4 + 2 * w3, y, w3 - 2, "Sel. only", ui.selectedOnly(), mx, my);
        y += PaintPanel.BTN + 2;
        p.targetY = y;
        button(g, p.panX + 4, y, PaintPanel.PW / 2 - 6, "Painted", !ui.devTarget(), mx, my);
        button(g, p.panX + PaintPanel.PW / 2 + 2, y, PaintPanel.PW / 2 - 6, "Dev view", ui.devTarget(), mx, my);
        y += PaintPanel.BTN + 2;
        p.devY = -1;
        p.newY = -1;
        if (ui.devTarget()) {
            p.devY = y;
            button(
                    g,
                    p.panX + 4,
                    y,
                    PaintPanel.PW / 2 - 6,
                    ui.seeding() ? "Seeding..." : "Seed borders",
                    false,
                    mx,
                    my);
            button(g, p.panX + PaintPanel.PW / 2 + 2, y, PaintPanel.PW / 2 - 6, "Fill general", false, mx, my);
            y += PaintPanel.BTN + 2;
            p.newY = y;
            button(g, p.panX + 4, y, w3 - 2, ui.clearArmed() ? "Confirm?" : "Clear", ui.clearArmed(), mx, my);
            button(g, p.panX + 4 + w3, y, w3 - 2, "+ New", false, mx, my);
            button(
                    g,
                    p.panX + 4 + 2 * w3,
                    y,
                    w3 - 2,
                    ui.newKind().label.equals("Sub-region") ? "Sub" : ui.newKind().label,
                    false,
                    mx,
                    my);
            y += PaintPanel.BTN + 2;
            p.checkY = y;
            button(
                    g,
                    p.panX + 4,
                    y,
                    PaintPanel.PW / 2 - 6,
                    ui.checkOn() ? "Hide missing" : "Show missing",
                    ui.checkOn(),
                    mx,
                    my);
            button(
                    g,
                    p.panX + PaintPanel.PW / 2 + 2,
                    y,
                    PaintPanel.PW / 2 - 6,
                    ui.reviewOn() ? "End review" : "Review",
                    ui.reviewOn(),
                    mx,
                    my);
            y += PaintPanel.BTN + 2;
            if (ui.checkOn()) {
                MapDraw.text(
                        g,
                        "§c" + p.unplacedN() + " unplaced §7· §6" + p.unalignedN() + " no alignment",
                        p.panX + 4,
                        y + 1,
                        MUTED,
                        false);
                y += PaintPanel.ROW;
            }
            p.reviewY = -1;
            if (ui.reviewOn()) {
                int[] n = RegionReview.counts(p.reviewItems());
                MapDraw.text(
                        g,
                        cut(
                                g,
                                "§a" + n[0] + "§7/" + n[3] + " ok · §c" + n[1] + " issue · §e" + n[2] + " changed",
                                PaintPanel.PW - 8),
                        p.panX + 4,
                        y + 1,
                        MUTED,
                        false);
                y += PaintPanel.ROW;
                p.reviewY = y;
                button(g, p.panX + 4, y, w3 - 2, "Approve", false, mx, my);
                button(g, p.panX + 4 + w3, y, w3 - 2, "Issue", false, mx, my);
                button(g, p.panX + 4 + 2 * w3, y, w3 - 2, "Next", false, mx, my);
                y += PaintPanel.BTN + 2;
                RegionReview.Item it =
                        ui.selArea() == null ? null : p.reviewByKey().get(RegionRanges.key(ui.selArea(), ui.selSub()));
                if (it != null) {
                    String info = it.chunks() + " chunks · "
                            + RegionDevStore.get(v.world())
                                    .attr(it.area(), it.sub())
                                    .summary();
                    MapDraw.text(g, cut(g, info, PaintPanel.PW - 8), p.panX + 4, y + 1, TEXT, false);
                    y += PaintPanel.ROW;
                    if (it.note() != null) {
                        MapDraw.text(
                                g, cut(g, "§cnote: §f" + it.note(), PaintPanel.PW - 8), p.panX + 4, y + 1, TEXT, false);
                        y += PaintPanel.ROW;
                    }
                }
            }
        } else p.checkY = p.reviewY = -1;
        if (ui.selArea() == null) MapDraw.text(g, "§7No region selected", p.panX + 4, y, TEXT, false);
        else {
            MapDraw.rect(
                    g,
                    p.panX + 4,
                    y + 1,
                    p.panX + 10,
                    y + 8,
                    MapTokens.data(RegionColors.argb(ui.selArea(), ui.selSub(), 0xFF)));
            MapDraw.text(
                    g,
                    cut(
                            g,
                            ui.selSub() == null ? ui.selArea() + " (area)" : ui.selArea() + " › " + ui.selSub(),
                            PaintPanel.PW - 20),
                    p.panX + 13,
                    y,
                    TEXT,
                    false);
        }
        y += PaintPanel.ROW;
        int conf = RegionLayer.conflictCount();
        MapDraw.text(
                g,
                "painted: " + RegionLayer.paintedCount() + "   " + (conf > 0 ? "§c" : "§7") + "conflicts: " + conf,
                p.panX + 4,
                y,
                MUTED,
                false);
        y += PaintPanel.ROW;
        if (System.currentTimeMillis() < ui.statusUntil())
            MapDraw.text(g, cut(g, ui.status(), PaintPanel.PW - 8), p.panX + 4, y, WARN, false);
        y += PaintPanel.ROW;
        p.attrY = p.alignY = p.layerY = -1;
        if (ui.devTarget()
                && ui.selArea() != null
                && ui.selSub() != null) { // kind / layer / alignment of the selected sub-region or landmark
            RegionAttr at = RegionDevStore.get(v.world()).attr(ui.selArea(), ui.selSub());
            p.attrY = y;
            button(
                    g,
                    p.panX + 4,
                    y,
                    PaintPanel.PW - 8,
                    "Kind: " + at.kind().label,
                    at.kind() == RegionAttr.Kind.LANDMARK,
                    mx,
                    my);
            y += PaintPanel.BTN + 2;
            p.layerY = y;
            button(g, p.panX + 4, y, PaintPanel.PW - 8, "Layer: " + at.layer().label(), false, mx, my);
            y += PaintPanel.BTN + 2;
            if (at.kind() == RegionAttr.Kind.SUB_REGION) {
                p.alignY = y;
                int aw = (PaintPanel.PW - 8) / 4;
                String[] short4 = {"Lawful", "Wild", "Chaos", "War"};
                for (int i = 0; i < 4; i++) {
                    Alignment al = Alignment.values()[i];
                    boolean sel = al == at.alignment();
                    int ax = p.panX + 4 + i * aw;
                    MapDraw.rect(
                            g,
                            ax,
                            y,
                            ax + aw - 2,
                            y + PaintPanel.BTN,
                            sel ? MapTokens.data(0xFF000000 | al.rgb) : CoreTokens.SCRIM_38);
                    MapDraw.text(
                            g,
                            short4[i],
                            ax + (aw - 2 - MapDraw.width(g, short4[i])) / 2,
                            y + 3,
                            sel ? CoreTokens.BLACK : MapTokens.data(0xFF000000 | al.rgb),
                            false);
                }
                y += PaintPanel.BTN + 2;
            }
        }
        p.rangeN = 0;
        p.rangeTiers = java.util.List.of();
        if (ui.devTarget()
                && ui.selArea() != null) { // the level ranges of the selected region / sub-region, each switchable
            p.rangeTiers = RegionRangeFeed.live(v.world()).all(ui.selArea(), ui.selSub());
            MapDraw.text(
                    g,
                    "Level ranges" + (p.rangeTiers.isEmpty() ? " §8(none known)" : " §8(click to switch off)"),
                    p.panX + 4,
                    y,
                    MUTED,
                    false);
            y += PaintPanel.ROW;
            p.rangeY = y;
            p.rangeN = p.rangeTiers.size();
            for (RegionRanges.Tier t : p.rangeTiers) {
                MapDraw.rect(g, p.panX + 4, y + 1, p.panX + 12, y + 9, t.enabled() ? ACCENT : MapTokens.RULE);
                if (t.enabled()) MapDraw.rect(g, p.panX + 6, y + 3, p.panX + 10, y + 7, CoreTokens.WHITE);
                ColourToken col = t.enabled()
                        ? MapTokens.data(0xFF000000 | Theme.tierText(Tier.of(t.tier())))
                        : MapTokens.MUTED_GREY;
                MapDraw.text(g, "T" + t.tier() + "  " + t.range().label(), p.panX + 16, y + 2, col, false);
                y += PaintPanel.ROW;
            }
        }
        y += 2;
        p.listY = y;
        p.listH = Math.max(MIN_LIST_ROWS * PaintPanel.ROW, p.panY + p.panH - 3 - y);
        p.setContentH(p.listY + p.listH + 3 - (p.panY - p.panScroll()));
        p.shown = RegionNames.filter(p.rows(), ui.filter());
        if (ui.checkOn() && ui.devTarget()) p.shown = p.missingOnly(p.shown);
        else if (ui.reviewOn() && ui.devTarget()) p.shown = p.reviewOnly(p.shown);
        int vis = Math.max(1, p.listH / PaintPanel.ROW);
        p.setListVis(vis);
        p.setScroll(Math.max(0, Math.min(p.scroll(), Math.max(0, p.shown.size() - vis))));
        MapDraw.rect(g, p.panX + 2, p.listY - 1, p.panX + PaintPanel.PW - 2, p.listY + p.listH, MapTokens.PANEL_DIMMER);
        if (p.shown.isEmpty())
            MapDraw.text(
                    g,
                    ui.checkOn() && ui.devTarget()
                            ? "Nothing missing"
                            : ui.reviewOn() && ui.devTarget() ? "Nothing placed yet" : "No areas match",
                    p.panX + 6,
                    p.listY + 2,
                    MapTokens.MUTED_GREY,
                    false);
        for (int i = 0; i < vis && p.scroll() + i < p.shown.size(); i++) {
            RegionNames.Row r = p.shown.get(p.scroll() + i);
            int ry = p.listY + i * PaintPanel.ROW;
            boolean sel = r.area().equals(ui.selArea()) && PaintBrush.same(r.sub(), ui.selSub());
            boolean hov = mx >= p.panX + 2 && mx < p.panX + PaintPanel.PW - 2 && my >= ry && my < ry + PaintPanel.ROW;
            if (sel)
                MapDraw.rect(
                        g, p.panX + 2, ry, p.panX + PaintPanel.PW - 2, ry + PaintPanel.ROW, MapTokens.SELECTED_ROW);
            else if (hov)
                MapDraw.rect(g, p.panX + 2, ry, p.panX + PaintPanel.PW - 2, ry + PaintPanel.ROW, MapTokens.HOVER_ROW);
            int indent = r.sub() == null ? 0 : 8;
            MapDraw.rect(
                    g,
                    p.panX + 5 + indent,
                    ry + 3,
                    p.panX + 9 + indent,
                    ry + 8,
                    MapTokens.data(RegionColors.argb(r.area(), r.sub(), 0xFF)));
            ColourToken col = r.sub() == null
                    ? CoreTokens.WHITE
                    : r.tier() > 0
                            ? MapTokens.data(0xFF000000 | Theme.tierText(Tier.of(r.tier())))
                            : MapTokens.LIST_TEXT;
            RegionCheck.Flag fl = ui.checkOn() && ui.devTarget()
                    ? p.flags().getOrDefault(RegionCheck.key(r.area(), r.sub()), RegionCheck.Flag.NONE)
                    : RegionCheck.Flag.NONE;
            String tag = fl == RegionCheck.Flag.UNPLACED
                    ? "unplaced"
                    : fl == RegionCheck.Flag.NO_ALIGNMENT ? "no align" : "";
            ColourToken tagCol = fl == RegionCheck.Flag.UNPLACED ? BAD : WARN;
            if (ui.reviewOn() && ui.devTarget()) {
                RegionReview.Item it = p.reviewByKey().get(RegionRanges.key(r.area(), r.sub()));
                RegionReview.State st = it == null ? RegionReview.State.PENDING : it.state();
                tag = switch (st) {
                    case APPROVED -> "ok";
                    case ISSUE -> "issue";
                    case CHANGED -> "changed";
                    default -> "·";
                };
                tagCol = switch (st) {
                    case APPROVED -> CoreTokens.ON;
                    case ISSUE -> BAD;
                    case CHANGED -> WARN;
                    default -> MUTED;
                };
            }
            int tagW = tag.isEmpty() ? 0 : MapDraw.width(g, tag) + 4;
            MapDraw.text(
                    g,
                    cut(g, r.sub() == null ? r.area() : r.sub(), PaintPanel.PW - 22 - indent - tagW),
                    p.panX + 12 + indent,
                    ry + 2,
                    col,
                    false);
            if (!tag.isEmpty())
                MapDraw.text(g, tag, p.panX + PaintPanel.PW - 6 - MapDraw.width(g, tag), ry + 2, tagCol, false);
        }
        if (p.shown.size() > vis) { // scrollbar
            int bh = Math.max(8, p.listH * vis / p.shown.size()),
                    by = p.listY + (p.listH - bh) * p.scroll() / Math.max(1, p.shown.size() - vis);
            MapDraw.rect(g, p.panX + PaintPanel.PW - 4, by, p.panX + PaintPanel.PW - 2, by + bh, SCROLL_TRACK);
        }
        g.popClip();
        if (p.contentH() > p.panH) { // the panel's own scrollbar, on its left edge
            p.setPanScroll(Math.min(p.panScroll(), p.contentH() - p.panH));
            int bh = Math.max(10, p.panH * p.panH / p.contentH()),
                    by = p.panY + (p.panH - bh) * p.panScroll() / Math.max(1, p.contentH() - p.panH);
            MapDraw.rect(g, p.panX, by, p.panX + 2, by + bh, ACCENT);
        } else p.setPanScroll(0);
    }

    private static String cut(Painter g, String text, int maxPx) {
        return FitText.cut(g, text, maxPx, 1f);
    }

    /** The end of {@code text} that fits {@code maxPx}: what a box shows while its caret is at the end. */
    private static String tail(Painter g, String text, int maxPx) {
        int from = 0;
        while (from < text.length() && MapDraw.width(g, text.substring(from)) > maxPx) from++;
        return text.substring(from);
    }

    private static void button(Painter g, int x, int y, int w, String label, boolean sel, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + PaintPanel.BTN;
        MapDraw.rect(
                g,
                x,
                y,
                x + w,
                y + PaintPanel.BTN,
                sel ? CoreTokens.ROW : hov ? CoreTokens.HOVER_STRONG : CoreTokens.SCRIM_38);
        if (sel) MapDraw.rect(g, x, y + PaintPanel.BTN - 2, x + w, y + PaintPanel.BTN, ACCENT);
        MapDraw.text(
                g,
                label,
                x + (w - MapDraw.width(g, label)) / 2,
                y + 3,
                sel ? CoreTokens.WHITE : CoreTokens.TAB_TEXT,
                false);
    }
}
