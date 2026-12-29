package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.dungeon.DungeonModifiers;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The text of the Wiki's Dungeons view, built without the screen (pure): the screen only wraps the {@link Block#TEXT} blocks to its
 * width and draws the rest. Colours are DR's § codes.
 */
public final class DungeonWikiText {

    /** HEAD = section heading, TITLE = one bold line, PLACE = title + sub line + Mark button (place), TEXT = small print to wrap (lead = first-line prefix), GAP. */
    public record Block(int kind, String text, String sub, WorldCatalog.Place place, String lead) {
        public static final int HEAD = 0, TITLE = 1, PLACE = 2, TEXT = 3, GAP = 4;
    }

    private static final List<String> RARITIES =
            Rarity.GEAR.stream().map(Rarity::display).toList();

    public static String coords(int x, int y, int z) {
        return x + ", " + y + ", " + z;
    }

    private static String tc(int tier) {
        return "§" + Theme.tierCode(Tier.of(tier));
    }

    private static String rarity(String r) {
        return "§" + Rarity.codeOf(r.toUpperCase(Locale.ROOT)) + r;
    }

    private static Block gap() {
        return new Block(Block.GAP, null, null, null, null);
    }

    private static Block text(String lead, String t) {
        return new Block(Block.TEXT, t, null, null, lead);
    }

    /** The place a Mark sets for a challenge: tagged with the dungeon's map world, so it shows only while you are inside that dungeon. */
    public static WorldCatalog.Place challengePlace(WikiDungeons.Dungeon d, WikiDungeons.Challenge c) {
        return c.hasSpot() ? new WorldCatalog.Place(c.name(), d.tier(), c.x(), c.y(), c.z(), d.key()) : null;
    }

    /** The dungeon's entrance in the overworld (no world tag: it shows outside, where you walk to it). */
    public static WorldCatalog.Place entrancePlace(WikiDungeons.Dungeon d) {
        return new WorldCatalog.Place(d.name() + " (entrance)", d.tier(), d.ex(), d.ey(), d.ez());
    }

    /** Whether the dungeon, one of its challenges or abilities mentions the (lower-case) query; an empty query matches. */
    public static boolean matches(WikiDungeons.Dungeon d, String q) {
        if (q.isEmpty() || has(d.name(), q) || has(d.mount(), q)) return true;
        for (WikiDungeons.Challenge c : d.challenges()) {
            if (has(c.name(), q) || has(c.text(), q) || has(c.kind(), q)) return true;
            for (String s : c.phases()) if (has(s, q)) return true;
            for (String s : c.bullets()) if (has(s, q)) return true;
        }
        return false;
    }

    public static boolean matches(DungeonModifiers.Modifier m, String q) {
        return q.isEmpty() || has(m.name(), q) || has(m.effect(), q) || has(m.rarity(), q) || has(m.boss(), q);
    }

    private static boolean has(String s, String q) {
        return s != null && s.toLowerCase(Locale.ROOT).contains(q);
    }

    // ------------------------------------------------------------------ one dungeon

    public static List<Block> dungeon(WikiDungeons.Dungeon d, String q) {
        List<Block> out = new ArrayList<>();
        out.add(new Block(
                Block.PLACE,
                "§l" + tc(d.tier()) + d.name() + "  " + tc(d.tier()) + "T" + d.tier(),
                "§7Entrance §8· §7" + coords(d.ex(), d.ey(), d.ez()),
                entrancePlace(d),
                null));
        out.add(gap());
        out.add(new Block(Block.HEAD, "BEFORE YOU GO", null, null, null));
        out.add(text(
                "• ", "§fTier " + d.tier() + ". Dungeon Key: §e" + d.keyCost() + "§f from the Dungeoneer, Soulbound."));
        out.add(text("• ", "§fMount drop: §e" + d.mount() + "§f (a rare dungeon mount)."));
        out.add(text("• ", "§fModifiers are bought before entering; see §eModifiers§f in the list."));
        out.add(gap());
        out.add(new Block(Block.HEAD, "CHALLENGES (" + d.challenges().size() + ")", null, null, null));
        out.add(
                text(
                        null,
                        "§fIn play order, from the points placed on the dungeon's map. Mark sets a waypoint that shows inside the dungeon only."));
        int shown = 0;
        for (WikiDungeons.Challenge c : d.challenges()) {
            if (!q.isEmpty() && !matches(single(d, c), q)) continue;
            shown++;
            out.addAll(challenge(d, c));
        }
        if (shown == 0) out.add(text(null, "§fNo challenge matches the search."));
        return out;
    }

    private static WikiDungeons.Dungeon single(WikiDungeons.Dungeon d, WikiDungeons.Challenge c) {
        return new WikiDungeons.Dungeon(d.key(), "", d.tier(), "", 0, 0, 0, "", List.of(c));
    }

    private static List<Block> challenge(WikiDungeons.Dungeon d, WikiDungeons.Challenge c) {
        List<Block> out = new ArrayList<>();
        out.add(gap());
        String kind = "§7" + c.kind();
        if (c.hasSpot()) {
            String where = (c.spotName() != null ? c.spotName() + " " : "") + coords(c.x(), c.y(), c.z());
            out.add(new Block(Block.PLACE, "§l§f" + c.name(), kind + " §8· §7" + where, challengePlace(d, c), null));
        } else {
            out.add(new Block(Block.TITLE, "§l§f" + c.name() + " " + kind + " §8· no spot marked", null, null, null));
        }
        out.add(text("      ", "§f" + c.text()));
        if (!c.kind().equals("boss"))
            for (WikiDungeons.Spot s : c.points())
                out.add(text("      ", "§f" + s.name() + " §8· §7" + coords(s.x(), s.y(), s.z())));
        for (int i = 0; i < c.phases().size(); i++)
            out.add(text("      §bPhase " + (i + 1) + "§f: ", "§f" + c.phases().get(i)));
        for (String b : c.bullets()) out.add(text("      §3• ", ability(b)));
        return out;
    }

    // ------------------------------------------------------------------ modifiers

    /** The "Modifiers" entry: how they work, the difficulty totals, the common ones by rarity, then the T5-only ones by boss. */
    public static List<Block> modifiers(DungeonModifiers.Modifiers m, String q) {
        List<Block> out = new ArrayList<>();
        out.add(new Block(Block.TITLE, "§l§fDungeon modifiers", null, null, null));
        if (q.isEmpty()) {
            out.addAll(howTheyWork(m));
            out.addAll(totals(m));
        }
        int shown = 0;
        out.add(gap());
        out.add(new Block(Block.HEAD, "ON EVERY DUNGEON (" + m.common().size() + ")", null, null, null));
        if (q.isEmpty())
            out.add(
                    text(
                            null,
                            "§fBandit Trove, Conjurers Chapel, Varenglade, Infernal Abyss and Towers of the Crystalline Void all list these, with identical values."));
        for (String r : RARITIES) {
            List<DungeonModifiers.Modifier> of = new ArrayList<>();
            for (DungeonModifiers.Modifier x : m.common()) if (x.rarity().equals(r) && matches(x, q)) of.add(x);
            if (of.isEmpty()) continue;
            out.add(gap());
            out.add(new Block(Block.TITLE, rarity(r) + " §8(" + of.size() + ")", null, null, null));
            for (DungeonModifiers.Modifier x : of) {
                out.addAll(modifier(x, false));
                shown++;
            }
        }
        out.add(gap());
        out.add(new Block(
                Block.HEAD, "ONLY IN TOWERS OF THE CRYSTALLINE VOID (" + m.t5().size() + ")", null, null, null));
        if (q.isEmpty())
            out.add(
                    text(
                            null,
                            "§fThe T5 dungeon lists the " + m.common().size() + " above and these " + m.t5().size()
                                    + " more. Each one changes a single boss or puzzle; see that fight under Towers of the Crystalline Void."));
        String boss = null;
        for (DungeonModifiers.Modifier x : m.t5()) {
            if (!matches(x, q)) continue;
            if (!x.boss().equals(boss)) {
                boss = x.boss();
                out.add(gap());
                out.add(new Block(Block.TITLE, "§e" + boss, null, null, null));
            }
            out.addAll(modifier(x, true));
            shown++;
        }
        if (shown == 0) out.add(text(null, "§fNo modifier matches the search."));
        return out;
    }

    private static List<Block> howTheyWork(DungeonModifiers.Modifiers m) {
        List<Block> out = new ArrayList<>();
        out.add(gap());
        out.add(new Block(Block.HEAD, "HOW THEY WORK", null, null, null));
        out.add(text(
                "• ",
                "§fBought from the Dungeoneer for §e" + m.price()
                        + "§f each, before you enter, on the dungeon's page in the menu."));
        out.add(text(
                "• ",
                "§fEach one adds to the key's §aLoot Multiplier§f and raises the §cdamage of all monsters§f by a percentage. The menu prints both per stack;"
                        + " the key shows the sum."));
        out.add(text(
                "• ",
                "§fEach has a §estack limit§f (how many times you can buy it), a rarity (Common to Legendary) and a difficulty: "
                        + diff("low") + "§f, " + diff("medium") + "§f or " + diff("hard") + "§f."));
        out.add(
                text(
                        "• ",
                        "§fOn entry DR prints the key's modifiers and DRT shows them in small print under the dungeon bar of the objectives HUD."));
        return out;
    }

    private static String num(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        return s.endsWith("0") ? s.substring(0, s.length() - 1) : s;
    }

    /** "+0.05x loot · +5% monster damage · up to 5 stacks". */
    public static String stats(DungeonModifiers.Modifier x) {
        return "§a+" + num(x.loot()) + "x loot §8· §c+" + x.damage() + "% monster damage §8· §fup to " + x.stack()
                + (x.stack() == 1 ? " stack" : " stacks");
    }

    private static List<Block> modifier(DungeonModifiers.Modifier x, boolean t5) {
        List<Block> out = new ArrayList<>();
        out.add(new Block(
                Block.TITLE,
                "§f" + x.name() + " " + diff(x.difficulty()) + (t5 ? " §8· " + rarity(x.rarity()) : ""),
                null,
                null,
                null));
        out.add(text("      ", stats(x)));
        out.add(text("      ", "§f" + x.effect()));
        return out;
    }

    // ------------------------------------------------------------------ difficulty totals

    /** The difficulties (the owner's rating), easiest first. */
    private static final List<String> DIFFICULTIES = List.of("low", "medium", "hard");

    /** "Low", "Medium", "Hard", in its colour (green, yellow, red). */
    public static String diff(String d) {
        return switch (d) {
            case "low" -> "§aLow";
            case "medium" -> "§eMedium";
            case "hard" -> "§cHard";
            default -> "§7" + d;
        };
    }

    /** What a set of modifiers adds when every one is bought up to its stack limit: the key's loot multiplier and the monsters' damage %. */
    public record Total(int count, double loot, int damage) {}

    /** The modifiers of the given difficulties among {@code mods}, each at its stack limit, added up. */
    public static Total total(List<DungeonModifiers.Modifier> mods, List<String> difficulties) {
        int n = 0, dmg = 0;
        double loot = 0;
        for (DungeonModifiers.Modifier x : mods) {
            if (!difficulties.contains(x.difficulty())) continue;
            n++;
            loot += x.loot() * x.stack();
            dmg += x.damage() * x.stack();
        }
        return new Total(n, Math.round(loot * 100) / 100.0, dmg);
    }

    private static String totalLine(Total t) {
        return "§a+" + num(t.loot()) + "x loot §8· §c+" + t.damage() + "% monster damage §8· §f" + t.count()
                + (t.count() == 1 ? " modifier" : " modifiers");
    }

    /** Each difficulty alone, then the easier ones combined (Low, Low + Medium, ...), for T1-T4 and for the T5 (which has more). */
    private static List<Block> totals(DungeonModifiers.Modifiers m) {
        List<Block> out = new ArrayList<>();
        out.add(gap());
        out.add(new Block(Block.HEAD, "DIFFICULTY TOTALS", null, null, null));
        out.add(text(
                null,
                "§fEvery modifier of a difficulty bought up to its stack limit. The loot is what the key's Loot Multiplier shows; the damage is"
                        + " what all monsters gain. Both simply add up."));
        List<DungeonModifiers.Modifier> t5 = new ArrayList<>(m.common());
        t5.addAll(m.t5());
        totalsFor(out, "§eT1 to T4 dungeons", m.common());
        totalsFor(out, "§eTowers of the Crystalline Void (T5)", t5);
        return out;
    }

    private static void totalsFor(List<Block> out, String title, List<DungeonModifiers.Modifier> mods) {
        out.add(gap());
        out.add(new Block(Block.TITLE, title, null, null, null));
        List<String> present = new ArrayList<>();
        for (String d : DIFFICULTIES) if (total(mods, List.of(d)).count() > 0) present.add(d);
        out.add(text("   ", "§bEach difficulty alone"));
        for (String d : present) out.add(text("      " + diff(d) + "§f: ", totalLine(total(mods, List.of(d)))));
        out.add(text("   ", "§bCombined"));
        for (int i = 1; i < present.size(); i++) {
            List<String> upTo = present.subList(0, i + 1);
            StringBuilder name = new StringBuilder();
            for (String d : upTo) name.append(name.length() == 0 ? "" : " §f+ ").append(diff(d));
            out.add(text("      " + name + "§f: ", totalLine(total(mods, upTo))));
        }
    }

    /** "Name: how it works" with the name highlighted; a bullet without a colon stays plain. */
    private static String ability(String b) {
        int c = b.indexOf(": ");
        return c > 0 && c < 40 ? "§e" + b.substring(0, c) + "§f" + b.substring(c) : "§f" + b;
    }

    private DungeonWikiText() {}
}
