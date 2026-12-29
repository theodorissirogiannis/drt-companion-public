package com.drtheory.companion.feature.qol;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.world.EliteDrops;
import com.drtheory.companion.core.domain.world.MythicGrade;
import com.drtheory.companion.feature.qol.upgrade.api.UpgradeModel;
import com.drtheory.companion.platform.text.LegacyText;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * Roll quality on DR item tooltips. DR's stat lines carry their roll range: "DEX: +282 (275-300)",
 * "vs. MONSTERS: +12% +1% (10-12)" (the second number is an augment on top), "DMG: +467 - 485 (453-467, 471-485)"
 * (low and high rolls, one range each), "ENERGY REGEN: +5.13/s (5.06-5.34)". Each such line gets where its roll sits in
 * the range ("28%"; a two-range line averages both); a fixed value ("EXECUTE: +5% (5)") gets nothing. A
 * "Quality 64%" line under the name averages the item's lines. Coloured by fifths of the range like rarities:
 * common < 20 % ≤ uncommon < 40 % ≤ rare < 60 % ≤ epic < 80 % ≤ legendary, a perfect 100 % mythic gold.
 * On a mythic the rarity line ("Mythic [Lv 13]") gets the R─◆─E───L scale of where its main base stat sits
 * ({@link MythicGrade#bar}, the same as the wiki's named elites). Off with Settings → Quality of Life → "Roll quality on
 * tooltips".
 */
public final class QualityRoll {

    private static final Pattern SPACED_DASH = Pattern.compile("\\s+-\\s+");

    private static final Pattern LINE = Pattern.compile("^(.+?):\\s*(.*?)\\s*\\(([^()]*)\\)\\s*$");
    private static final Pattern NUM = Pattern.compile("[-+]?\\d+(?:\\.\\d+)?");
    private static final Pattern RANGE = Pattern.compile("^\\s*(-?\\d+(?:\\.\\d+)?)\\s*-\\s*(-?\\d+(?:\\.\\d+)?)\\s*$");

    /** The rarity line of a mythic: "Mythic [Lv 13]" (gold on a normal mythic, dark red on a red one). */
    public static final Pattern MYTHIC_LINE = Pattern.compile("^Mythic(?:\\s*\\[[^\\]]*\\])?\\s*$");

    /** The roll lines of a tooltip; {@code gear} (null for other items) adds the grade scale on a mythic's rarity line. */
    public static void onTooltip(List<Component> lines, UpgradeModel.Gear gear) {
        onTooltip(lines, gear, null);
    }

    /** As {@link #onTooltip(List, UpgradeModel.Gear)}, the grade read from {@code gradeFrom} (the item's own lines) when given. */
    public static void onTooltip(List<Component> lines, UpgradeModel.Gear gear, List<String> gradeFrom) {
        if (!QolSettings.QUALITY_ROLL.get() || lines.isEmpty()) return;
        gradeBar(lines, gear, gradeFrom);
        double sum = 0;
        int n = 0;
        for (int i = 1; i < lines.size(); i++) {
            Double q = quality(lines.get(i).getString());
            if (q == null) continue;
            lines.set(
                    i,
                    lines.get(i).copy().append(Component.literal(" " + pct(q)).withStyle(style(q))));
            sum += q;
            n++;
        }
        if (n == 0) return;
        double avg = sum / n;
        lines.add(
                1,
                Component.literal("Quality ")
                        .withStyle(Style.EMPTY.withColor(0xAAAAAA).withItalic(false))
                        .append(Component.literal(pct(avg)).withStyle(style(avg).withBold(true)))
                        .append(Component.literal("  (" + n + " roll" + (n == 1 ? "" : "s") + ")")
                                .withStyle(Style.EMPTY.withColor(0x555555).withItalic(false))));
    }

    /** Appends the grade scale to a mythic's rarity line; nothing for other items or an unknown grade. */
    public static void gradeBar(List<Component> lines, UpgradeModel.Gear gear) {
        gradeBar(lines, gear, null);
    }

    /** As above; the grade is read from {@code gradeFrom} when given, else from the lines. */
    public static void gradeBar(List<Component> lines, UpgradeModel.Gear gear, List<String> gradeFrom) {
        if (gear == null || gear.rarity() == null || !gear.rarity().endsWith("MYTHIC")) return;
        List<String> text = new ArrayList<>();
        for (Component c : lines) text.add(c.getString());
        for (int i = 1; i < text.size(); i++) {
            if (!MYTHIC_LINE.matcher(text.get(i)).matches()) continue;
            String bar = MythicGrade.bar(UpgradeModel.grade(gear, gradeFrom != null ? gradeFrom : text));
            if (!bar.isEmpty())
                lines.set(i, lines.get(i).copy().append(Component.literal("  ")).append(LegacyText.of(bar)));
            return;
        }
    }

    /** Adds the named elite above the mythic rarity and grade line. */
    static void eliteSource(List<Component> lines, UpgradeModel.Gear gear, String set, String itemName) {
        if (gear == null || gear.rarity() == null || !gear.rarity().endsWith("MYTHIC")) return;
        String elite = EliteDrops.of(set, itemName.replaceFirst("^\\[\\+\\d+]\\s*", ""));
        if (elite == null) return;
        for (int i = 1; i < lines.size(); i++) {
            if (!MYTHIC_LINE.matcher(lines.get(i).getString()).matches()) continue;
            lines.add(
                    i,
                    Component.literal("Drops from " + elite)
                            .withStyle(Style.EMPTY.withColor(0xAAAAAA).withItalic(false)));
            return;
        }
    }

    /** Where the line's roll sits in its range, 0..1; null when the line has no range with a spread. */
    static Double quality(String text) {
        Matcher m = LINE.matcher(text.trim());
        if (!m.matches()) return null;
        // Values before the range: the first one (and the second for "low - high" lines); later "+1%" are augments.
        String vals = m.group(2);
        List<Double> v = new ArrayList<>();
        Matcher nm = NUM.matcher(SPACED_DASH.matcher(vals).replaceAll(" ~"));
        while (nm.find()) v.add(Double.parseDouble(nm.group().replace("+", "")));
        if (v.isEmpty()) return null;
        String[] ranges = m.group(3).split(",");
        double sum = 0;
        int k = 0;
        for (int r = 0; r < ranges.length && r < (ranges.length == 2 ? 2 : 1); r++) {
            Matcher rm = RANGE.matcher(ranges[r]);
            if (!rm.matches()) continue;
            double lo = Double.parseDouble(rm.group(1)), hi = Double.parseDouble(rm.group(2));
            if (hi <= lo) continue;
            double val = v.get(Math.min(r, v.size() - 1));
            if (ranges.length == 2 && v.size() < 2) continue; // a two-range line needs both rolls
            sum += Math.max(0, Math.min(1, (Math.abs(val) - lo) / (hi - lo)));
            k++;
        }
        return k == 0 ? null : sum / k;
    }

    private static String pct(double q) {
        return Math.round(q * 100) + "%";
    }

    private static Style style(double q) {
        Rarity rarity = q >= 0.999
                ? Rarity.MYTHIC
                : q >= 0.8
                        ? Rarity.LEGENDARY
                        : q >= 0.6 ? Rarity.EPIC : q >= 0.4 ? Rarity.RARE : q >= 0.2 ? Rarity.UNCOMMON : Rarity.COMMON;
        return Style.EMPTY.withColor(Theme.rarity(rarity)).withItalic(false);
    }

    private QualityRoll() {}
}
