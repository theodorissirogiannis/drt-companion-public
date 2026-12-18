package com.drtheory.companion.feature.combat;

import com.drtheory.companion.core.combat.CombatRecord;
import com.drtheory.companion.core.combat.HealSources;
import com.drtheory.companion.core.combat.Names;
import com.drtheory.companion.core.combat.Proc;
import com.drtheory.companion.core.combat.Tally;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.feature.hud.CombatLines;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** What the Combat tab lists and says about a record (Beta). Pure. */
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
            default -> 2;
        };
    }

    static String title(CombatRecord r) {
        return switch (r.kind) {
            case "pve" -> "PvE total";
            case "boss" -> "Boss: " + r.name;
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
     * damage dealt and taken), 2 elemental ailments, 3 procs, then healing, estimates and the opponents.
     */
    public static List<String[]> details(CombatRecord r) {
        List<String[]> d = new ArrayList<>();
        d.add(new String[] {"§l" + title(r) + " §6(Beta)"});
        d.add(new String[] {"Started", Stamp.full(r.start)});
        d.add(new String[] {"Length", length(Math.max(0, r.end - r.start))});
        double secs = r.combatSeconds();
        dealt(d, r, secs);
        taken(d, r, secs);
        ailments(d, r, secs);
        procs(d, r, secs);
        healing(d, r);
        estimates(d, r, secs);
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

    /** Section 1: damage dealt, in total and by what dealt it (main weapon, crossbow, ability), with DPS while in combat and the hit average and median. */
    private static void dealt(List<String[]> d, CombatRecord r, double secs) {
        CombatRecord.Side s = r.dealt;
        if (s.hits() == 0) return;
        d.add(head("§6Damage dealt", "Total", "Per second", "Avg hit", "Median hit"));
        sideRow(d, "  All", s, secs);
        for (String kind : Tally.KINDS) {
            CombatRecord.Side k = r.kinds.get(kind);
            if (k != null && k.hits() > 0) sideRow(d, "  " + CombatLines.kindName(kind), k, secs);
        }
        biggest(d, s);
    }

    private static void taken(List<String[]> d, CombatRecord r, double secs) {
        CombatRecord.Side s = r.taken;
        if (s.hits() == 0) return;
        d.add(head("§6Damage taken", "Total", "Per second", "Avg hit", "Median hit"));
        sideRow(d, "  All", s, secs);
        biggest(d, s);
    }

    private static void biggest(List<String[]> d, CombatRecord.Side s) {
        d.add(new String[] {"  Biggest hit", n(s.biggest())});
        if (s.crits() > 0 && s.plainHits() > 0)
            d.add(new String[] {
                "  Critical / plain average hit", n(Math.round(s.critAvg())) + " / " + n(Math.round(s.plainAvg()))
            });
    }

    /** Section 2: per ailment, the damage of your hits on targets while afflicted (by main weapon and crossbow), with the estimated extra beside it. */
    private static void ailments(List<String[]> d, CombatRecord r, double secs) {
        boolean head = false;
        for (Proc a : Tally.AILMENTS) {
            String key = a.key().substring(4);
            CombatRecord.Ail all = r.ail.get(key);
            if (all == null || all.hits() == 0) continue;
            if (!head) {
                d.add(head("§62. Elemental ailments (Beta)", "Damage", "Per hit", "Per second", "Extra (est.)"));
                d.add(new String[] {"§7  Your hits on a target while it is afflicted"});
                head = true;
            }
            Double extra = r.est.get(key);
            d.add(new String[] {
                "  " + a.label(),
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

    private static void healing(List<String[]> d, CombatRecord r) {
        boolean head = false;
        for (String src : HealSources.ALL) {
            CombatRecord.Ail h = r.heals.get(src);
            if (h == null || h.total() == 0) continue;
            if (!head) {
                d.add(head("§6Healing received (Beta)", "Total", "Heals"));
                head = true;
            }
            d.add(new String[] {"  " + HealSources.label(src), "+" + n(h.total()) + " HP", n(h.hits())});
        }
        if (!head && r.healCount > 0) {
            d.add(head("§6Healing received (Beta)", "Total", "Heals"));
            d.add(new String[] {"  Potions", "+" + n(r.healTotal) + " HP", n(r.healCount)});
        }
    }

    private static void estimates(List<String[]> d, CombatRecord r, double secs) {
        boolean head = false;
        for (Map.Entry<String, Double> e : r.est.entrySet()) {
            if (e.getValue() < 1) continue;
            if (r.ail.containsKey(e.getKey())) continue; // shown as the extra of its ailment
            if (!head) {
                d.add(head("§6Estimates (Beta)", "Total", "Per second"));
                head = true;
            }
            d.add(new String[] {
                "  " + label(e.getKey()),
                sign(e.getKey()) + n(Math.round(e.getValue())),
                n(Math.round(e.getValue() / secs)) + "/s"
            });
        }
    }

    private static String label(String key) {
        return switch (key) {
            case "purify" -> "Purify, damage lost";
            case "resistance" -> "Resistance, damage prevented";
            case "scorch" -> "Scorch, extra damage";
            case "strength" -> "Strength, extra damage";
            case "shock" -> "Shock, extra damage";
            case "poison" -> "Poison, healing blocked (about)";
            case "chill" -> "Chill, damage lost (about)";
            default -> "Void, extra damage";
        };
    }

    private static String sign(String key) {
        return key.equals("purify") || key.equals("resistance") || key.equals("chill") || key.equals("poison")
                ? "-"
                : "+";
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
        d.add(head("§63. Procs (Beta)", "Count", "Per minute", "Main weapon", "Crossbow"));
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
                    rate(c, secs),
                    p.mine() ? kcount(r, Tally.MAIN, p) : "",
                    p.mine() ? kcount(r, Tally.CROSSBOW, p) : ""
                });
            }
        }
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
            String type = pvp ? o.name() : MobTypes.of(o.name());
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
        d.add(head(r.kind.equals("pvp") ? "§6Per player (Beta)" : "§6Per mob type", "Dealt", "Taken", "Your procs"));
        int shown = 0;
        for (Group g : groups) {
            if (shown++ >= 15) break;
            d.add(new String[] {"  " + g.type, n(g.dealt.total()), n(g.taken.total()), n(g.procs)});
        }
    }

    static String length(long ms) {
        long s = ms / 1000;
        return s >= 3600
                ? String.format("%dh %02dm", s / 3600, s / 60 % 60)
                : String.format("%dm %02ds", s / 60, s % 60);
    }

    static String n(long v) {
        return String.format("%,d", v);
    }
}
