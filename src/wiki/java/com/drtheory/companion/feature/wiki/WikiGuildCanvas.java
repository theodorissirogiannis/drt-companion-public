package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.wiki.model.WikiLine;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;

/**
 * The Guild overview in one canvas: the recommended upgrade path on the left, the tier's grid on the right, both scrolling together. Like the
 * webapp the grid is re-centred on the HQ, a building named by the path glows in its tier's colour and carries its build-order number
 * (green = new build, gold = upgrade), and a building's name is on its tile when the tile is big enough (hover for any).
 */
final class WikiGuildCanvas {

    static final int PATH_W = 176;

    private WikiGuildCanvas() {}

    private static int tileSize(WikiGuild.Grid gr, int w) {
        return Math.max(18, Math.min(26, (w - 8 - (PATH_W + 10)) / gr.cols()));
    }

    /** The canvas height for a tier whose path is {@code lines}, in a canvas {@code w} wide. */
    static int height(WikiGuild.Tier t, List<WikiLine> lines, int w) {
        int pathH = 0;
        for (WikiLine l : lines) pathH += l.height();
        WikiGuild.Grid gr = WikiGuild.grid(t);
        return Math.max(pathH, 14 + gr.rows() * tileSize(gr, w)) + 6;
    }

    /** The tooltip lines of a building: its name and tier, its place in the build order, its size. */
    static List<Component> tooltip(WikiGuild.Building b, WikiGuild.Order o, String action) {
        List<Component> tip = new ArrayList<>();
        tip.add(Component.literal(WikiGuild.display(b.name()) + " (T" + b.tier() + ")"));
        if (o != null)
            tip.add(Component.literal("§7#" + o.n() + " — "
                    + (action.equals("upgrade") ? "upgrade" : Lang.get("drtcompanion.wikiScreen.newBuild"))));
        tip.add(Component.literal("§7" + b.w() + "x" + b.h()));
        return tip;
    }

    static void draw(Painter p, int w, WikiGuild.Tier t, List<WikiLine> lines, int mx, int my) {
        int y = 3;
        for (WikiLine l : lines) {
            if (l.kind() == WikiLine.HEAD) ScaledText.text(p, "§l" + l.text(), 6, y + 2, CoreTokens.FAINT, false);
            else ScaledText.text(p, l.text(), 6, y + 1, CoreTokens.VALUE, false);
            y += l.height();
        }
        WikiGuild.Grid gr = WikiGuild.grid(t);
        int gx = PATH_W + 10, tile = tileSize(gr, w), gy0 = 3;
        ScaledText.text(
                p,
                Lang.get("drtcompanion.wikiScreen.tier") + t.tier() + Lang.get("drtcompanion.wikiScreen.layout"),
                gx,
                gy0 + 1,
                CoreTokens.FAINT,
                false);
        gy0 += 14;
        for (int r = 0; r < gr.rows(); r++)
            for (int c = 0; c < gr.cols(); c++)
                p.fill(gx + c * tile, gy0 + r * tile, tile - 1, tile - 1, WikiTokens.GRID_CELL);
        Map<String, WikiGuild.Order> order = WikiGuild.order(t);
        List<Component> tip = null;
        for (WikiGuild.Building b : t.buildings()) {
            if (b.name().equals("Storage")) continue; // a legacy placeholder for the real storage yards
            int bx = gx + (b.x() - gr.minX()) * tile, by = gy0 + (b.y() - gr.minY()) * tile;
            int bw = b.w() * tile - 1, bh = b.h() * tile - 1;
            WikiGuild.Kind kind = WikiGuild.kind(b.name());
            WikiGuild.Order o = kind == WikiGuild.Kind.ROAD ? null : order.get(WikiGuild.norm(b.name()));
            String action = o == null ? null : WikiGuild.actionOf(o, b.id());
            p.fill(bx, by, bw, bh, WikiTokens.tile(kind));
            p.outline(bx, by, bw, bh, o != null ? DataPalettes.tier(b.tier()) : CoreTokens.HOVER);
            Painter tilePainter = p.region(bx, by, bw, bh);
            tileName(tilePainter, b, bw, bh);
            if (o != null)
                ScaledText.text(
                        tilePainter, (action.equals("upgrade") ? "§e" : "§a") + o.n(), 2, 2, CoreTokens.VALUE, true);
            if (mx >= bx && mx < bx + bw && my >= by && my < by + bh) tip = tooltip(b, o, action);
        }
        if (tip != null) p.tooltip(tip, mx, my, null);
    }

    /** A tile's name only (small, wrapped to the tile). */
    private static void tileName(Painter p, WikiGuild.Building b, int bw, int bh) {
        String name = WikiGuild.display(b.name());
        int longest = 1;
        for (String word : name.split(" ")) longest = Math.max(longest, p.width(Component.literal(word)));
        float ns = Math.max(0.35F, Math.min(0.7F, (bw - 4) / (float) longest));
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        int maxW = (int) ((bw - 4) / ns);
        for (String word : name.split(" ")) {
            String next = row.length() == 0 ? word : row + " " + word;
            if (row.length() > 0 && p.width(Component.literal(next)) > maxW) {
                rows.add(row.toString());
                row = new StringBuilder(word);
            } else row = new StringBuilder(next);
        }
        if (row.length() > 0) rows.add(row.toString());
        int rowH = (int) Math.ceil(9 * ns);
        int y = Math.max(1, (bh - rows.size() * rowH) / 2);
        for (String r : rows) {
            int tw = (int) Math.ceil(p.width(Component.literal(r)) * ns);
            int x = (bw - tw) / 2;
            p.pushScale(x, y, ns);
            p.text(Component.literal(r), x, y, CoreTokens.WHITE, false);
            p.popScale();
            y += rowH;
        }
    }
}
