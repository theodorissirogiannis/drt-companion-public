package com.drtheory.companion.feature.smith;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How Dungeon Realms' dialog screens read (captured 2026-12-03, debug dialogs.jsonl): the Weaponsmith, Armorsmith and Enchanter are server
 * dialogs (a vanilla notice dialog) whose one body is text drawn with DR's own fonts; the tabs, the item picks and the buttons are pieces of
 * that text with a custom click ({@code dr:dialog}, payload {@code {dr_click:"<dialog>:<index>"}}) and a hover that names them, ending in
 * a verb line after DR's click glyph: "… to augment", "… to imprint", "… to work on it", "… to show it". The index depends on how many items
 * are listed, so a button is found by its hover, never by number. The picked item is the one shown with a {@code show_item} hover (all its
 * components: dupe, augmentations, lore). Pure.
 */
public final class DrDialogs {

    /** What a clickable piece of a DR dialog does. */
    public enum Kind {
        /** A tab ("Upgrades", "Augment", "Imprint": shows another page). */
        TAB,
        /** One of the player's items ("… to work on it"). */
        PICK,
        /** The smiths' "Augment for N gems". */
        AUGMENT,
        /** The Enchanter's "Imprint for N gems" (imprints a random stat). */
        IMPRINT,
        /** The Enchanter's "Remove Imprint". */
        REMOVE_IMPRINT,
        OTHER;

        /** Whether the action changes the picked item (what Protection refuses on a protected item). */
        public boolean modifiesItem() {
            return this == AUGMENT || this == IMPRINT || this == REMOVE_IMPRINT;
        }
    }

    public static final String WEAPONSMITH = "Weaponsmith", ARMORSMITH = "Armorsmith", ENCHANTER = "Enchanter";

    private static final Pattern COST = Pattern.compile("(?i)\\b(augment|imprint) for ([\\d,]+) gems?");
    private static final Pattern BUFF = Pattern.compile("(?i)orb of (divinity|reforging) buff.*?now (\\d+)% minimum");
    private static final Pattern CLICK = Pattern.compile("dr_click:\"?([0-9]+:[0-9]+)\"?");

    /** The kind of a clickable from its hover text (lines joined with "\n"). */
    public static Kind kindOf(String hover) {
        if (hover == null) return Kind.OTHER;
        String h = hover.toLowerCase(Locale.ROOT);
        String first = h.split("\n", 2)[0].trim();
        if (first.startsWith("remove imprint") || h.contains("to remove")) return Kind.REMOVE_IMPRINT;
        if (h.contains("to augment")) return Kind.AUGMENT;
        if (h.contains("to imprint")) return Kind.IMPRINT;
        if (h.contains("to work on it")) return Kind.PICK;
        if (h.contains("to show")) return Kind.TAB;
        return Kind.OTHER;
    }

    public static boolean isSmith(String title) {
        String t = title == null ? "" : title.trim();
        return t.equals(WEAPONSMITH) || t.equals(ARMORSMITH);
    }

    public static boolean isEnchanter(String title) {
        return title != null && title.trim().equals(ENCHANTER);
    }

    /** The gems an "Augment for 150 gems" / "Imprint for 750 gems" in the visible text costs, or 0. */
    public static long cost(String visible) {
        if (visible == null) return 0;
        Matcher m = COST.matcher(visible);
        return m.find() ? Long.parseLong(m.group(2).replace(",", "")) : 0;
    }

    private static final Pattern AUGMENT_COST = Pattern.compile("(?i)augment for ([\\d,]+) gems?");

    /** The gems an "Augment for 150 gems" in the visible text costs (an Imprint's price is not it), or 0. */
    public static long augmentCost(String visible) {
        if (visible == null) return 0;
        Matcher m = AUGMENT_COST.matcher(visible);
        return m.find() ? Long.parseLong(m.group(1).replace(",", "")) : 0;
    }

    /** The Enchanter's Upgrades page: "Orb of Divinity Buff … Now 30% Minimum" → {"divinity": 30, "reforging": 30}. */
    public static Map<String, Integer> buffs(String visible) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (visible == null) return out;
        Matcher m = BUFF.matcher(visible.replace('\n', ' '));
        while (m.find()) out.put(m.group(1).toLowerCase(Locale.ROOT), Integer.parseInt(m.group(2)));
        return out;
    }

    /** "13257:6" from a click payload as the game prints it ({@code {dr_click:"13257:6"}}), or null. */
    public static String clickKey(String payload) {
        if (payload == null) return null;
        Matcher m = CLICK.matcher(payload);
        return m.find() ? m.group(1) : null;
    }

    /** Text without DR's private-use glyphs (frames, spacers, the click glyph). */
    public static String visible(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        s.codePoints().filter(c -> c < 0xE000 || c > 0xF8FF).forEach(b::appendCodePoint);
        return b.toString();
    }

    private DrDialogs() {}
}
