package com.drtheory.companion.feature.droprates;

import com.drtheory.companion.core.text.Strip;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A Beta Vendor category page, read from the open container: the title "Weapons (1/1)", the "Return" arrow in slot 45, the
 * experience bottle "Item Level: N" in slot 47 and the nether star "Rarity: X" in slot 48. Anything else is not a page.
 *
 * @param name the category ("Weapons")
 * @param index the page number in the title
 * @param total the page count in the title
 * @param level the Item Level setting (the level the items are made at)
 * @param rarity the Rarity setting as the game names it ("RANDOM", "COMMON", ...)
 */
record Page(String name, int index, int total, int level, String rarity) {

    static final int RETURN_SLOT = 45;
    static final int LEVEL_SLOT = 47;
    static final int RARITY_SLOT = 48;
    static final String RANDOM = "RANDOM";

    private static final Pattern TITLE = Pattern.compile("^(.+?)\\s*\\((\\d+)/(\\d+)\\)$");
    private static final Pattern LEVEL = Pattern.compile("^Item Level:\\s*(\\d+)$");
    private static final Pattern RARITY = Pattern.compile("^Rarity:\\s*(.+?)$");

    /** The page the snapshot shows, or null when it is not a Beta Vendor category page. */
    static @Nullable Page detect(@Nullable Snapshot s) {
        if (s == null || s.slots().size() < 54) return null;
        Matcher t = TITLE.matcher(Strip.strip(s.title()).trim());
        if (!t.matches()) return null;
        if (!clean(s.slot(RETURN_SLOT)).equals("Return")) return null;
        SlotView lv = s.slot(LEVEL_SLOT);
        SlotView ra = s.slot(RARITY_SLOT);
        if (!lv.item().equals("experience_bottle") || !ra.item().equals("nether_star")) return null;
        Matcher l = LEVEL.matcher(clean(lv));
        Matcher r = RARITY.matcher(clean(ra));
        if (!l.matches() || !r.matches()) return null;
        try {
            return new Page(
                    t.group(1),
                    Integer.parseInt(t.group(2)),
                    Integer.parseInt(t.group(3)),
                    Integer.parseInt(l.group(1)),
                    r.group(1).toUpperCase(Locale.ROOT));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String clean(SlotView v) {
        return Strip.strip(v.name()).trim();
    }

    /** The tier of an item level: 1 to 20 is tier 1, 21 to 40 tier 2, up to 81 and above, tier 5. */
    static int tier(int level) {
        return Math.max(1, Math.min(5, (level - 1) / 20 + 1));
    }

    /** The lowest level of a tier. */
    static int tierLow(int tier) {
        return (tier - 1) * 20 + 1;
    }

    /** The highest level of a tier (tier 5 has no top). */
    static int tierHigh(int tier) {
        return tier >= 5 ? Integer.MAX_VALUE : tier * 20;
    }

    int tier() {
        return tier(level);
    }

    boolean random() {
        return RANDOM.equals(rarity);
    }

    /** The page as the title shows it: "Weapons (1/1)". */
    String title() {
        return name + " (" + index + "/" + total + ")";
    }
}
