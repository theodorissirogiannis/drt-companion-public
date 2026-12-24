package com.drtheory.companion.feature.hud;

import java.util.List;

/**
 * The rows of the durability column left of the player frame, top to bottom: the item in hotbar slot 1 (usually the weapon),
 * helmet, chestplate, leggings, boots and the off-hand crossbow. The column is bottom-aligned with the slot row and every row
 * has a fixed place (a row without durability leaves its space blank, as before), so adding the first row grows it upwards
 * and leaves the others where they were. Pure.
 */
public final class GearRows {

    public enum Row {
        HOTBAR_1,
        HEAD,
        CHEST,
        LEGS,
        FEET,
        OFFHAND
    }

    public static final List<Row> ORDER = List.of(Row.values());

    /** The top of the column when its bottom is {@code bottom}. */
    public static int top(int bottom, int rowH) {
        return bottom - ORDER.size() * rowH;
    }

    /** The y of row {@code r} in a column whose bottom is {@code bottom}. */
    public static int y(int bottom, int rowH, Row r) {
        return top(bottom, rowH) + r.ordinal() * rowH;
    }

    /** Whether a row is drawn for an item with this durability fraction (negative = no durability, e.g. an empty slot). */
    public static boolean shows(float durability) {
        return durability >= 0F;
    }

    private GearRows() {}
}
