package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.core.theme.ThemeDef;
import com.drtheory.companion.core.theme.ThemeEngine;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;
import org.jspecify.annotations.Nullable;

/**
 * Draws the rows of the Theme tab: the swatch cards of a group, the live preview and the hue slider. A card, and the preview, draw
 * with the colours of the theme they show (not the tokens), so a card can show a theme that is not active.
 */
final class ThemeRows {

    /** The height of the preview and of the hue row. */
    static final int PREVIEW_H = 66, HUE_H = SettingsLayout.ITEM_H;

    private final Font font;
    /** Where each cards row was last painted: {list left, row top, window width}. */
    private final Map<Row, int[]> cards = new HashMap<>();
    /** Where the hue bar was last painted: {left, width}. */
    private int hueLeft = -1, hueWidth;

    private double mouseX = -1, mouseY = -1;

    ThemeRows(Font font) {
        this.font = font;
    }

    /** The mouse of this frame, read by the preview (which theme it shows) and the cards (the hover frame). */
    void mouse(double mx, double my) {
        mouseX = mx;
        mouseY = my;
    }

    /** The theme under the mouse on a cards row, or null. */
    @Nullable
    ThemeDef hovered() {
        for (Map.Entry<Row, int[]> e : cards.entrySet()) {
            ThemeDef d = cardAt(e.getKey(), mouseX, mouseY);
            if (d != null) return d;
        }
        return null;
    }

    /** The theme of the card at {@code mx}, {@code my} on the cards row {@code r}, or null. */
    @Nullable
    ThemeDef cardAt(Row r, double mx, double my) {
        int[] at = cards.get(r);
        if (at == null) return null;
        List<ThemeDef> list = ThemeTab.group(r.key().equals("darkCards"));
        int i = ThemeTab.cardAt(list.size(), at[2], mx - at[0], my - at[1]);
        return i < 0 ? null : list.get(i);
    }

    /** The slider's hue at {@code mx}, or -1 before the bar was drawn. */
    int hueAt(double mx) {
        return hueLeft < 0 ? -1 : ThemeTab.hueAt(mx, hueLeft, hueWidth);
    }

    void draw(GuiGraphicsExtractor g, Row r, int px, int pw, int y, int h) {
        switch (r.kind()) {
            case SettingsTable.THEME_CARDS -> cards(g, r, px, pw, y);
            case SettingsTable.THEME_PREVIEW -> preview(g, px, pw, y);
            default -> hue(g, r, px, pw, y);
        }
    }

    private static int accentOf(ThemeDef def) {
        String custom = Settings.THEME_ACCENT.get();
        return ThemeTab.validHex(custom)
                ? ARGB.opaque(Integer.parseInt(custom.substring(1), 16))
                : def.colour(ThemeRole.ACCENT);
    }

    private void cards(GuiGraphicsExtractor g, Row r, int px, int pw, int y) {
        List<ThemeDef> list = ThemeTab.group(r.key().equals("darkCards"));
        int left = px;
        cards.put(r, new int[] {left, y, pw});
        String active = ThemeEngine.activeId();
        for (int i = 0; i < list.size(); i++) {
            ThemeDef d = list.get(i);
            int[] o = ThemeTab.cardOrigin(i, pw);
            int x = left + o[0], cy = y + o[1];
            boolean on = d.id().equals(active);
            boolean hover =
                    mouseX >= x && mouseX < x + ThemeTab.CARD_W && mouseY >= cy && mouseY < cy + ThemeTab.CARD_H;
            int frame = on ? CoreTokens.ACCENT.argb() : hover ? CoreTokens.WHITE.argb() : CoreTokens.MUTED.argb();
            int fw = on ? 2 : 1;
            g.fill(x, cy, x + ThemeTab.CARD_W, cy + ThemeTab.CARD_H, frame);
            int ix = x + fw, iy = cy + fw, iw = ThemeTab.CARD_W - 2 * fw, ih = ThemeTab.CARD_H - 2 * fw;
            g.fill(ix, iy, ix + iw, iy + ih, ARGB.opaque(d.colour(ThemeRole.FIELD)));
            g.fill(ix, iy, ix + iw, iy + ih, d.colour(ThemeRole.BG));
            g.text(
                    font,
                    TextFit.trim(d.name(), iw - 6, font::width).text(),
                    ix + 3,
                    iy + 3,
                    ARGB.opaque(d.colour(ThemeRole.TEXT)),
                    false);
            ThemeRole[] chips = {
                ThemeRole.PANE, ThemeRole.ROW, ThemeRole.TEXT, ThemeRole.ACCENT, ThemeRole.SUCCESS, ThemeRole.DANGER
            };
            int cw = (iw - 6) / chips.length;
            for (int c = 0; c < chips.length; c++) {
                int cx = ix + 3 + c * cw;
                int col = chips[c] == ThemeRole.ACCENT ? accentOf(d) : d.colour(chips[c]);
                g.fill(cx, iy + ih - 12, cx + cw - 2, iy + ih - 4, ARGB.opaque(d.colour(ThemeRole.EDGE)));
                g.fill(cx + 1, iy + ih - 11, cx + cw - 3, iy + ih - 5, ARGB.opaque(col));
            }
        }
    }

    /** The preview: a small side panel in the colours of the hovered card's theme (the active one when none is hovered). */
    private void preview(GuiGraphicsExtractor g, int px, int pw, int y) {
        ThemeDef shown = hovered();
        if (shown == null) shown = ThemeTab.find(ThemeEngine.activeId());
        if (shown == null) return;
        ThemeDef d = shown;
        int x = px + ThemeTab.MARGIN_L, w = Math.min(pw - ThemeTab.MARGIN_L - ThemeTab.MARGIN_R, 230), top = y + 2;
        int accent = accentOf(d);
        g.fill(x, top, x + w, top + PREVIEW_H - 4, ARGB.opaque(d.colour(ThemeRole.EDGE)));
        g.fill(x + 1, top + 1, x + w - 1, top + PREVIEW_H - 5, ARGB.opaque(d.colour(ThemeRole.FIELD)));
        g.fill(x + 1, top + 1, x + w - 1, top + PREVIEW_H - 5, d.colour(ThemeRole.PANE));
        g.fill(x + 1, top + 1, x + 3, top + PREVIEW_H - 5, accent);
        g.text(font, d.name(), x + 8, top + 5, accent, false);
        g.text(
                font,
                Lang.get("drtcompanion.menu.themePreview.status"),
                x + 8,
                top + 16,
                ARGB.opaque(d.colour(ThemeRole.SUCCESS)),
                false);
        g.text(
                font,
                Lang.get("drtcompanion.menu.themePreview.dim"),
                x + 8,
                top + 26,
                ARGB.opaque(d.colour(ThemeRole.TEXT_DIM)),
                false);
        g.text(
                font,
                Lang.get("drtcompanion.menu.themePreview.faint"),
                x + 8 + 70,
                top + 26,
                ARGB.opaque(d.colour(ThemeRole.TEXT_FAINT)),
                false);
        int bx = x + 8, by = top + 38;
        String[] labels = {"OK", Lang.get("drtcompanion.menu.themePreview.button"), "!"};
        for (int i = 0; i < labels.length; i++) {
            int bw = ScaledText.width(font, labels[i]) + 10;
            int edge = i == 0 ? accent : d.colour(ThemeRole.EDGE);
            g.fill(bx, by, bx + bw, by + 12, ARGB.opaque(edge));
            g.fill(bx + 1, by + 1, bx + bw - 1, by + 11, ARGB.opaque(d.colour(ThemeRole.ROW)));
            g.text(
                    font,
                    labels[i],
                    bx + 5,
                    by + 2,
                    ARGB.opaque(i == 2 ? d.colour(ThemeRole.DANGER) : d.colour(ThemeRole.TEXT)),
                    false);
            bx += bw + 4;
        }
        int barX = bx + 8, barW = Math.max(20, x + w - 8 - barX);
        g.fill(barX, by + 3, barX + barW, by + 9, ARGB.opaque(d.colour(ThemeRole.OFF)));
        g.fill(barX, by + 3, barX + barW * 2 / 3, by + 9, accent);
    }

    private void hue(GuiGraphicsExtractor g, Row r, int px, int pw, int y) {
        ScaledText.text(g, font, r.label(), px + 10, y + 5, CoreTokens.VALUE.argb(), false);
        int left = px + 10 + 70, width = Math.max(40, pw - 10 - 70 - ThemeTab.MARGIN_R - 20);
        hueLeft = left;
        hueWidth = width;
        for (int i = 0; i < width; i++) {
            int hue = i * 359 / Math.max(1, width - 1);
            g.fill(left + i, y + 4, left + i + 1, y + 14, ARGB.opaque(ThemeTab.hueRgb(hue)));
        }
        int now = ThemeTab.hueOf(Settings.THEME_ACCENT.get());
        if (now >= 0) {
            int mx = left + now * (width - 1) / 359;
            g.fill(mx - 1, y + 2, mx + 2, y + 16, CoreTokens.WHITE.argb());
            g.fill(mx, y + 3, mx + 1, y + 15, CoreTokens.BG.argb());
        }
    }
}
