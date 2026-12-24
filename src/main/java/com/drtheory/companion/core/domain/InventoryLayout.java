package com.drtheory.companion.core.domain;

/**
 * Where the slots of the player inventory screen sit (pure positions, relative to the screen's top-left corner). The vanilla
 * layout is 176x166 with the crafting grid beside the model; the restyled one has no crafting: DR's five menu items (the result
 * slot 0 and the grid slots 1 to 4) stand in one framed column right of the player model, the off-hand sits under the armour
 * column, the space the crafting grid left holds the side panels' collapsed tabs ({@link #tabsArea}), and the main and hotbar
 * rows are moved down to make room (the image grows to {@link #HEIGHT}). Only positions move:
 * slot numbers, and so the clicks the server sees, are the vanilla ones.
 *
 * <pre>
 *  armour  model     menu   tabs
 *  [5]   +--------+    [0]   [>> ORBING    ]
 *  [6]   |        |    [1]   [>> SHOPPING  ]
 *  [7]   | model  |    [2]   [>> PROTECTION]
 *  [8]   |        |    [3]
 *  [45]  +--------+    [4]
 *  ---------------------------------
 *  [9..35] main rows, [36..44] hotbar
 * </pre>
 */
public final class InventoryLayout {

    /** A slot's top-left pixel (the item's 16x16 box). */
    public record Pos(int x, int y) {}

    /** The screen's width, the same as vanilla. */
    public static final int WIDTH = 176;

    /** The vanilla height. */
    public static final int VANILLA_HEIGHT = 166;

    /** How far the main and hotbar rows move down. */
    public static final int SHIFT = 28;

    /** The restyled height: the vanilla one plus {@link #SHIFT}. */
    public static final int HEIGHT = VANILLA_HEIGHT + SHIFT;

    /** The slots' pitch. */
    public static final int STEP = 18;

    /** The x of the menu column's slots: right of the model's frame (which ends at x 77). */
    public static final int COLUMN_X = 82;

    /** The y of the first slot of the armour column, the menu column and the main rows' section top. */
    public static final int TOP = 8;

    /** How far the model is moved down so it stays centred between the columns. */
    public static final int MODEL_SHIFT = 9;

    /** The slot count of the inventory menu. */
    public static final int SLOTS = 46;

    private InventoryLayout() {}

    /** The vanilla position of slot {@code index} of the inventory menu, or null for a number outside 0 to 45. */
    public static Pos vanilla(int index) {
        if (index == 0) return new Pos(154, 28);
        if (index >= 1 && index <= 4) return new Pos(98 + ((index - 1) % 2) * STEP, 18 + ((index - 1) / 2) * STEP);
        if (index >= 5 && index <= 8) return new Pos(8, 8 + (index - 5) * STEP);
        if (index >= 9 && index <= 35) return new Pos(8 + ((index - 9) % 9) * STEP, 84 + ((index - 9) / 9) * STEP);
        if (index >= 36 && index <= 44) return new Pos(8 + (index - 36) * STEP, 142);
        if (index == 45) return new Pos(77, 62);
        return null;
    }

    /** The restyled position of slot {@code index}, or null for a number outside 0 to 45. */
    public static Pos restyled(int index) {
        Pos v = vanilla(index);
        if (v == null) return null;
        if (index <= 4) return new Pos(COLUMN_X, TOP + index * STEP);
        if (index == 45) return new Pos(8, TOP + 4 * STEP);
        if (index >= 9) return new Pos(v.x(), v.y() + SHIFT);
        return v;
    }

    /** The position of slot {@code index} in the restyled layout, or the vanilla one. */
    public static Pos of(int index, boolean restyled) {
        return restyled ? restyled(index) : vanilla(index);
    }

    /** The image height of the restyled or the vanilla layout. */
    public static int height(boolean restyled) {
        return restyled ? HEIGHT : VANILLA_HEIGHT;
    }

    /** The frame round the menu column: {x, y, w, h}. */
    public static int[] columnFrame() {
        return new int[] {COLUMN_X - 3, TOP - 3, STEP + 4, 5 * STEP + 4};
    }

    /** The frame behind the player model: {x, y, w, h} (the vanilla box 26..75 by 8..78, grown to the columns' height). */
    public static int[] modelFrame() {
        return new int[] {25, TOP - 1, 52, 5 * STEP + 1};
    }

    /** The area right of the menu column for the side panels' collapsed tabs: {x, y, w, h}, inside the image with a 4 px margin. */
    public static int[] tabsArea() {
        int x = COLUMN_X + STEP + 10;
        return new int[] {x, TOP - 3, WIDTH - 4 - x, separatorY() - 4 - (TOP - 3)};
    }

    /** The y of the line that separates the top section from the player's rows. */
    public static int separatorY() {
        return TOP + 5 * STEP + 8;
    }
}
