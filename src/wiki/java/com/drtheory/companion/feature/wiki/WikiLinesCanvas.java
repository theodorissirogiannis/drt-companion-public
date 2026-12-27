package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.wiki.model.WikiLine;
import com.drtheory.companion.feature.wiki.model.WikiTip;
import com.drtheory.companion.platform.item.ItemIcons;
import com.drtheory.companion.platform.item.TipStacks;
import com.drtheory.companion.platform.wiki.WikiEnv;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.ScaledText;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The lines on the right of the wiki drawn into one canvas (headings, text, items with icons, places with their tablet badges and Mark
 * button, table rows), and where a click lands on a Mark button. The canvas is as high as the lines, inside the screen's scroll region.
 */
final class WikiLinesCanvas {

    /** The Mark button's width and height, and the top margin of the lines. */
    static final int BUTTON_W = 52, BUTTON_H = 14, TOP = 3;

    private static final Map<WikiTip, ItemStack> TIPS = new HashMap<>();

    private WikiLinesCanvas() {}

    /** The game tooltip of {@code tip}: the piece's icon item named and lored with its stats, in DR's Mythic or Red Mythic frame. */
    static ItemStack stackOf(WikiTip tip) {
        return TIPS.computeIfAbsent(tip, t -> TipStacks.of(t.icon(), t.name(), t.lines(), t.style()));
    }

    /** The canvas height of {@code lines}. */
    static int height(List<WikiLine> lines) {
        int total = TOP + 3;
        for (WikiLine l : lines) total += l.height();
        return total;
    }

    private static Component c(String s) {
        return Component.literal(s);
    }

    private static void text(Painter p, String s, int x, int y, ColourToken token) {
        p.text(c(s), x, y, token, false);
    }

    /** Draws the lines {@code w} wide; the mouse is canvas-local or {@code CanvasDraw.OUTSIDE}. */
    static void draw(Painter p, int w, List<WikiLine> lines, WikiEnv host, int mx, int my) {
        int y = TOP;
        for (WikiLine l : lines) {
            int h = l.height();
            if (l.tip() != null && mx >= 0 && mx < w && my >= y && my < y + h) p.stackTooltip(stackOf(l.tip()), mx, my);
            switch (l.kind()) {
                case WikiLine.HEAD -> ScaledText.text(p, "§l" + l.text(), 6, y + 2, CoreTokens.FAINT, false);
                case WikiLine.TEXT -> {
                    if (l.text().startsWith("      ")) ScaledText.text(p, l.text(), 6, y + 1, CoreTokens.VALUE, false);
                    else text(p, FitText.cut(p, l.text(), w - 12, 1f), 6, y + 1, CoreTokens.WHITE);
                }
                case WikiLine.ITEM -> {
                    int tx = 6;
                    if (l.icon() != null) {
                        ScaledText.icon(p, ItemIcons.of(l.icon()), 14, y + 1, 1F);
                        tx = 34;
                    }
                    text(p, l.text(), tx, y + 1, CoreTokens.WHITE);
                    ScaledText.text(p, l.sub(), tx, y + 10, CoreTokens.MUTED, false);
                }
                case WikiLine.PLACE -> place(p, w, l, y, host, mx, my);
                case WikiLine.ROW -> {
                    int avail = w - 12, nameW = Math.min(avail / 3, 120), colW = (avail - nameW) / 2;
                    text(p, FitText.cut(p, l.text(), nameW - 4, 1f), 6, y + 1, CoreTokens.WHITE);
                    for (int i = 0; i < 2; i++)
                        text(
                                p,
                                FitText.cut(p, l.chip().get(i), colW - 4, 1f),
                                6 + nameW + i * colW,
                                y + 1,
                                CoreTokens.WHITE);
                }
                default -> {}
            }
            y += h;
        }
    }

    private static void place(Painter p, int w, WikiLine l, int y, WikiEnv host, int mx, int my) {
        int h = l.height();
        if (mx >= 0 && mx < w && my >= y && my < y + h) p.fill(0, y, w, h - 1, CoreTokens.HOVER);
        int tw = w - 16 - BUTTON_W;
        if (l.chip() != null && !l.chip().isEmpty())
            tw -= chips(p, l.chip(), w - 6 - BUTTON_W - 6, y + (h - 12) / 2) + 6;
        text(p, FitText.cut(p, l.text(), tw, 1f), 6, y + 2, CoreTokens.WHITE);
        if (l.sub() != null)
            ScaledText.text(
                    p, FitText.cut(p, l.sub(), (int) (tw / ScaledText.TEXT), 1f), 6, y + 12, CoreTokens.MUTED, false);
        boolean marked = host.isMarked(l.place());
        int bx = buttonX(w), by = y + (h - BUTTON_H) / 2;
        boolean over = mx >= bx && mx < bx + BUTTON_W && my >= by && my < by + BUTTON_H;
        p.fill(bx, by, BUTTON_W, BUTTON_H, marked ? WikiTokens.MARKED : over ? CoreTokens.SLATE_HOVER : CoreTokens.ROW);
        p.fill(
                bx,
                by,
                2,
                BUTTON_H,
                com.drtheory.companion.api.v0.ui.DataPalettes.tier(l.place().tier()));
        Component label =
                c(marked ? Lang.get("drtcompanion.wikiScreen.marked") : Lang.get("drtcompanion.wikiScreen.mark"));
        p.text(
                label,
                bx + (BUTTON_W - p.width(label)) / 2 + 1,
                by + 3,
                marked ? CoreTokens.ON : CoreTokens.TEXT,
                false);
    }

    private static int buttonX(int w) {
        return w - 6 - BUTTON_W;
    }

    /** Tablet badges right-aligned ending at {@code right}: a gold-framed pill with the tablet's name. Returns their width. */
    private static int chips(Painter p, List<String> names, int right, int y) {
        int x = right;
        for (int i = names.size() - 1; i >= 0; i--) {
            Component label = c("❖ " + names.get(i));
            int w = p.width(label) + 8;
            x -= w;
            p.fill(x, y, w, 12, WikiTokens.CHIP_EDGE);
            p.fill(x + 1, y + 1, w - 2, 10, WikiTokens.CHIP_FILL);
            p.text(label, x + 4, y + 2, WikiTokens.CHIP_TEXT, false);
            x -= 3;
        }
        return right - x;
    }

    /** The place whose Mark button is at the canvas-local point, or null. */
    static WorldCatalog.@Nullable Place markAt(List<WikiLine> lines, int w, double x, double y) {
        int top = TOP;
        for (WikiLine l : lines) {
            int h = l.height();
            if (l.kind() == WikiLine.PLACE) {
                int bx = buttonX(w), by = top + (h - BUTTON_H) / 2;
                if (x >= bx && x < bx + BUTTON_W && y >= by && y < by + BUTTON_H) return l.place();
            }
            top += h;
        }
        return null;
    }
}
