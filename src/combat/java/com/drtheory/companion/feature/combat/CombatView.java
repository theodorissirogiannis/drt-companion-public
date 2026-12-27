package com.drtheory.companion.feature.combat;

import com.drtheory.companion.core.combat.CombatRecord;
import com.drtheory.companion.core.combat.HealSources;
import com.drtheory.companion.core.combat.Names;
import com.drtheory.companion.core.combat.Proc;
import com.drtheory.companion.core.combat.Tally;
import com.drtheory.companion.core.text.Stamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** What the Combat tab lists and says about a record Pure. */
public final class CombatView {

    /** A row of the list: a session's header (no record) or one of its records. */
    public record Item(@Nullable CombatRecord record, String title, String sub, long session) {
        public boolean header() {
            return record == null;
        }
    }

    private CombatView() {}

    /**
     * The list: sessions newest first, each a header and then its PvE total, boss fights and PvP fights (the fights in the order they
     * began).
     */
    public static List<Item> items(List<CombatRecord> records) {
        Map<Long, List<CombatRecord>> by = new LinkedHashMap<>();
        for (CombatRecord r : records)
            by.computeIfAbsent(r.session, k -> new ArrayList<>()).add(r);
        List<Map.Entry<Long, List<CombatRecord>>> sessions = new ArrayList<>(by.entrySet());
        sessions.sort(Comparator.comparingLong((Map.Entry<Long, List<CombatRecord>> e) ->
                        e.getValue().stream().mapToLong(r -> r.end).max().orElse(0))
                .reversed());
        List<Item> out = new ArrayList<>();
        for (Map.Entry<Long, List<CombatRecord>> s : sessions) {
            List<CombatRecord> rs = new ArrayList<>(s.getValue());
            rs.sort(Comparator.comparingInt((CombatRecord r) -> order(r.kind)).thenComparingLong(r -> r.start));
            long first = rs.stream().mapToLong(r -> r.start).min().orElse(0);
            long dealt = rs.stream().mapToLong(r -> r.dealt.total()).sum();
            long taken = rs.stream().mapToLong(r -> r.taken.total()).sum();
            out.add(new Item(
                    null,
                    "§lSession " + Stamp.dateTime(first),
                    "§7dealt " + n(dealt) + " §8· §7taken " + n(taken),
                    s.getKey()));
            for (CombatRecord r : rs) out.add(new Item(r, title(r), sub(r), r.session));
        }
        return out;
    }

    private static int order(String kind) {
        return switch (kind) {
            case "pve" -> 0;
            case "boss" -> 1;
            case "dummy" -> 2;
            default -> 3;
        };
    }

    static String title(CombatRecord r) {
        return switch (r.kind) {
            case "pve" -> "PvE total";
            case "boss" -> "Boss: " + r.name;
            case "dummy" -> "Dummy: " + r.name;
            default -> "PvP: " + r.name;
        };
    }

    static String sub(CombatRecord r) {
        return "§7" + Stamp.time(r.start) + " §8· §a" + n(r.dealt.total()) + " §7dealt §8· §c" + n(r.taken.total())
                + " §7taken";
    }

    // ------------------------------------------------------------------ details

    /**
     * The detail lines of a record: the label first, then the value columns (right-aligned at the pane's edge by the screen); a line with
     * only a label is a heading or a note, and a heading may carry the titles of its columns. Sections: 1 the fight (started, length,
     * damage dealt and taken), 2 elemental ailments, 3 procs, then healing and the opponents.
     */
    public static List<String[]> details(CombatRecord r) {
        List<String[]> d = new ArrayList<>();
        d.add(new String[] {"§l" + title(r) + ""});
        d.add(new String[] {"Started", Stamp.full(r.start)});
        d.add(new String[] {"Length", length(Math.max(0, r.end - r.start))});
        double secs = r.combatSeconds();
        dealt(d, r, secs);
        taken(d, r, secs);
        ailments(d, r, secs);
        procs(d, r, secs);
        healing(d, r);
        shake(d, r);
        rites(d, r);
        holy(d, r);
        opponents(d, r);
        return d;
    }

    private static String[] head(String label, String... columns) {
        String[] l = new String[1 + columns.length];
        l[0] = label;
        for (int i = 0; i < columns.length; i++) l[i + 1] = "§7" + columns[i];
        return l;
    }

    private static String perSecond(long total, double secs) {
        return n(Math.round(total / Math.max(1.0, secs))) + "/s";
    }

    private static void sideRow(List<String[]> d, String label, CombatRecord.Side s, double secs) {
        d.add(new String[] {
            label,
            n(s.total()),
            perSecond(s.total(), secs),
            n(Math.round(s.total() / (double) s.hits())),
            n(Math.round(s.median()))
        });
    }

    /**
     * Section 1: damage dealt, in total ("All": main weapon, crossbow and abilities) and by what dealt it, each ability on its own line,
     * then your Thorns and Reflect (outside "All"), with DPS while in combat and the hit average and median.
     */
    private static void dealt(List<String[]> d, CombatRecord r, double secs) {
        CombatRecord.Side s = r.dealt;
        boolean sources = false;
        for (String src : Tally.SOURCES)
            sources |= r.kinds.get(src) != null && r.kinds.get(src).hits() > 0;
        if (s.hits() == 0 && !sources) return;
        d.add(head("§6Damage dealt", "Total", "Per second", "Avg hit", "Median hit"));
        if (s.hits() > 0) sideRow(d, "  All", s, secs);
        for (String kind : Tally.KINDS) {
            CombatRecord.Side k = r.kinds.get(kind);
            if (k == null || k.hits() == 0) continue;
            sideRow(d, "  " + CombatLines.kindName(kind), k, secs);
            if (kind.equals(Tally.ABILITY))
                for (Map.Entry<String, CombatRecord.Side> e : r.kinds.entrySet())
                    if (e.getKey().startsWith(Tally.ABILITY_PREFIX)
                            && e.getValue().hits() > 0)
                        sideRow(d, "    §7" + e.getKey().substring(Tally.ABILITY_PREFIX.length()), e.getValue(), secs);
        }
        for (String src : Tally.SOURCES) {
            CombatRecord.Side k = r.kinds.get(src);
            if (k != null && k.hits() > 0) sideRow(d, "  " + CombatLines.kindName(src), k, secs);
        }
        procHits(d, r, "out.", secs);
        if (s.hits() > 0) biggest(d, s);
    }

    /**
     * The hits by the damage proc they carried, each a full row: for your hits crit (the landed ✦ hits), execute, shatter, cleave and
     * crush, then the normal hits with none of them; for hits taken the crits and the rest (procs on you are not matched to a hit).
     * Ailments and other effects are no damage procs: their hits are in section 2.
     */
    private static void procHits(List<String[]> d, CombatRecord r, String side, double secs) {
        if (side.equals("out.") && !r.pcombo.isEmpty()) {
            combos(d, r, secs);
            return;
        }
        boolean head = false;
        List<String> keys = new ArrayList<>();
        for (Proc p : Proc.values())
            if (p.key().startsWith(side) && (p.addsDamage() || p == Proc.IN_CRIT)) keys.add(p.key());
        keys.add(side + "plain");
        for (String key : keys) {
            CombatRecord.Side k = r.phits.get(key);
            if (k == null || k.hits() == 0) continue;
            if (!head) {
                d.add(new String[] {"§7  By proc"});
                head = true;
            }
            sideRow(d, "  " + procHitLabel(key), k, secs);
        }
    }

    /**
     * Your hits by what they carried, one part per weapon ("By proc, main weapon", "By proc, crossbow", then abilities): a row per
     * combination of damage procs, and per effect that raised it ("Crit", "Crit (+ Scorch)", "Crit + Crush", "Normal hit"), fewest
     * procs first.
     */
    private static void combos(List<String[]> d, CombatRecord r, double secs) {
        for (String kind : Tally.KINDS) {
            List<Map.Entry<String, CombatRecord.Side>> rows = new ArrayList<>();
            for (Map.Entry<String, CombatRecord.Side> e : r.pcombo.entrySet())
                if (e.getKey().startsWith(kind + ".") && e.getValue().hits() > 0) rows.add(e);
            if (rows.isEmpty()) continue;
            rows.sort(Comparator.comparingInt((Map.Entry<String, CombatRecord.Side> e) -> comboRank(e.getKey()))
                    .thenComparing(Map.Entry::getKey));
            d.add(new String[] {"§7  By proc, " + CombatLines.kindName(kind).toLowerCase(Locale.ROOT)});
            for (Map.Entry<String, CombatRecord.Side> e : rows)
                sideRow(d, "    " + comboLabel(e.getKey().substring(kind.length() + 1)), e.getValue(), secs);
        }
    }

    /** Normal hits first, then by the number of procs, then by the effects (none, Scorch, Strength, both). */
    private static int comboRank(String key) {
        String c = key.substring(key.indexOf('.') + 1);
        int at = c.indexOf('@');
        String procs = at < 0 ? c : c.substring(0, at);
        int n = procs.equals("plain") ? 0 : procs.split("\\+").length;
        return n * 10 + (at < 0 ? 0 : c.substring(at + 1).split("\\+").length);
    }

    /** {@code crit+crush@scorch} to "Crit + Crush (+ Scorch)", {@code plain} to "Normal hit". */
    static String comboLabel(String combo) {
        int at = combo.indexOf('@');
        String procs = at < 0 ? combo : combo.substring(0, at);
        List<String> names = new ArrayList<>();
        if (procs.equals("plain")) names.add("Normal hit");
        else
            for (String k : procs.split("\\+")) {
                String name = k;
                for (Proc p : Proc.values()) if (p.key().equals("out." + k)) name = p.shortLabel();
                names.add(name);
            }
        String label = String.join(" + ", names);
        if (at < 0) return label;
        List<String> effects = new ArrayList<>();
        for (String e : combo.substring(at + 1).split("\\+")) effects.add(envLabel(e));
        return label + " (+ " + String.join(" + ", effects) + ")";
    }

    /** "out.crit" to "Critical hit", "out.plain" and "in.plain" to "Normal hit". */
    static String procHitLabel(String key) {
        if (key.endsWith(".plain")) return "Normal hit";
        for (Proc p : Proc.values()) if (p.key().equals(key)) return p.label();
        return key;
    }

    /** Damage taken: All (from mobs and players), then each environment source on its own line (outside All). */
    private static void taken(List<String[]> d, CombatRecord r, double secs) {
        CombatRecord.Side s = r.taken;
        if (s.hits() == 0 && r.env.isEmpty()) return;
        d.add(head("§6Damage taken", "Total", "Per second", "Avg hit", "Median hit"));
        if (s.hits() > 0) sideRow(d, "  All", s, secs);
        for (Map.Entry<String, CombatRecord.Side> e : r.env.entrySet())
            if (e.getValue().hits() > 0) sideRow(d, "  " + envLabel(e.getKey()), e.getValue(), secs);
        procHits(d, r, "in.", secs);
        if (s.hits() > 0) biggest(d, s);
    }

    /** "IN FIRE" to "In fire". */
    static String envLabel(String source) {
        String l = source.toLowerCase(Locale.ROOT);
        return l.isEmpty() ? l : Character.toUpperCase(l.charAt(0)) + l.substring(1);
    }

    private static void biggest(List<String[]> d, CombatRecord.Side s) {
        d.add(new String[] {"  Biggest hit", n(s.biggest()), "", "", ""}); // under Total
    }

    /** Section 2: per ailment, the damage of your hits on targets while afflicted (by main weapon and crossbow), with the estimated extra beside it. */
    private static void ailments(List<String[]> d, CombatRecord r, double secs) {
        boolean head = false;
        for (Proc a : Tally.AILMENTS) {
            String key = a.key().substring(4);
            CombatRecord.Ail all = r.ail.get(key);
            if (all == null || all.hits() == 0) continue;
            if (!head) {
                d.add(head("§62. Elemental ailments", "Damage", "Per hit", "Per second", "Extra (est.)"));
                d.add(new String[] {
                    "§7  Your hits on a target while it is afflicted; for Chill and Purify its hits on you"
                });
                head = true;
            }
            String ek = extraKey(key);
            Double extra = ek == null ? null : r.est.get(ek);
            d.add(new String[] {
                "  " + a.label() + (a == Proc.OUT_PURIFY || a == Proc.OUT_CHILL ? ", their hits on you" : ""),
                n(all.total()),
                n(Math.round(all.total() / (double) all.hits())),
                perSecond(all.total(), secs),
                extra != null && extra >= 1 ? "+" + n(Math.round(extra)) : ""
            });
            for (String kind : List.of(Tally.MAIN, Tally.CROSSBOW)) {
                CombatRecord.Ail k = r.ail.get(kind + "." + key);
                if (k != null && k.hits() > 0 && !k.equals(all))
                    d.add(new String[] {
                        "    §7" + CombatLines.kindName(kind),
                        "§7" + n(k.total()),
                        "§7" + n(Math.round(k.total() / (double) k.hits())),
                        "§7" + perSecond(k.total(), secs)
                    });
            }
        }
    }

    /**
     * The estimate shown as an ailment's "Extra (est.)": what your ailment on them changed (Scorch, Shock and Void added; your Chill and
     * Purify prevented of their damage, your Poison blocked of their regeneration).
     */
    static @Nullable String extraKey(String ailment) {
        return switch (ailment) {
            case "scorch", "shock", "void" -> ailment;
            case "chill", "poison", "purify" -> ailment + "Opp";
            default -> null;
        };
    }

    /** Shake It Off: how many ailments it cleared early, by ailment, and the seconds of them it removed. */
    private static void shake(List<String[]> d, CombatRecord r) {
        long count = 0, ms = 0;
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, CombatRecord.Ail> e : r.shake.entrySet()) {
            count += e.getValue().hits();
            ms += e.getValue().total();
            String k = e.getKey();
            parts.add(k.substring(0, 1).toUpperCase(Locale.ROOT) + k.substring(1) + " "
                    + e.getValue().hits());
        }
        if (count == 0) return;
        d.add(head("§6Shake It Off"));
        d.add(new String[] {
            "  " + count + (count == 1 ? " ailment" : " ailments") + " cleared (" + String.join(", ", parts) + ") · "
                    + CombatLines.seconds(ms) + " of ailments removed"
        });
    }

    /** Death Rites: the procs (an estimate from the cooldown overlay) and the seconds they took off Death's Grasp. */
    private static void rites(List<String[]> d, CombatRecord r) {
        CombatRecord.Ail a = r.rites.get(Tally.RITES);
        if (a == null || a.hits() == 0) return;
        d.add(head("§6Death Rites"));
        d.add(new String[] {
            "  " + a.hits() + (a.hits() == 1 ? " proc" : " procs") + " · -" + CombatLines.seconds(a.total())
                    + " cooldown"
        });
    }

    /** Holy Blessing: the heals that looked doubled (an estimate: DR prints no marker) and the HP the doubling gave, by source. */
    private static void holy(List<String[]> d, CombatRecord r) {
        long count = 0, hp = 0;
        for (CombatRecord.Ail a : r.holy.values()) {
            count += a.hits();
            hp += a.total();
        }
        if (count == 0) return;
        d.add(head("§6Holy Blessing (est.)"));
        d.add(new String[] {"  " + count + " doubled " + (count == 1 ? "heal" : "heals") + " · +" + n(hp) + " HP"});
        if (r.holy.size() > 1)
            for (String src : HealSources.ALL) {
                CombatRecord.Ail a = r.holy.get(src);
                if (a != null && a.hits() > 0)
                    d.add(new String[] {"  " + HealSources.label(src), "+" + n(a.total()) + " HP", n(a.hits())});
            }
    }

    private static void healing(List<String[]> d, CombatRecord r) {
        boolean head = false;
        for (String src : HealSources.ALL) {
            CombatRecord.Ail h = r.heals.get(src);
            if (h == null || h.total() == 0) continue;
            if (!head) {
                d.add(head("§6Healing received", "Total", "Heals"));
                head = true;
            }
            d.add(new String[] {"  " + HealSources.label(src), "+" + n(h.total()) + " HP", n(h.hits())});
        }
        if (!head && r.healCount > 0) {
            d.add(head("§6Healing received", "Total", "Heals"));
            d.add(new String[] {"  Potions", "+" + n(r.healTotal) + " HP", n(r.healCount)});
        }
    }

    /** The headings of the proc groups, in the order {@link Proc} lists them. */
    private static final String[] PROC_GROUPS = {
        "Your hits on them", "Their hits on you", "Your defence (what you avoided)", "Their defence (what they avoided)"
    };

    /** Section 3: every proc with its count, its rate per minute in combat, and for your hits the count by main weapon and crossbow. */
    private static void procs(List<String[]> d, CombatRecord r, double secs) {
        if (r.procs.isEmpty()) {
            if (r.dealt.hits() + r.taken.hits() >= 3)
                d.add(new String[] {"§7No procs seen: turn on combat messages in /toggles"});
            return;
        }
        d.add(head("§63. Procs", "Count", "Landed", "Per minute", "Main weapon", "Crossbow"));
        for (int g = 0; g < PROC_GROUPS.length; g++) {
            boolean head = false;
            for (Proc p : Proc.values()) {
                long c = r.count(p);
                if (c == 0 || group(p) != g) continue;
                if (!head) {
                    d.add(new String[] {"§e" + PROC_GROUPS[g]});
                    head = true;
                }
                d.add(new String[] {
                    "  " + p.label(),
                    n(c),
                    landed(r, p),
                    rate(c, secs),
                    p.mine() ? kcount(r, Tally.MAIN, p) : "",
                    p.mine() ? kcount(r, Tally.CROSSBOW, p) : ""
                });
            }
        }
    }

    /**
     * How many of the proc's notices came with a hit that dealt damage: for your crit the hits with the ✦ mark (a rolled crit can be
     * dodged or blocked), for execute, shatter, cleave and crush the hits they were matched to; blank for the other procs.
     */
    static String landed(CombatRecord r, Proc p) {
        if (p == Proc.OUT_CRIT) return r.dealt.crits() > 0 ? n(r.dealt.crits()) : "";
        if (!p.mine() || !p.addsDamage()) return "";
        CombatRecord.Side s = r.phits.get(p.key());
        return s == null ? "" : n(s.hits());
    }

    private static String kcount(CombatRecord r, String kind, Proc p) {
        Long c = r.kprocs.get(kind + "." + p.key());
        return c == null ? "" : n(c);
    }

    /** "3.1/min". */
    static String rate(long count, double secs) {
        return String.format(Locale.ROOT, "%.1f/min", count * 60.0 / Math.max(1.0, secs));
    }

    /** The index of the proc's group in {@link #PROC_GROUPS}. */
    private static int group(Proc p) {
        if (p.mine()) return 0;
        if (p.theirs()) return 1;
        return p.name().startsWith("MY_") ? 2 : 3;
    }

    /** What a group of opponents did and took together: the type's name, its totals and how many of your procs hit it. */
    record Group(String type, CombatRecord.Side dealt, CombatRecord.Side taken, long procs) {}

    /**
     * The opponents grouped by {@link MobTypes#of type} (a player is its own group, a damage source such as fall is left out), biggest fight
     * first. The kinds of one type (Fiendish Skeleton, Wicked Skeleton) are one line.
     */
    static List<Group> groups(CombatRecord r) {
        Map<String, Group> by = new LinkedHashMap<>();
        boolean pvp = r.kind.equals("pvp");
        for (CombatRecord.Opp o : r.opps) {
            if (!pvp && Names.environment(o.name())) continue;
            String type = pvp ? o.name() : MobTypes.of(Names.clean(o.name())); // older rows kept the element mark
            if (type.isEmpty()) type = o.name();
            long procs = o.procs().entrySet().stream()
                    .filter(e -> e.getKey().startsWith("out."))
                    .mapToLong(Map.Entry::getValue)
                    .sum();
            Group g = by.get(type);
            by.put(
                    type,
                    g == null
                            ? new Group(type, o.dealt(), o.taken(), procs)
                            : new Group(type, plus(g.dealt, o.dealt()), plus(g.taken, o.taken()), g.procs + procs));
        }
        List<Group> out = new ArrayList<>(by.values());
        out.sort(Comparator.comparingLong((Group g) -> g.dealt.total() + g.taken.total())
                .reversed());
        return out;
    }

    private static CombatRecord.Side plus(CombatRecord.Side a, CombatRecord.Side b) {
        long[] s = new long[a.samples().length + b.samples().length];
        System.arraycopy(a.samples(), 0, s, 0, a.samples().length);
        System.arraycopy(b.samples(), 0, s, a.samples().length, b.samples().length);
        return new CombatRecord.Side(
                a.total() + b.total(),
                a.hits() + b.hits(),
                Math.max(a.biggest(), b.biggest()),
                a.crits() + b.crits(),
                a.critSum() + b.critSum(),
                a.plainHits() + b.plainHits(),
                a.plainSum() + b.plainSum(),
                s);
    }

    /** Per mob type (or per player in a PvP fight): the damage dealt to it, taken from it, and how many of your procs hit it. */
    private static void opponents(List<String[]> d, CombatRecord r) {
        List<Group> groups = groups(r);
        if (groups.isEmpty()) return;
        d.add(head(r.kind.equals("pvp") ? "§6Per player" : "§6Per mob type", "Dealt", "Taken", "Your procs"));
        int shown = 0;
        for (Group g : groups) {
            if (shown++ >= 15) break;
            d.add(new String[] {"  " + g.type, n(g.dealt.total()), n(g.taken.total()), n(g.procs)});
        }
    }

    static String length(long ms) {
        long s = ms / 1000;
        return s >= 3600
                ? String.format(Locale.ROOT, "%dh %02dm", s / 3600, s / 60 % 60)
                : String.format(Locale.ROOT, "%dm %02ds", s / 60, s % 60);
    }

    static String n(long v) {
        return String.format(Locale.ROOT, "%,d", v);
    }
}
