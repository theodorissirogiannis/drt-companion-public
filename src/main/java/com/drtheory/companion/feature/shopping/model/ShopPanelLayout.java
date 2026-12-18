package com.drtheory.companion.feature.shopping.model;

import static com.drtheory.companion.ui.PanelDraw.ROW;

import com.drtheory.companion.feature.shopping.ShopCatalog;
import com.drtheory.companion.feature.shopping.ShopCategory;
import com.drtheory.companion.feature.shopping.ShopKinds;

/** The Shopping panel's heights and chip geometry (pure): the maths the panel needs before it draws a frame. */
public final class ShopPanelLayout {

    /** Height of a section heading, of a chip row, and the subtype count from which the search box shows. */
    public static final int SEC = 8, CHIP_ROW = 13, SEARCH_FROM = 12;

    /** Rows of the marks grid (Normal and the four marks in three columns). */
    public static final int MARK_ROWS = 2;

    /** Rows of the gear kinds grid, three columns. */
    public static int kindRows() {
        return (ShopKinds.GEAR.size() + 2) / 3;
    }

    /** One marker row's height. */
    public static final int MARK_ROW = 14;

    /** How many "Found in shops" markers the inventory list shows. */
    public static final int MARK_MAX = 6;

    private ShopPanelLayout() {}

    /** Whether the pointer is in the rectangle {@code x, y} of {@code w} by {@code h} (right and bottom excluded). */
    public static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** The subtype list's rows: what is left of the screen after the editor's other rows, between 3 and 8. */
    public static int subRows(int screenH, ShopCatalog.Group g) {
        int fixed = editHeight(g, 0);
        int avail = (screenH - 8 - fixed) / ROW;
        return Math.max(3, Math.min(8, avail));
    }

    /** The filter editor's height with {@code subRows} subtype rows; {@code g} is null before a category is picked. */
    public static int editHeight(ShopCatalog.Group g, int subRows) {
        int h = 17 + 11;
        if (g == null) return h + 40;
        if (!g.tiers().isEmpty()) h += SEC + CHIP_ROW;
        if (!g.rarities().isEmpty()) h += SEC + CHIP_ROW * ((g.rarities().size() + 2) / 3);
        if (ShopKinds.hasGearKind(g.category())) h += SEC + CHIP_ROW * kindRows();
        if (g.variants()) h += SEC + CHIP_ROW * MARK_ROWS + 2 * CHIP_ROW;
        if (g.category() == ShopCategory.FISH) h += 2 * (SEC + CHIP_ROW);
        if (!g.subtypes().isEmpty()) h += SEC + (g.subtypes().size() > SEARCH_FROM ? CHIP_ROW : 0) + subRows * ROW + 3;
        return h + CHIP_ROW + 17 + 4;
    }

    /** The editor's height on a screen {@code screenH} tall with {@code filtered} subtypes matching the search. */
    public static int editHeightFor(int screenH, ShopCatalog.Group g, int filtered) {
        return editHeight(g, g == null ? 0 : Math.min(subRows(screenH, g), Math.max(1, filtered)));
    }

    /** How many hit rows a shop screen's panel shows for {@code total} hits. */
    public static int hitRowsVisible(int screenH, int total) {
        int max = Math.max(2, (screenH - 80) / 19);
        return Math.max(1, Math.min(max, total));
    }

    /** The shop screen's panel height. */
    public static int shopHeight(int hitRows) {
        return 17 + 12 + hitRows * 19 + 16 + 4;
    }

    /** The inventory's flag-list page height. */
    public static int listHeight(int flags, int markers) {
        return 17 + 12 + Math.max(1, flags) * (ROW + 1) + 30 + markerHeight(markers);
    }

    /** The category picker's height for {@code categories} chips in two columns. */
    public static int categoryHeight(int categories) {
        return 17 + 14 + ((categories + 1) / 2) * 13 + 17;
    }

    /** The "Found in shops" section's height for {@code n} markers (0 when there are none). */
    public static int markerHeight(int n) {
        return n == 0 ? 0 : 14 + Math.min(n, MARK_MAX) * MARK_ROW + (n > MARK_MAX ? 9 : 0) + 4;
    }

    /** The width of each of {@code n} chips side by side in {@code inner} px with 2 px gaps. */
    public static int chipWidth(int inner, int n) {
        return (inner - (n - 1) * 2) / n;
    }

    /** The width of a chip in the rarity grid of three columns. */
    public static int rarityChipWidth(int inner) {
        return (inner - 4) / 3;
    }

    /** The width of a chip in the category picker's two columns, in a panel {@code panelW} wide with {@code pad}. */
    public static int categoryChipWidth(int panelW, int pad) {
        return (panelW - 2 * pad - 2) / 2;
    }
}
