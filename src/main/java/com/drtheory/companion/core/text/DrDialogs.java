package com.drtheory.companion.core.text;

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

    /** The dialog patterns by name, for the pattern registry (guards and dump). */
    public static Map<String, Pattern> patterns() {
        Map<String, Pattern> m = new LinkedHashMap<>();
        m.put("cost", COST);
        m.put("buff", BUFF);
        m.put("click", CLICK);
        m.put("augment_cost", AUGMENT_COST);
        m.put("imprint_cost", IMPRINT_COST);
        return m;
    }

    public static final String WEAPONSMITH = "Weaponsmith", ARMORSMITH = "Armorsmith", ENCHANTER = "Enchanter";
    public static final String REPAIR = "Repair Item", WITHDRAW = "Withdraw Gems", GEM_NOTE = "Make a Gem Note";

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

    public static boolean isRepair(String title) {
        return title != null && title.trim().equals(REPAIR);
    }

    /** Withdraw Gems (gems from the bank) and Make a Gem Note (a note from the bank): both ask for an amount of gems. */
    public static boolean isWithdraw(String title) {
        return title != null && (title.trim().equals(WITHDRAW) || title.trim().equals(GEM_NOTE));
    }

    /** The title of the dialog that sets the gem price of an item in the player's shop. */
    public static final String PRICE = "Price";

    private static final String BUY_PREFIX = "Buy ";
    private static final Pattern BUY_MAX = Pattern.compile("(?i)\\b1\\s+to\\s+([\\d,]+)");

    /** The "Buy <item name>" dialog (one text input: how many). */
    public static boolean isBuy(String title) {
        String t = title == null ? "" : plain(title).trim();
        return t.length() > BUY_PREFIX.length() && t.startsWith(BUY_PREFIX);
    }

    /** The title of the Headhunter HQ Merchant's dialog: "Buy" alone ("How many? 1 to 100, at 3000 coins each."). */
    public static final String HEADHUNTER_BUY = "Buy";

    /** The Headhunter HQ Merchant's "Buy" dialog (no item in the title; one text input: how many). */
    public static boolean isHeadhunterBuy(String title) {
        return title != null && plain(title).trim().equals(HEADHUNTER_BUY);
    }

    /** The shop price dialog ("Price": the gem price of one item). */
    public static boolean isPrice(String title) {
        return title != null && plain(title).trim().equals(PRICE);
    }

    /** The dialogs shown as one compact card with a text input: Buy, the Headhunter's Buy, Price, Withdraw Gems and Make a Gem Note. */
    public static boolean isCompact(String title) {
        return isBuy(title) || isHeadhunterBuy(title) || isPrice(title) || isWithdraw(title);
    }

    /** The N of "How many? 1 to N, at X gems each." in the visible text, or -1 when it does not read so. */
    public static long buyMax(String visible) {
        if (visible == null) return -1;
        Matcher m = BUY_MAX.matcher(plain(visible));
        if (!m.find()) return -1;
        try {
            return Long.parseLong(m.group(1).replace(",", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** A quick-amount button of a dialog: its label, the number it puts in the field, and whether the dialog allows it. */
    public record Preset(String label, long value, boolean enabled) {
        /** A Price dialog switch that adds {@code zeros} zeros to the typed number (see {@link ThousandsInput}). */
        public static Preset zeros(String label, int zeros) {
            return new Preset(label, -zeros, true);
        }

        /** Whether this is a zeros switch rather than an amount. */
        public boolean isToggle() {
            return value < 0;
        }

        /** The zeros a switch adds, 0 for an amount. */
        public int zeroCount() {
            return value < 0 ? (int) -value : 0;
        }

        /** The text the field gets: the plain number (no "k", no thousands separators). */
        public String text() {
            return Long.toString(value);
        }
    }

    private static final long[] BUY_PRESETS = {1, 16, 32, 64};
    private static final long[] HEADHUNTER_PRESETS = {1, 2, 3, 4, 5};
    private static final long[] WITHDRAW_PRESETS = {1_000, 5_000, 10_000, 20_000, 50_000, 100_000};

    /**
     * The quick-amount buttons of a compact dialog: Buy 1, 16, 32, 64 (one above the dialog's own maximum is disabled; all are
     * enabled when the maximum cannot be read), the Headhunter's Buy 1 to 5 (the same rule), Withdraw Gems and Make a Gem Note 1k to 100k, the "×1000" switch for Price, none for any other dialog.
     */
    public static java.util.List<Preset> presets(String title, String visible) {
        java.util.List<Preset> out = new java.util.ArrayList<>();
        if (isBuy(title) || isHeadhunterBuy(title)) {
            long max = buyMax(visible);
            for (long v : isBuy(title) ? BUY_PRESETS : HEADHUNTER_PRESETS)
                out.add(new Preset(Long.toString(v), v, max < 0 || v <= max));
        } else if (isWithdraw(title)) {
            for (long v : WITHDRAW_PRESETS) out.add(new Preset(v / 1000 + "k", v, true));
        } else if (isPrice(title)) {
            out.add(Preset.zeros("\u00d71k", 3));
            out.add(Preset.zeros("\u00d710k", 4));
            out.add(Preset.zeros("\u00d7100k", 5));
        }
        return out;
    }

    /** What a "Repair Item" dialog asks: the gems and the item's name as DR prints it. */
    public record Repair(long gems, String item) {}

    private static final Pattern REPAIR_BODY =
            Pattern.compile("(?is)spend\\s+([\\d,]+)\\s+gems?\\s+on\\s+repairing\\s+(.+?)\\s*\\?*\\s*$");

    /** The cost and item of "Spend 5 gems on repairing Shocking Hatchet?" (visible text, colour codes allowed), or null. */
    public static Repair repair(String visible) {
        if (visible == null) return null;
        Matcher m = REPAIR_BODY.matcher(plain(visible).trim());
        if (!m.find()) return null;
        return new Repair(
                Long.parseLong(m.group(1).replace(",", "")), m.group(2).trim());
    }

    /** Text without DR's glyphs and without legacy colour codes ({@code §a}). */
    public static String plain(String s) {
        return visible(s).replaceAll("(?i)\u00a7[0-9a-fk-or]", "");
    }

    /** Whether two item names read the same (colour codes, glyphs, case and surrounding space ignored). */
    public static boolean sameName(String a, String b) {
        return plain(a).trim().equalsIgnoreCase(plain(b).trim());
    }

    /** The first of {@code names} (in the order given: held item first, then the inventory) that reads as {@code target}, or -1. */
    public static int match(String target, java.util.List<String> names) {
        if (target == null || plain(target).isBlank()) return -1;
        for (int i = 0; i < names.size(); i++) if (sameName(target, names.get(i))) return i;
        return -1;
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

    private static final Pattern IMPRINT_COST = Pattern.compile("(?i)imprint for ([\\d,]+) gems?");

    /** The gems an "Imprint for 750 gems" in the visible text costs (an Augment's price is not it), or 0. */
    public static long imprintCost(String visible) {
        if (visible == null) return 0;
        Matcher m = IMPRINT_COST.matcher(visible);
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
