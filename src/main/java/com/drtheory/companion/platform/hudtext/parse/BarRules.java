package com.drtheory.companion.platform.hudtext.parse;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.Aliases;
import com.drtheory.companion.platform.hudtext.DrHudText.Parsed;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a boss bar is, read from its decoded texts: an ordered table of {@link Rule}s, the first one that applies
 * wins, as in the {@code if} chain of the old BossBars classify. A rule returns the {@link Verdict}, or null
 * when the bar is not its kind. The result is parsed once per name change of a bar, not per frame.
 */
public final class BarRules {

    private BarRules() {}

    /** Card kinds (QUEST, ELITE, OTHER index the card icons) and the kinds of DR's glyph HUD bars. */
    public static final int QUEST = 0,
            ELITE = 1,
            OTHER = 2,
            SKIP = -1,
            PLAYER_BAR = 100,
            STATUS = 101,
            PASS = 102,
            PANEL = 103,
            ZONE_POPUP = 104;

    /**
     * The verdict on a bar. Fields a kind does not use hold what an unread bar holds: "" texts, 0 numbers, null
     * place and panel (hp / over: the player's HP and overhealth, or an enemy card's overhealth).
     */
    public record Verdict(
            int kind,
            String label,
            String clean,
            String right,
            float progress,
            int hp,
            int over,
            String region,
            String area,
            DrPanels.Panel panel) {

        static Verdict of(int kind) {
            return new Verdict(kind, "", "", "", 0F, 0, 0, null, null, null);
        }

        Verdict withOver(int over) {
            return new Verdict(kind, label, clean, right, progress, hp, over, region, area, panel);
        }
    }

    /** One named rule: {@code read} returns the verdict, or null when the bar is not this rule's kind. */
    public record Rule(String id, Function<Parsed, Verdict> read) {}

    private static final Pattern NUM = Pattern.compile("^[\\d,]+$"),
            OVER = Pattern.compile("^\\+[\\d,]+$"),
            LV = Pattern.compile("^Lv\\.? ?(\\d+)$"),
            FRACTION = Pattern.compile("^([\\d,]+) ?/ ?([\\d,]+)$"),
            QUEST_VERB =
                    Pattern.compile(
                            "^(talk|speak|go|kill|slay|collect|find|bring|deliver|return|travel|visit|reach|defeat|gather|mine|catch|craft|use|open|explore|follow|help|escort|obtain|loot|survive|defend|enter)\\b.*");

    /** The rules, in the order the old chain tried them. */
    public static final List<Rule> ALL = List.of(
            new Rule("bar.plain", BarRules::plain),
            new Rule("bar.player", BarRules::player),
            new Rule("bar.status", BarRules::status),
            new Rule("bar.empty", p -> p.texts.isEmpty() ? Verdict.of(PASS) : null),
            new Rule("bar.panel", BarRules::panel),
            new Rule("bar.zone-popup", BarRules::zonePopup),
            new Rule("bar.conquest", p -> mentionsConquest(p.texts) ? Verdict.of(PASS) : null),
            new Rule("bar.enemy-card", BarRules::enemyCard),
            new Rule("bar.spawn-progress", BarRules::spawnProgress),
            new Rule("bar.other", p -> Verdict.of(PASS)));

    /** The verdict of the first rule that applies. */
    public static Verdict classify(Parsed p) {
        for (Rule r : ALL) {
            Verdict v = r.read().apply(p);
            if (v != null) return v;
        }
        throw new IllegalStateException("the last rule applies to every bar");
    }

    /** Plain text, no DR glyphs: classic handling elsewhere; nameless bars are skipped. */
    private static Verdict plain(Parsed p) {
        if (p.glyphs) return null;
        return Verdict.of(p.texts.isEmpty() ? SKIP : OTHER);
    }

    /** The player's tall HP bar (region tab): HP, overhealth, area and region. */
    private static Verdict player(Parsed p) {
        if (!p.tall) return null;
        int hp = 0, over = 0;
        for (String s : p.texts) {
            if (hp == 0 && NUM.matcher(s).matches()) hp = Integer.parseInt(s.replace(",", ""));
            if (OVER.matcher(s).matches()) over = overOf(s);
        }
        String[] place = tabPlace(p.texts);
        return new Verdict(PLAYER_BAR, "", "", "", 0F, hp, over, place[1], place[0], null);
    }

    /** DR's status row: food, energy / mana ring, effects, ability / double jump / potion slots with key labels. */
    private static Verdict status(Parsed p) {
        boolean row = p.energy >= 0
                || p.mana >= 0
                || p.food
                || !p.slots.isEmpty()
                || (p.texts.isEmpty() && !p.effects.isEmpty());
        return row ? Verdict.of(STATUS) : null;
    }

    private static Verdict panel(Parsed p) {
        if (!DrPanels.isPanel(p)) return null;
        return new Verdict(PANEL, "", "", "", 0F, 0, 0, null, null, DrPanels.parse(p));
    }

    /** "WILDERNESS ZONE (LAWFUL+)" pops up when you leave a safe zone (the region tab's colour shows the zone). */
    private static Verdict zonePopup(Parsed p) {
        if (p.hasBar() || p.zone == null) return null;
        for (String s : p.texts) if (s.contains("ZONE")) return Verdict.of(ZONE_POPUP);
        return null;
    }

    // ------------------------------------------------------------------ enemy card: "Mitsuki, The Dominator", "Lv 17",
    // "699"

    /** What the enemy card's texts have named so far. */
    private static final class Card {
        String name, lv, hp;
        int over;
    }

    private static final List<TokenRule<Card>> CARD_PART = List.of(
            TokenRule.matching("card.level", LV, (c, s, m) -> c.lv = m.group(1)),
            TokenRule.matching("card.overhealth", OVER, (c, s, m) -> c.over = overOf(s)),
            TokenRule.matching("card.hp", NUM, (c, s, m) -> c.hp = s),
            TokenRule.when(
                    "card.name", (c, s, m) -> c.name == null || s.length() > c.name.length(), (c, s, m) -> c.name = s));

    private static Verdict enemyCard(Parsed p) {
        if (!p.hasBar()) return null;
        Card card = new Card();
        for (String s : p.texts) TokenRule.first(CARD_PART, card, s);
        if (card.name == null) return Verdict.of(PASS).withOver(card.over);
        return new Verdict(
                ELITE,
                card.name,
                card.name + (card.lv != null ? " \u00a77Lv " + card.lv : ""),
                card.hp != null ? card.hp + " HP" : "",
                p.fraction(),
                0,
                card.over,
                null,
                null,
                null);
    }

    /** Spawn progress: "Mitsuki", "32/100", "The Dominator" (a named elite's name around its count). */
    private static Verdict spawnProgress(Parsed p) {
        List<String> words = new ArrayList<>();
        Matcher frac = null;
        for (String s : p.texts) {
            Matcher m = FRACTION.matcher(s);
            if (frac == null && m.matches()) frac = m;
            else words.add(s);
        }
        String name = String.join(", ", words);
        if (frac == null || name.isEmpty() || nameKind(name) != ELITE) return null;
        long a = Long.parseLong(frac.group(1).replace(",", "")),
                max = Long.parseLong(frac.group(2).replace(",", ""));
        return new Verdict(
                ELITE,
                name,
                name,
                "Spawn " + a + "/" + max,
                max > 0 ? Math.min(1F, a / (float) max) : 0F,
                0,
                0,
                null,
                null,
                null);
    }

    private static int overOf(String plusNumber) {
        return Integer.parseInt(plusNumber.substring(1).replace(",", ""));
    }

    // ------------------------------------------------------------------ text helpers

    /**
     * Area and region of the region tab from the bar's texts: "Cyrene" "›" "Cyrene Plains" gives both; the starter
     * island's tab has no arrow, only "Weferi Island" and the HP, and that name is the area (region null).
     * {null, null} when the tab names no place.
     */
    public static String[] tabPlace(List<String> t) {
        String area = null, region = null;
        for (int i = 0; i < t.size(); i++) {
            String s = t.get(i);
            if (region == null && s.endsWith("\u203a")) {
                area = s.substring(0, s.length() - 1).trim();
                region = i + 1 < t.size() && !NUM.matcher(t.get(i + 1)).matches() ? t.get(i + 1) : null;
            }
        }
        if (area == null) area = weferiName(t);
        return new String[] {area, region};
    }

    private static String weferiName(List<String> t) {
        for (String s : t) if (Aliases.isWeferiIsland(s)) return s.trim();
        return null;
    }

    /** Whether any of the texts names a conquest (DR's conquest bar / line), in any case. */
    public static boolean mentionsConquest(List<String> texts) {
        for (String s : texts) if (s != null && s.toLowerCase(Locale.ROOT).contains("conquest")) return true;
        return false;
    }

    /** What a card's name is: a named elite, a quest step, or {@link #OTHER} (rifts, gateways and conquests too). */
    public static int nameKind(String clean) {
        String l = clean.toLowerCase(Locale.ROOT);
        if (l.contains("gateway") || l.contains("infernal") || l.contains("rift") || l.contains("conquest"))
            return OTHER;
        for (String e : CompanionConfig.namedElites().keySet())
            if (!e.isEmpty() && l.contains(e.toLowerCase(Locale.ROOT))) return ELITE;
        return QUEST_VERB.matcher(l).matches() || l.contains("quest") ? QUEST : OTHER;
    }
}
