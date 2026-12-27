package com.drtheory.companion.feature.wiki.model;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import java.util.List;

/**
 * One line on the right of the wiki: a heading, text, a place with a Mark button, a gap or an item with an icon. chip =
 * tablet badge(s) before the Mark button.
 */
public record WikiLine(
        int kind, String text, String sub, WorldCatalog.Place place, List<String> chip, String icon, WikiTip tip) {
    public WikiLine(int kind, String text, String sub, WorldCatalog.Place place, List<String> chip, String icon) {
        this(kind, text, sub, place, chip, icon, null);
    }

    public static final int HEAD = 0, TEXT = 1, PLACE = 2, GAP = 3, ITEM = 4, ROW = 5;

    public WikiLine(int kind, String text, String sub, WorldCatalog.Place place) {
        this(kind, text, sub, place, null, null, null);
    }

    public WikiLine(int kind, String text, String sub, WorldCatalog.Place place, List<String> chip) {
        this(kind, text, sub, place, chip, null, null);
    }

    public static WikiLine head(String text) {
        return new WikiLine(HEAD, text, null, null);
    }

    public static WikiLine text(String text) {
        return new WikiLine(TEXT, text, null, null);
    }

    /** A table row of a name and two value columns (the chips): the Item Ranges tab's first-level and last-level values. */
    public static WikiLine row(String name, String first, String last) {
        return new WikiLine(ROW, name, null, null, List.of(first, last), null, null);
    }

    /** This line with {@code t} as the item tooltip shown when the mouse is over it. */
    public WikiLine withTip(WikiTip t) {
        return new WikiLine(kind, text, sub, place, chip, icon, t);
    }

    public static WikiLine gap() {
        return new WikiLine(GAP, null, null, null);
    }

    /** The row height in pixels. */
    public int height() {
        return switch (kind) {
            case PLACE -> sub != null ? 21 : 12;
            case ITEM -> 19;
            case GAP -> 5;
            case HEAD -> 12;
            default -> 11;
        };
    }
}
