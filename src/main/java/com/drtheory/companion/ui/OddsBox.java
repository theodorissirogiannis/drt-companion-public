package com.drtheory.companion.ui;

import static com.drtheory.companion.ui.PanelDraw.PAD;
import static com.drtheory.companion.ui.PanelDraw.small;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Strip;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The odds box beside a module panel (Weaponsmith's "AUGMENT ODDS", the inventory's "ORBING ODDS"): a title, then rows of
 * {@code {left, right}} (right null = a heading or free text) at {@link #SCALE}, {@link #ROW_H} px apart, and the row builders both
 * modules use for their sets (rule text, set header, target prefix, "Average" / "90% sure by" with gems).
 */
public final class OddsBox {

    /** Box width and the gap to the screen it sits beside. */
    public static final int W = 170, GAP = 6, SCREEN_W = 176;

    /**
     * The x of the box on the side of the container screen opposite the panel (the panel is right of the container when
     * {@code panelX > left}), or -1 when there is no room.
     */
    public static int x(int screenWidth, int left, int panelX) {
        int x = panelX > left ? left - W - GAP : left + SCREEN_W + GAP;
        return x < 4 || x + W > screenWidth - 4 ? -1 : x;
    }

    /** Draws the box at {@code x}, centred vertically on a screen {@code screenHeight} tall. */
    public static void draw(
            GuiGraphicsExtractor g, Font font, int x, int screenHeight, String title, List<String[]> rows) {
        int h = 17 + rows.size() * ROW_H + 4, y = Math.max(4, (screenHeight - h) / 2);
        g.fill(x, y, x + W, y + h, Theme.BG);
        g.fill(x, y, x + 2, y + h, Theme.ACCENT);
        g.text(font, "§l" + title, x + PAD + 2, y + 5, 0xFFFFFFFF, true);
        int yy = y + 17;
        for (String[] row : rows) {
            String left = light(row[0]), right = light(row[1]);
            if (right == null) {
                PanelDraw.fitLabel(g, font, left, x + PAD + 2, yy, W - 2 * PAD - 4, SCALE);
            } else {
                int rw = Math.min((int) Math.ceil(font.width(Strip.strip(right)) * SCALE), (W - 2 * PAD) * 3 / 5);
                PanelDraw.fitLabel(g, font, left, x + PAD + 2, yy, W - 2 * PAD - 8 - rw, SCALE);
                small(g, font, right, x + W - PAD - rw, yy, SCALE);
            }
            yy += ROW_H;
        }
    }

    /** The rows' text size and spacing: 0.8 and 10 px (readable). */
    static final float SCALE = 0.8F;

    static final int ROW_H = 10;

    /** Dark grey (§8) is unreadable on the box: drawn as light grey. */
    static String light(String s) {
        return s == null ? null : s.replace("§8", "§7");
    }

    /** A section heading in small caps style: "§7§lYOUR SETS", with an optional dim tail. */
    public static String[] section(String title, String tail) {
        return new String[] {"§7§l" + title + (tail == null ? "" : " §r§8" + tail), null};
    }

    /** How a set reads: "1 target", "any 1 of 3", "all 2 required", "1 required + 1 of 2". */
    public static String ruleText(int targets, int red) {
        if (red == 0)
            return targets == 1
                    ? Lang.get("drtcompanion.oddsBox.1Target")
                    : Lang.get("drtcompanion.oddsBox.any1Of") + targets;
        if (red == targets || targets - red == 1)
            return targets == 1
                    ? "required"
                    : Lang.get("drtcompanion.oddsBox.all") + targets + Lang.get("drtcompanion.oddsBox.required");
        return red + Lang.get("drtcompanion.oddsBox.required1Of") + (targets - red);
    }

    /** The set's heading row: "Set 2 · any 1 of 3" and its chance. */
    public static String[] setRow(int index, boolean active, int targets, int red, String chance) {
        return new String[] {
            (active ? "§b§l" : "§f§l") + Lang.get("drtcompanion.oddsBox.set") + (index + 1) + " §r§7· "
                    + ruleText(targets, red),
            "§f§l" + chance
        };
    }

    /** A target row's left side: red square, "or" diamond when it is one of several alternatives, or a plain square. */
    public static String targetLabel(boolean red, boolean either, String label) {
        return (red ? "§c■ " : either ? "§9◆ " : "§8■ ") + "§f" + label + (either ? " §8or" : "");
    }

    /** Whether a non-red row of a set is one of several alternatives ("or"). */
    public static boolean isEither(int targets, int red, boolean isRed) {
        return red > 0 && !isRed && targets - red > 1;
    }

    /** The "any set" row. */
    public static String[] anySetRow(String chance) {
        return new String[] {Lang.get("drtcompanion.oddsBox.anySetFirstOne"), "§a§l" + chance};
    }

    /**
     * "Average N unit" and "90% sure by N unit" rows; with {@code unitCost > 0} each also shows its gems. {@code p} is the
     * chance per try; an impossible set shows a red note.
     */
    public static void expect(List<String[]> rows, double p, long unitCost, String unit, long n90) {
        if (p <= 0) {
            rows.add(new String[] {Lang.get("drtcompanion.oddsBox.canTRollOn"), null});
            return;
        }
        long avg = Math.max(1, Math.round(1 / p));
        rows.add(new String[] {Lang.get("drtcompanion.oddsBox.average"), count(avg, unit, unitCost)});
        rows.add(new String[] {Lang.get("drtcompanion.oddsBox.90SureBy"), count(n90, unit, unitCost)});
    }

    private static String count(long n, String unit, long unitCost) {
        return "§f" + String.format("%,d", n) + " " + unit + (unitCost > 0 ? " §a" + gems(n * unitCost) : "");
    }

    /** "1,950G", "21.3k G", "3.20M G". */
    public static String gems(long g) {
        if (g >= 1_000_000) return String.format("%.2fM G", g / 1e6);
        if (g >= 100_000) return String.format("%.0fk G", g / 1e3);
        return String.format("%,dG", g);
    }

    private OddsBox() {}
}
