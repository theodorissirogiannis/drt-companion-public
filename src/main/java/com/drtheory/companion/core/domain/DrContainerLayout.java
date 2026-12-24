package com.drtheory.companion.core.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What DR draws inside its custom 9x6 windows, from the title's resource-pack glyphs (pure; slot numbers are the container's,
 * row 0 = slots 0..8):
 * <ul>
 *   <li>{@link Kind#STORAGE} (bank, collection bin, "Tab N", scrap gear, exchange trinkets; the title art starts {@code F200 F000 F201}):
 *       slots 0..3 are tabs only when the title has {@code F208/F209} markers (scrap gear and trinkets have none), 4..6 are empty, 7 and 8 are option buttons, rows 1..5 are the grid (a well on every slot). The current tab is the
 *       position of {@code F209} among the four {@code F208/F209} markers.</li>
 *   <li>{@link Kind#MERCHANT} (merchant, consumables; the art starts {@code F204 F000 F205}):
 *       slots 0..4 are the five tier tabs, 7 and 8 are option buttons, row 1 is empty, rows 2..5 are the trades: the left block
 *       (columns 0..3) is what you get, the right block (columns 5..8) the price, a well only where a slot holds an item. The
 *       current tab is the "Tier N" of the title; a title with no tier has none raised.</li>
 * </ul>
 * <p>
 * {@link Kind#CONSUMABLES} (the merchant art with a "Consumables" title) is the bank's row 0 (slot 3, the stone, is the raised
 * tab) and, across the line under row 2, the five tier tabs in slots 20..24 (the current one from "Tier N"); rows 2..5 are the
 * items, a well only where a slot holds one. A {@link Kind#MERCHANT} or consumables window has an empty row 1: the skin moves the rows below
 * it up ({@link #compactRows}).
 * <p>
 * Anything else is {@link Kind#PLAIN}: a well on every slot.
 *
 * <pre>
 *  STORAGE                          MERCHANT
 *  [T][T][T][T] .  .  . [o][o]      [1][2][3][4][5] .  . [o][o]
 *  ----------------------------     ----------------------------
 *  [ ][ ][ ][ ][ ][ ][ ][ ][ ]       .  .  .  .  .  .  .  .  .
 *  ... rows 1..5 all wells          [w][w][ ][ ] | [w][ ][ ][ ]   wells only where filled
 * </pre>
 */
public final class DrContainerLayout {

    /** Which DR window the title describes. */
    public enum Kind {
        PLAIN,
        STORAGE,
        MERCHANT,
        CONSUMABLES
    }

    /** What a slot is drawn as. */
    public enum Role {
        /** A tab (of row 0, or the tier tabs of the consumables). */
        TAB,
        /** One of the two option buttons at the right of row 0. */
        OPTION,
        /** Part of the grid or trades: a well (always, or only when filled). */
        CELL,
        /** Nothing is drawn behind it. */
        NONE
    }

    /** The slots of the 9x6 container; the player's rows follow. */
    public static final int SLOTS = 54;

    /** The columns of the 9x6 container. */
    public static final int GRID_COLUMNS = 9;

    /** The tab count of {@link Kind#STORAGE}. */
    public static final int STORAGE_TABS = 4;

    /** The tab count of {@link Kind#MERCHANT} (T1..T5). */
    public static final int MERCHANT_TABS = 5;

    private static final String STORAGE_ART = "\uF200\uF000\uF201";
    private static final String MERCHANT_ART = "\uF204\uF000\uF205";
    private static final char MARKER = '\uF208';
    private static final char CURRENT = '\uF209';
    private static final Pattern TIER = Pattern.compile("Tier\\s*([1-5])");
    /** The first slot of the consumables' tier tabs. */
    public static final int TIER_TAB_FIRST = 20;

    /** The consumables' row 0 tab that stands for the consumables (the stone). */
    public static final int CONSUMABLES_BANK_TAB = 3;

    /** The rows a merchant window loses (its empty row 1), in pixels. */
    public static final int COMPACT_SHIFT = 18;

    private static final String CONSUMABLES = "Consumables";
    private static final DrContainerLayout PLAIN = new DrContainerLayout(Kind.PLAIN, -1, false);

    private final Kind kind;
    private final int current;
    private final boolean tabs;

    private DrContainerLayout(Kind kind, int current, boolean tabs) {
        this.kind = kind;
        this.current = current;
        this.tabs = tabs;
    }

    /** The layout of the window titled {@code title} (the raw string, glyphs included). */
    public static DrContainerLayout of(String title) {
        if (title == null) return PLAIN;
        if (title.contains(STORAGE_ART))
            return new DrContainerLayout(
                    Kind.STORAGE, storageCurrent(title), title.indexOf(MARKER) >= 0 || title.indexOf(CURRENT) >= 0);
        if (title.contains(MERCHANT_ART))
            return new DrContainerLayout(
                    title.contains(CONSUMABLES) ? Kind.CONSUMABLES : Kind.MERCHANT, merchantCurrent(title), true);
        return PLAIN;
    }

    /** The plain layout (a well on every slot). */
    public static DrContainerLayout plain() {
        return PLAIN;
    }

    private static int storageCurrent(String title) {
        int marker = 0;
        for (int i = 0; i < title.length(); i++) {
            char c = title.charAt(i);
            if (c != MARKER && c != CURRENT) continue;
            if (c == CURRENT) return marker < STORAGE_TABS ? marker : -1;
            marker++;
        }
        return -1;
    }

    private static int merchantCurrent(String title) {
        Matcher m = TIER.matcher(title);
        return m.find() ? Integer.parseInt(m.group(1)) - 1 : -1;
    }

    public Kind kind() {
        return kind;
    }

    /** The raised tab (0-based) of the tab row that names it (the bank's, or the merchant's / consumables' tiers), or -1 for none. */
    public int currentTab() {
        return current;
    }

    /** How many tabs row 0 holds: the merchant's tier tabs exist only when the title names a tier. */
    public int tabCount() {
        return switch (kind) {
            case STORAGE -> tabs ? STORAGE_TABS : 0;
            case CONSUMABLES -> STORAGE_TABS;
            case MERCHANT -> current >= 0 ? MERCHANT_TABS : 0;
            case PLAIN -> 0;
        };
    }

    /** The merchant's tier tab {@code index} (0-based); {@link Tier#NONE} elsewhere. */
    public Tier tabTier(int index) {
        return kind == Kind.MERCHANT && current >= 0 ? Tier.of(index + 1) : Tier.NONE;
    }

    /** The tier a TAB slot stands for: a merchant's row 0 tab, a consumables' tier tab; {@link Tier#NONE} for the bank's tabs. */
    public Tier slotTier(int slot) {
        if (kind == Kind.MERCHANT && slot >= 0 && slot < MERCHANT_TABS) return tabTier(slot);
        if (kind == Kind.CONSUMABLES && isTierTab(slot)) return Tier.of(slot - TIER_TAB_FIRST + 1);
        return Tier.NONE;
    }

    /** Whether TAB slot {@code slot} is the raised one of its tab row. */
    public boolean currentSlot(int slot) {
        return switch (kind) {
            case STORAGE, MERCHANT -> slot == current;
            case CONSUMABLES -> isTierTab(slot) ? slot - TIER_TAB_FIRST == current : slot == CONSUMABLES_BANK_TAB;
            case PLAIN -> false;
        };
    }

    private boolean isTierTab(int slot) {
        return kind == Kind.CONSUMABLES && slot >= TIER_TAB_FIRST && slot < TIER_TAB_FIRST + MERCHANT_TABS;
    }

    /**
     * Whether the empty row 1 is left out: the rows from 2 on move up by {@link #COMPACT_SHIFT} and the image shrinks by it. A
     * merchant with tier tabs and the consumables (tier tabs in row 2): the trinkets and scrap gear windows use row 1 for slots.
     */
    public boolean compactRows() {
        return kind == Kind.CONSUMABLES || (kind == Kind.MERCHANT && current >= 0);
    }

    /** The rows a line runs under (row 0; for the consumables also row 2, under the tier tabs), in the container's slot rows. */
    public int[] lineRows() {
        return switch (kind) {
            case PLAIN -> new int[0];
            case CONSUMABLES -> new int[] {0, 2};
            default -> new int[] {0};
        };
    }

    /** The column the line under row {@code row} is open at (the raised tab), or -1 for a closed line. */
    public int lineOpenColumn(int row) {
        if (row == 0) return kind == Kind.CONSUMABLES ? CONSUMABLES_BANK_TAB : current;
        return row == 2 && kind == Kind.CONSUMABLES && current >= 0 ? TIER_TAB_FIRST - 2 * GRID_COLUMNS + current : -1;
    }

    /** What container slot {@code slot} is drawn as; slots of the player's rows (54 and up) are plain cells. */
    public Role role(int slot) {
        if (kind == Kind.PLAIN || slot < 0 || slot >= SLOTS) return Role.CELL;
        int row = slot / 9, col = slot % 9;
        if (row == 0) {
            if (col < tabCount()) return Role.TAB;
            return col >= 7 ? Role.OPTION : Role.NONE;
        }
        if (kind == Kind.CONSUMABLES && row == 1) return Role.NONE;
        if (isTierTab(slot)) return Role.TAB;
        return Role.CELL;
    }

    /** Whether slot {@code slot}, holding an item or not, gets a well. */
    public boolean well(int slot, boolean filled) {
        if (role(slot) != Role.CELL) return false;
        if ((kind == Kind.MERCHANT || kind == Kind.CONSUMABLES) && slot < SLOTS) return filled;
        return true;
    }

    /** Whether a line runs under the tab rows ({@link #lineRows}), open under the raised tab. */
    public boolean tabLine() {
        return kind != Kind.PLAIN;
    }

    /** Whether a vertical divider runs between the two trade blocks (column 4, rows 2..5). */
    public boolean tradeDivider() {
        return kind == Kind.MERCHANT;
    }
}
