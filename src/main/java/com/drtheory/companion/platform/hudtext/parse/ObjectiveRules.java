package com.drtheory.companion.platform.hudtext.parse;

import com.drtheory.companion.platform.hudtext.parse.DrPanels.Kind;
import com.drtheory.companion.platform.hudtext.parse.DrPanels.Objective;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The objectives of DR's panel: after "OBJECTIVES" each entry is an icon, its title, then rows: "Resources 0/750"
 * (frac), "14m 39s" (timer, counting down between DR's updates) or a plain line (text), and the colour swatches of its
 * card or bar. {@link QuestRules} reads a quest first; the tokens after it go through {@link #OBJECTIVE}.
 */
final class ObjectiveRules {

    private ObjectiveRules() {}

    private static final Pattern LABELLED = Pattern.compile("^(.*?)\\s*(\\d[\\d,]*) ?/ ?(\\d[\\d,]*)$");
    private static final Pattern TIMER = Pattern.compile("^(?:(\\d+)h\\s*)?(?:(\\d+)m\\s*)?(?:(\\d+)s)?$");

    /** The entry being read: its icon and title come first, a plain line waits in {@code pending} for what follows. */
    static final class State {
        final DrPanels.Panel out;
        final long seen = System.currentTimeMillis();
        Objective cur;
        String icon, pending;
        boolean newEntry;

        State(DrPanels.Panel out) {
            this.out = out;
        }
    }

    /** The tokens of an entry, in the order the old chain tried them. */
    static final List<TokenRule<State>> OBJECTIVE = List.of(
            TokenRule.when("objective.swatch", (st, s, m) -> s.startsWith("%"), (st, s, m) -> swatch(st, s)),
            TokenRule.when("objective.icon", (st, s, m) -> s.startsWith("#"), (st, s, m) -> icon(st, s)),
            TokenRule.when("objective.head", (st, s, m) -> s.equals("@HEAD"), (st, s, m) -> {}),
            TokenRule.when("objective.title", (st, s, m) -> st.newEntry || st.cur == null, (st, s, m) -> title(st, s)),
            TokenRule.matching(
                    "objective.timer",
                    TIMER,
                    (st, s, m) -> !s.isEmpty() && (m.group(1) != null || m.group(2) != null || m.group(3) != null),
                    (st, s, m) -> timer(st, s, m)),
            TokenRule.matching("objective.fraction", LABELLED, (st, s, m) -> fraction(st, m)),
            TokenRule.when(
                    "objective.wrapped-name", (st, s, m) -> wrapsName(st, s), (st, s, m) -> st.cur.title += sep(s) + s),
            TokenRule.when("objective.text", (st, s, m) -> true, (st, s, m) -> text(st, s)));

    /** The entries of the panel from its "OBJECTIVES" token (at {@code r.i}) to the party or the end. */
    static void read(PanelRules.Reader r) {
        r.out.objectives = true;
        int questAt = r.i;
        r.i++;
        QuestRules.Found quest = QuestRules.questAt(r.p, r.seq, questAt);
        if (quest != null) { // any objective after the quest (its own icon) is read below as usual
            r.i = quest.end();
            r.out.goals.add(quest.quest());
        }
        readLoop(r);
    }

    /** The entries of a panel that has no "OBJECTIVES" header (a dungeon's), from the first entry's icon at {@code r.i}. */
    static void readEntries(PanelRules.Reader r) {
        r.out.objectives = true;
        readLoop(r);
    }

    private static void readLoop(PanelRules.Reader r) {
        State st = new State(r.out);
        while (r.more() && !r.seq.get(r.i).startsWith("PARTY")) TokenRule.first(OBJECTIVE, st, r.seq.get(r.i++));
        flush(st.cur, st.pending);
        for (Objective o : r.out.goals) rejoinTitle(o);
    }

    private static void swatch(State st, String s) {
        if (st.cur == null || st.newEntry) return;
        String[] f = s.substring(1).split(":");
        st.cur.swatches.merge(
                Integer.parseInt(f[1]) * 10 + Integer.parseInt(f[2]), Integer.parseInt(f[0]), Integer::sum);
    }

    private static void icon(State st, String s) {
        if (s.startsWith("#top_bar")) return;
        st.icon = s.substring(1);
        st.newEntry = true;
    }

    /** The first text after an icon: the objective's title. */
    private static void title(State st, String s) {
        if (st.pending != null && st.cur != null) st.cur.rows.add(new Object[] {"text", st.pending});
        st.pending = null;
        st.cur = new Objective();
        st.cur.title = s;
        st.cur.icon = st.icon;
        st.out.goals.add(st.cur);
        st.newEntry = false;
        st.icon = null;
    }

    private static void timer(State st, String s, Matcher tm) {
        flush(st.cur, st.pending);
        st.pending = null;
        long secs = (tm.group(1) != null ? Long.parseLong(tm.group(1)) * 3600 : 0)
                + (tm.group(2) != null ? Long.parseLong(tm.group(2)) * 60 : 0)
                + (tm.group(3) != null ? Long.parseLong(tm.group(3)) : 0);
        st.cur.rows.add(new Object[] {"timer", s, secs, st.seen});
    }

    private static void fraction(State st, Matcher lm) {
        String label = !lm.group(1).isEmpty()
                ? lm.group(1)
                : st.pending != null ? st.pending : "skull".equals(st.cur.icon) ? "Spawn" : "";
        if (!lm.group(1).isEmpty()) flush(st.cur, st.pending);
        st.pending = null;
        st.cur.rows.add(new Object[] {
            "frac",
            label,
            Long.parseLong(lm.group(2).replace(",", "")),
            Long.parseLong(lm.group(3).replace(",", ""))
        });
    }

    /** A named elite's name wraps around its spawn count: "Mitsuki" 0/100 "The Dominator". */
    private static boolean wrapsName(State st, String s) {
        return "skull".equals(st.cur.icon)
                && !s.contains(":")
                && st.cur.rows.size() <= 1
                && st.pending == null
                && !st.cur.rows.isEmpty();
    }

    private static void text(State st, String s) {
        if (st.pending != null) flush(st.cur, st.pending);
        st.pending = s;
    }

    /** A leftover text line: joins the previous plain line when that one reads on ("Slay demons before the" + "boss emerges"). */
    static void flush(Objective cur, String text) {
        if (cur == null || text == null) return;
        if (!cur.rows.isEmpty()) {
            Object[] last = cur.rows.get(cur.rows.size() - 1);
            if ("text".equals(last[0]) && !((String) last[1]).contains(":") && Character.isLowerCase(text.charAt(0))) {
                last[1] = last[1] + " " + text;
                return;
            }
        }
        cur.rows.add(new Object[] {"text", text});
    }

    /** Between the two halves of a wrapped elite name: "Mitsuki, The Dominator" but "The King of Greed". */
    private static String sep(String second) {
        return second.startsWith("The ") ? ", " : " ";
    }

    /**
     * DR wraps a long title around the other texts of its entry. Put it back together from the rows the reader made:
     * a dungeon's "The Bandit, 1m 1s, Trove" (title, timer, name's end), a named elite's "The King of, 0/100, Greed"
     * (the spawn count labelled "Spawn"), a live elite's "Active Mitsuki, The Dominator". A Hot Zone's place after
     * its timer is not a wrap: only a dungeon (rows "Killed …") joins it.
     */
    static void rejoinTitle(Objective o) {
        if (o.kind == Kind.QUEST) return; // read whole by questAt
        Kind k = DrPanels.classify(o);
        o.kind = k;
        if (k == Kind.DUNGEON) rejoinDungeon(o);
        else if (k == Kind.NAMED_ELITE) rejoinElite(o);
    }

    private static void rejoinDungeon(Objective o) {
        if (o.rows.size() < 2 || !"timer".equals(o.rows.get(0)[0]) || !"text".equals(o.rows.get(1)[0])) return;
        String s = (String) o.rows.get(1)[1];
        if (s.contains(":") || s.startsWith("Extra lives")) return;
        o.title = o.title + " " + s;
        o.rows.remove(1);
    }

    private static void rejoinElite(Objective o) {
        if (!o.rows.isEmpty() && "frac".equals(o.rows.get(0)[0])) {
            Object[] f = o.rows.get(0);
            if (((String) f[1]).isEmpty()) f[1] = "Spawn";
            if (o.rows.size() >= 2
                    && "text".equals(o.rows.get(1)[0])
                    && !((String) o.rows.get(1)[1]).contains(":")
                    && !o.title.endsWith(" " + o.rows.get(1)[1])) {
                o.title = o.title + sep((String) o.rows.get(1)[1]) + o.rows.get(1)[1];
                o.rows.remove(1);
            }
        } else if (o.title.startsWith("Active ") && o.rows.size() == 1 && "text".equals(o.rows.get(0)[0])) {
            o.title = o.title + sep((String) o.rows.get(0)[1]) + o.rows.get(0)[1];
            o.rows.clear();
        }
    }
}
