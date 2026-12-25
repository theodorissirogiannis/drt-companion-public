package com.drtheory.companion.platform.hudtext.parse;

import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.hudtext.DrHudText.Plate;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads DR's nameplate (a text display riding a mob or player) one code point at a time: an ordered table of
 * {@link Rule}s, the first one that applies wins, as in the {@code if} chain of the old {@code DrHudText.plate}. The
 * first line is the name ("Friendly Bandit [Lv 15]", "[DOG] Player1 [Lv 105 ROG]"), the next line the health
 * (bar cells, the HP number, "+N" overhealth), the charge bar and the debuff icons. {@link #finish} turns the first
 * line into the plate's name, level, class, guild and name style.
 */
public final class PlateRules {

    private PlateRules() {}

    /** U+F020: one cell of a nameplate health bar (coloured = HP left, dark gray = lost). */
    public static final int CELL = 0xF020;
    /** U+F021 / F022 / F023: a charge-bar slot ⅓ / ⅔ / full; U+F026 an empty slot (F024 / F025 pad a partial one). */
    public static final int CHARGE_1 = 0xF021,
            CHARGE_3 = 0xF023,
            CHARGE_EMPTY = 0xF026,
            CHARGE_PAD_A = 0xF024,
            CHARGE_PAD_B = 0xF025;

    /** "Friendly Bandit [Lv 15]" (mob) / "Player19 [Lv 105 ROG]" (player: class tag). */
    private static final Pattern PLATE_NAME = Pattern.compile("^(.*?)\\s*\\[Lv\\.? ?(\\d+)(?: (\\w+))?\\]$");
    /** "[DOG] Player1" → guild "DOG", name "Player1". */
    private static final Pattern GUILD = Pattern.compile("^\\[(\\w{1,6})\\]\\s+(.+)$");

    /** The plate as far as it has been read. */
    public static final class Scan {
        final Plate pl = new Plate();
        /** Called for a code point no rule above it took: the glyph table lookup (debuff icons). */
        final IntConsumer otherGlyph;

        final StringBuilder first = new StringBuilder(), digits = new StringBuilder(), overDigits = new StringBuilder();
        /** Style of each char of {@link #first}: colour RGB (-1 = none) and bold. */
        int[] firstRgb = new int[32];

        boolean[] firstBold = new boolean[32];
        int firstChars;
        boolean plus;
        int line, chargeSlots;

        public Scan(IntConsumer otherGlyph) {
            this.otherGlyph = otherGlyph;
        }

        /** Reads a code point of the plate's text in a style with colour {@code rgb} (-1 = none). */
        public void accept(int cp, int rgb, boolean bold) {
            for (Rule r : RULES) {
                if (r.applies().test(this, cp)) {
                    r.action().run(this, cp, rgb, bold);
                    return;
                }
            }
        }

        private void addToFirstLine(int cp, int rgb, boolean bold) {
            first.appendCodePoint(cp);
            int chars = Character.charCount(cp);
            if (firstChars + chars > firstRgb.length) {
                firstRgb = Arrays.copyOf(firstRgb, firstRgb.length * 2);
                firstBold = Arrays.copyOf(firstBold, firstBold.length * 2);
            }
            for (int k = 0; k < chars; k++) {
                firstRgb[firstChars] = rgb;
                firstBold[firstChars++] = bold;
            }
        }
    }

    /** Whether a rule applies to a code point given what is read so far. */
    @FunctionalInterface
    interface Applies {
        boolean test(Scan s, int cp);
    }

    /** What a rule does with a code point and the style it is drawn in. */
    @FunctionalInterface
    interface Action {
        void run(Scan s, int cp, int rgb, boolean bold);
    }

    /** One named rule of the plate reader. */
    record Rule(String id, Applies applies, Action action) {}

    private static boolean digit(int cp) {
        return cp >= '0' && cp <= '9';
    }

    /** The rules, in the order the old chain tried them. */
    static final List<Rule> RULES = List.of(
            new Rule("plate.newline", (s, cp) -> cp == '\n', (s, cp, rgb, bold) -> s.line++),
            new Rule("plate.name-line", (s, cp) -> s.line == 0, PlateRules::nameLine),
            new Rule("plate.cell", (s, cp) -> cp == CELL, PlateRules::cell),
            new Rule("plate.charge", (s, cp) -> cp >= CHARGE_1 && cp <= CHARGE_3 && s.pl.cells > 0, PlateRules::charge),
            new Rule(
                    "plate.charge-empty",
                    (s, cp) -> cp == CHARGE_EMPTY && s.pl.cells > 0,
                    (s, cp, rgb, bold) -> s.chargeSlots++),
            // pads the last partial slot; no width of its own in slots
            new Rule("plate.charge-pad", (s, cp) -> cp == CHARGE_PAD_A || cp == CHARGE_PAD_B, (s, cp, rgb, bold) -> {}),
            new Rule(
                    "plate.hp-digit",
                    (s, cp) -> digit(cp) && s.pl.hp < 0,
                    (s, cp, rgb, bold) -> s.digits.appendCodePoint(cp)),
            new Rule(
                    "plate.overhealth-digit",
                    (s, cp) -> digit(cp) && s.plus,
                    (s, cp, rgb, bold) -> s.overDigits.appendCodePoint(cp)),
            new Rule(
                    "plate.overhealth-sign", (s, cp) -> cp == '+' && s.pl.hp >= 0, (s, cp, rgb, bold) -> s.plus = true),
            new Rule("plate.other", (s, cp) -> true, PlateRules::other));

    /** The first line: what is not a HUD glyph, with its styles. */
    private static void nameLine(Scan s, int cp, int rgb, boolean bold) {
        if (!DrHudText.isGlyph(cp)) s.addToFirstLine(cp, rgb, bold);
    }

    /** A health cell: coloured = HP left, gold = overhealth, white = guard, dark gray = lost. */
    private static void cell(Scan s, int cp, int rgb, boolean bold) {
        int c = Math.max(rgb, 0);
        s.pl.cells++;
        if (c == 0xFFAA00) s.pl.over++;
        else if (c == 0xFFFFFF) s.pl.guard++;
        else if (c != 0x555555 && c != 0) s.pl.filled++;
    }

    /** A charge slot of 1-3 thirds in an element's colour; slots of one colour next to each other merge. */
    private static void charge(Scan s, int cp, int rgb, boolean bold) {
        int colour = rgb >= 0 ? rgb : 0xFFFFFF, thirds = cp - CHARGE_1 + 1;
        List<int[]> charge = s.pl.charge;
        int[] last = charge.isEmpty() ? null : charge.get(charge.size() - 1);
        if (last != null && last[0] == colour) last[1] += thirds;
        else charge.add(new int[] {colour, thirds});
        s.chargeSlots++;
    }

    /** Anything else ends a digit run; a glyph of the pack's table is a debuff icon. */
    private static void other(Scan s, int cp, int rgb, boolean bold) {
        if (s.digits.length() > 0 && s.pl.hp < 0) s.pl.hp = digitsToInt(s.digits);
        // the "+N" ends at its first non-digit; later digits are not overhealth
        if (s.overDigits.length() > 0) s.plus = false;
        s.otherGlyph.accept(cp);
    }

    /** A run of digits as an int, Integer.MAX_VALUE when it is longer than an int holds (a nameplate must never throw). */
    public static int digitsToInt(CharSequence digits) {
        long v = 0;
        for (int i = 0; i < digits.length(); i++) {
            v = v * 10 + (digits.charAt(i) - '0');
            if (v > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        }
        return (int) v;
    }

    // ------------------------------------------------------------------ the name line

    /** The plate, or null when it isn't a DR nameplate with a health line (no cells, or no "[Lv N]" on its first line). */
    public static Plate finish(Scan s) {
        Plate pl = s.pl;
        if (s.digits.length() > 0 && pl.hp < 0) pl.hp = digitsToInt(s.digits);
        if (s.overDigits.length() > 0) pl.overHp = digitsToInt(s.overDigits);
        pl.chargeSlots = s.chargeSlots;
        // Legacy codes inside literal text (rare): strip them from the matched text but keep offsets for the styles.
        String raw = s.first.toString();
        StringBuilder vis = new StringBuilder();
        int[] at = new int[raw.length()];
        for (int i = 0; i < raw.length(); i++) {
            if (raw.charAt(i) == '\u00a7' && i + 1 < raw.length()) {
                i++;
                continue;
            }
            at[vis.length()] = i;
            vis.append(raw.charAt(i));
        }
        String full = vis.toString();
        int lead = 0;
        while (lead < full.length() && Character.isWhitespace(full.charAt(lead))) lead++;
        Matcher m = PLATE_NAME.matcher(full.trim());
        if (!m.matches() || pl.cells == 0) return null;
        String name = m.group(1);
        int nameAt = lead + m.start(1);
        Matcher gm = GUILD.matcher(name);
        if (gm.matches()) {
            pl.guild = gm.group(1);
            nameAt += gm.start(2);
            name = gm.group(2);
        }
        pl.name = name;
        pl.level = Integer.parseInt(m.group(2));
        pl.cls = m.group(3);
        nameStyle(s, full, at, nameAt);
        return pl;
    }

    /** The name's own style: skip a leading symbol ("☣ ", "✹ ") to its first letter. */
    private static void nameStyle(Scan s, String full, int[] at, int nameAt) {
        int k = nameAt;
        while (k < full.length() && !Character.isLetterOrDigit(full.charAt(k))) k++;
        if (k >= full.length()) return;
        if (k > nameAt && !Character.isWhitespace(full.charAt(nameAt))) { // the element mark keeps DR's own colour
            int markRgb = s.firstRgb[Math.min(s.firstChars - 1, at[nameAt])];
            if (markRgb >= 0) s.pl.markColour = "\u00a7" + nearestLegacy(markRgb);
        }
        int style = Math.min(s.firstChars - 1, at[k]);
        s.pl.bold = s.firstBold[style];
        int rgb = s.firstRgb[style];
        if (rgb >= 0) {
            s.pl.nameRgb = rgb;
            s.pl.nameColour = "\u00a7" + nearestLegacy(rgb);
        }
    }

    private static final int[] LEGACY_RGB = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55,
        0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

    /** The legacy colour code (0-9a-f) nearest to an RGB value. */
    public static char nearestLegacy(int rgb) {
        int best = 15;
        long bestD = Long.MAX_VALUE;
        for (int i = 0; i < 16; i++) {
            int v = LEGACY_RGB[i];
            long dr = ((v >> 16) & 255) - ((rgb >> 16) & 255),
                    dg = ((v >> 8) & 255) - ((rgb >> 8) & 255),
                    db = (v & 255) - (rgb & 255);
            long d = dr * dr + dg * dg + db * db;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return "0123456789abcdef".charAt(best);
    }
}
