package com.drtheory.companion.feature.map.view;

import static com.drtheory.companion.ui.Theme.ACCENT;
import static com.drtheory.companion.ui.Theme.MUTED;
import static com.drtheory.companion.ui.Theme.TEXT;

import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.map.MapLayers;
import com.drtheory.companion.feature.map.atlas.Alignment;
import com.drtheory.companion.feature.map.model.PaintBrush;
import com.drtheory.companion.feature.map.model.PaintPanel;
import com.drtheory.companion.feature.map.model.PaintState;
import com.drtheory.companion.feature.map.model.PaintTool;
import com.drtheory.companion.feature.map.obs.RegionAttr;
import com.drtheory.companion.feature.map.obs.RegionCheck;
import com.drtheory.companion.feature.map.obs.RegionColors;
import com.drtheory.companion.feature.map.obs.RegionDevStore;
import com.drtheory.companion.feature.map.obs.RegionNames;
import com.drtheory.companion.feature.map.obs.RegionRangeFeed;
import com.drtheory.companion.feature.map.obs.RegionRanges;
import com.drtheory.companion.feature.map.obs.RegionReview;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.Theme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Draws the Paint regions panel from {@link PaintPanel} and a snapshot of the tool's state; writes the geometry the hit test reads. */
final class PaintPanelView {

    private static final int WARN = 0xFFFBBF24, BAD = 0xFFFF6B6B;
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
    static void draw(GuiGraphicsExtractor g, Font font, MapOverlayView v, int mx, int my, PaintPanel p, Ui ui) {
        p.panX = v.left() + 4;
        p.panY = v.top() + 48;
        p.panH = Math.max(120, v.height() - 48 - 26);
        g.fill(p.panX - 1, p.panY - 1, p.panX + PaintPanel.PW + 1, p.panY + p.panH + 1, ACCENT);
        g.fill(p.panX, p.panY, p.panX + PaintPanel.PW, p.panY + p.panH, 0xF0141923);
        g.enableScissor(
                p.panX,
                p.panY,
                p.panX + PaintPanel.PW,
                p.panY + p.panH); // the panel scrolls as one column when it does not fit
        int y = p.panY + 3 - p.panScroll();
        g.text(font, "Paint regions", p.panX + 4, y, 0xFFFFFFFF, false);
        String hint = ui.tool() == PaintTool.BRUSH ? "paint" : ui.tool() == PaintTool.FILL ? "fill" : "pick";
        g.text(font, hint, p.panX + PaintPanel.PW - 4 - font.width(hint), y, MUTED, false);
        y += 11;
        p.filterY = y;
        g.fill(
                p.panX + 4,
                y,
                p.panX + PaintPanel.PW - 4,
                y + PaintPanel.BTN,
                ui.filterFocus() ? Theme.POPUP : 0xC00D1017);
        g.fill(p.panX + 4, y, p.panX + PaintPanel.PW - 4, y + 1, ui.filterFocus() ? ACCENT : 0xFF2A3342);
        if (ui.filter().isEmpty() && !ui.filterFocus())
            g.text(font, "Filter areas / new name", p.panX + 8, y + 3, 0xFF6B7280, false);
        else {
            String t = font.plainSubstrByWidth(ui.filter(), PaintPanel.PW - 20, true);
            g.text(font, t, p.panX + 8, y + 3, TEXT, false);
            if (ui.filterFocus() && (System.currentTimeMillis() / 500) % 2 == 0)
                g.fill(p.panX + 8 + font.width(t), y + 2, p.panX + 9 + font.width(t), y + PaintPanel.BTN - 2, TEXT);
        }
        y += PaintPanel.BTN + 3;
        p.toolY = y;
        String[] names = {"Brush", "Fill", "Pick"};
        int tw = (PaintPanel.PW - 8) / 3;
        for (int i = 0; i < 3; i++)
            button(g, font, p.panX + 4 + i * tw, y, tw - 2, names[i], ui.tool().ordinal() == i, mx, my);
        y += PaintPanel.BTN + 2;
        p.brushY = y;
        g.text(font, "Brush size", p.panX + 4, y + 3, MUTED, false);
        int[] sizes = {1, 3, 5};
        for (int i = 0; i < 3; i++)
            button(
                    g,
                    font,
                    p.panX + 4 + 40 + i * 20,
                    y,
                    18,
                    Integer.toString(sizes[i]),
                    ui.brush() == sizes[i],
                    mx,
                    my);
        y += PaintPanel.BTN + 2;
        p.undoY = y;
        button(g, font, p.panX + 4, y, PaintPanel.PW / 2 - 6, "Undo " + ui.undo(), false, mx, my);
        button(g, font, p.panX + PaintPanel.PW / 2 + 2, y, PaintPanel.PW / 2 - 6, "Redo " + ui.redo(), false, mx, my);
        y += PaintPanel.BTN + 2;
        p.bandY = -1;
        if (MapLayers.isBand(v.layer())) {
            p.bandY = y;
            Integer[] b = PaintState.band(v.layer());
            g.fill(p.panX + 4, y + 1, p.panX + 12, y + 9, ui.bandOnly() ? ACCENT : 0xFF2A3342);
            if (ui.bandOnly()) g.fill(p.panX + 6, y + 3, p.panX + 10, y + 7, 0xFFFFFFFF);
            g.text(font, "this band only (Y " + b[0] + "–" + b[1] + ")", p.panX + 16, y + 2, TEXT, false);
            y += PaintPanel.ROW + 1;
        }
        p.toggleY = y;
        int w3 = (PaintPanel.PW - 8) / 3;
        button(g, font, p.panX + 4, y, w3 - 2, "Erase", ui.eraseOn(), mx, my);
        button(g, font, p.panX + 4 + w3, y, w3 - 2, "Observed", ui.observed(), mx, my);
        button(g, font, p.panX + 4 + 2 * w3, y, w3 - 2, "Sel. only", ui.selectedOnly(), mx, my);
        y += PaintPanel.BTN + 2;
        p.targetY = y;
        button(g, font, p.panX + 4, y, PaintPanel.PW / 2 - 6, "Painted", !ui.devTarget(), mx, my);
        button(g, font, p.panX + PaintPanel.PW / 2 + 2, y, PaintPanel.PW / 2 - 6, "Dev view", ui.devTarget(), mx, my);
        y += PaintPanel.BTN + 2;
        p.devY = -1;
        p.newY = -1;
        if (ui.devTarget()) {
            p.devY = y;
            button(
                    g,
                    font,
                    p.panX + 4,
                    y,
                    PaintPanel.PW / 2 - 6,
                    ui.seeding() ? "Seeding..." : "Seed borders",
                    false,
                    mx,
                    my);
            button(g, font, p.panX + PaintPanel.PW / 2 + 2, y, PaintPanel.PW / 2 - 6, "Fill general", false, mx, my);
            y += PaintPanel.BTN + 2;
            p.newY = y;
            button(g, font, p.panX + 4, y, w3 - 2, ui.clearArmed() ? "Confirm?" : "Clear", ui.clearArmed(), mx, my);
            button(g, font, p.panX + 4 + w3, y, w3 - 2, "+ New", false, mx, my);
            button(
                    g,
                    font,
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
                    font,
                    p.panX + 4,
                    y,
                    PaintPanel.PW / 2 - 6,
                    ui.checkOn() ? "Hide missing" : "Show missing",
                    ui.checkOn(),
                    mx,
                    my);
            button(
                    g,
                    font,
                    p.panX + PaintPanel.PW / 2 + 2,
                    y,
                    PaintPanel.PW / 2 - 6,
                    ui.reviewOn() ? "End review" : "Review",
                    ui.reviewOn(),
                    mx,
                    my);
            y += PaintPanel.BTN + 2;
            if (ui.checkOn()) {
                g.text(
                        font,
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
                g.text(
                        font,
                        FitText.cut(
                                font,
                                "§a" + n[0] + "§7/" + n[3] + " ok · §c" + n[1] + " issue · §e" + n[2] + " changed",
                                PaintPanel.PW - 8),
                        p.panX + 4,
                        y + 1,
                        MUTED,
                        false);
                y += PaintPanel.ROW;
                p.reviewY = y;
                button(g, font, p.panX + 4, y, w3 - 2, "Approve", false, mx, my);
                button(g, font, p.panX + 4 + w3, y, w3 - 2, "Issue", false, mx, my);
                button(g, font, p.panX + 4 + 2 * w3, y, w3 - 2, "Next", false, mx, my);
                y += PaintPanel.BTN + 2;
                RegionReview.Item it =
                        ui.selArea() == null ? null : p.reviewByKey().get(RegionRanges.key(ui.selArea(), ui.selSub()));
                if (it != null) {
                    String info = it.chunks() + " chunks · "
                            + RegionDevStore.get(v.world())
                                    .attr(it.area(), it.sub())
                                    .summary();
                    g.text(font, FitText.cut(font, info, PaintPanel.PW - 8), p.panX + 4, y + 1, TEXT, false);
                    y += PaintPanel.ROW;
                    if (it.note() != null) {
                        g.text(
                                font,
                                FitText.cut(font, "§cnote: §f" + it.note(), PaintPanel.PW - 8),
                                p.panX + 4,
                                y + 1,
                                TEXT,
                                false);
                        y += PaintPanel.ROW;
                    }
                }
            }
        } else p.checkY = p.reviewY = -1;
        if (ui.selArea() == null) g.text(font, "§7No region selected", p.panX + 4, y, TEXT, false);
        else {
            g.fill(p.panX + 4, y + 1, p.panX + 10, y + 8, RegionColors.argb(ui.selArea(), ui.selSub(), 0xFF));
            g.text(
                    font,
                    FitText.cut(
                            font,
                            ui.selSub() == null ? ui.selArea() + " (area)" : ui.selArea() + " › " + ui.selSub(),
                            PaintPanel.PW - 20),
                    p.panX + 13,
                    y,
                    TEXT,
                    false);
        }
        y += PaintPanel.ROW;
        int conf = MapRegionOverlay.conflictCount();
        g.text(
                font,
                "painted: " + MapRegionOverlay.paintedCount() + "   " + (conf > 0 ? "§c" : "§7") + "conflicts: " + conf,
                p.panX + 4,
                y,
                MUTED,
                false);
        y += PaintPanel.ROW;
        if (System.currentTimeMillis() < ui.statusUntil())
            g.text(font, FitText.cut(font, ui.status(), PaintPanel.PW - 8), p.panX + 4, y, WARN, false);
        y += PaintPanel.ROW;
        p.attrY = p.alignY = p.layerY = -1;
        if (ui.devTarget()
                && ui.selArea() != null
                && ui.selSub() != null) { // kind / layer / alignment of the selected sub-region or landmark
            RegionAttr at = RegionDevStore.get(v.world()).attr(ui.selArea(), ui.selSub());
            p.attrY = y;
            button(
                    g,
                    font,
                    p.panX + 4,
                    y,
                    PaintPanel.PW - 8,
                    "Kind: " + at.kind().label,
                    at.kind() == RegionAttr.Kind.LANDMARK,
                    mx,
                    my);
            y += PaintPanel.BTN + 2;
            p.layerY = y;
            button(
                    g,
                    font,
                    p.panX + 4,
                    y,
                    PaintPanel.PW - 8,
                    "Layer: " + at.layer().label(),
                    false,
                    mx,
                    my);
            y += PaintPanel.BTN + 2;
            if (at.kind() == RegionAttr.Kind.SUB_REGION) {
                p.alignY = y;
                int aw = (PaintPanel.PW - 8) / 4;
                String[] short4 = {"Lawful", "Wild", "Chaos", "War"};
                for (int i = 0; i < 4; i++) {
                    Alignment al = Alignment.values()[i];
                    boolean sel = al == at.alignment();
                    int ax = p.panX + 4 + i * aw;
                    g.fill(ax, y, ax + aw - 2, y + PaintPanel.BTN, sel ? 0xFF000000 | al.rgb : 0x60000000);
                    g.text(
                            font,
                            short4[i],
                            ax + (aw - 2 - font.width(short4[i])) / 2,
                            y + 3,
                            sel ? 0xFF000000 : 0xFF000000 | al.rgb,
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
            g.text(
                    font,
                    "Level ranges" + (p.rangeTiers.isEmpty() ? " §8(none known)" : " §8(click to switch off)"),
                    p.panX + 4,
                    y,
                    MUTED,
                    false);
            y += PaintPanel.ROW;
            p.rangeY = y;
            p.rangeN = p.rangeTiers.size();
            for (RegionRanges.Tier t : p.rangeTiers) {
                g.fill(p.panX + 4, y + 1, p.panX + 12, y + 9, t.enabled() ? ACCENT : 0xFF2A3342);
                if (t.enabled()) g.fill(p.panX + 6, y + 3, p.panX + 10, y + 7, 0xFFFFFFFF);
                int col = t.enabled() ? 0xFF000000 | Theme.tierText(Tier.of(t.tier())) : 0xFF6B7280;
                g.text(font, "T" + t.tier() + "  " + t.range().label(), p.panX + 16, y + 2, col, false);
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
        g.fill(p.panX + 2, p.listY - 1, p.panX + PaintPanel.PW - 2, p.listY + p.listH, 0x800D1017);
        if (p.shown.isEmpty())
            g.text(
                    font,
                    ui.checkOn() && ui.devTarget()
                            ? "Nothing missing"
                            : ui.reviewOn() && ui.devTarget() ? "Nothing placed yet" : "No areas match",
                    p.panX + 6,
                    p.listY + 2,
                    0xFF6B7280,
                    false);
        for (int i = 0; i < vis && p.scroll() + i < p.shown.size(); i++) {
            RegionNames.Row r = p.shown.get(p.scroll() + i);
            int ry = p.listY + i * PaintPanel.ROW;
            boolean sel = r.area().equals(ui.selArea()) && PaintBrush.same(r.sub(), ui.selSub());
            boolean hov = mx >= p.panX + 2 && mx < p.panX + PaintPanel.PW - 2 && my >= ry && my < ry + PaintPanel.ROW;
            if (sel) g.fill(p.panX + 2, ry, p.panX + PaintPanel.PW - 2, ry + PaintPanel.ROW, 0xF01E3A5F);
            else if (hov) g.fill(p.panX + 2, ry, p.panX + PaintPanel.PW - 2, ry + PaintPanel.ROW, 0xF0273244);
            int indent = r.sub() == null ? 0 : 8;
            g.fill(
                    p.panX + 5 + indent,
                    ry + 3,
                    p.panX + 9 + indent,
                    ry + 8,
                    RegionColors.argb(r.area(), r.sub(), 0xFF));
            int col = r.sub() == null
                    ? 0xFFFFFFFF
                    : r.tier() > 0 ? 0xFF000000 | Theme.tierText(Tier.of(r.tier())) : 0xFFC8CEDA;
            RegionCheck.Flag fl = ui.checkOn() && ui.devTarget()
                    ? p.flags().getOrDefault(RegionCheck.key(r.area(), r.sub()), RegionCheck.Flag.NONE)
                    : RegionCheck.Flag.NONE;
            String tag = fl == RegionCheck.Flag.UNPLACED
                    ? "unplaced"
                    : fl == RegionCheck.Flag.NO_ALIGNMENT ? "no align" : "";
            int tagCol = fl == RegionCheck.Flag.UNPLACED ? BAD : WARN;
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
                    case APPROVED -> Theme.ON;
                    case ISSUE -> BAD;
                    case CHANGED -> WARN;
                    default -> MUTED;
                };
            }
            int tagW = tag.isEmpty() ? 0 : font.width(tag) + 4;
            g.text(
                    font,
                    FitText.cut(font, r.sub() == null ? r.area() : r.sub(), PaintPanel.PW - 22 - indent - tagW),
                    p.panX + 12 + indent,
                    ry + 2,
                    col,
                    false);
            if (!tag.isEmpty()) g.text(font, tag, p.panX + PaintPanel.PW - 6 - font.width(tag), ry + 2, tagCol, false);
        }
        if (p.shown.size() > vis) { // scrollbar
            int bh = Math.max(8, p.listH * vis / p.shown.size()),
                    by = p.listY + (p.listH - bh) * p.scroll() / Math.max(1, p.shown.size() - vis);
            g.fill(p.panX + PaintPanel.PW - 4, by, p.panX + PaintPanel.PW - 2, by + bh, 0xFF3B4658);
        }
        g.disableScissor();
        if (p.contentH() > p.panH) { // the panel's own scrollbar, on its left edge
            p.setPanScroll(Math.min(p.panScroll(), p.contentH() - p.panH));
            int bh = Math.max(10, p.panH * p.panH / p.contentH()),
                    by = p.panY + (p.panH - bh) * p.panScroll() / Math.max(1, p.contentH() - p.panH);
            g.fill(p.panX, by, p.panX + 2, by + bh, ACCENT);
        } else p.setPanScroll(0);
    }

    private static void button(
            GuiGraphicsExtractor g, Font font, int x, int y, int w, String label, boolean sel, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + PaintPanel.BTN;
        g.fill(x, y, x + w, y + PaintPanel.BTN, sel ? Theme.ROW : hov ? Theme.HOVER_STRONG : 0x60000000);
        if (sel) g.fill(x, y + PaintPanel.BTN - 2, x + w, y + PaintPanel.BTN, ACCENT);
        g.text(font, label, x + (w - font.width(label)) / 2, y + 3, sel ? 0xFFFFFFFF : 0xFFA0A8B8, false);
    }
}
