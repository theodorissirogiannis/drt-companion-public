package com.drtheory.companion.platform.hudtext.parse;

import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.hudtext.parse.DrPanels.Kind;
import com.drtheory.companion.platform.hudtext.parse.DrPanels.Objective;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A quest in the objectives panel: after "OBJECTIVES" DR draws the quest's name in faux bold, one text per word ("A",
 * "New", "Beginning"), with no icon, then a rolling list of the last few steps, oldest first. DR wraps every step over
 * several texts (the wrap is not marked, see {@link #stepEnds}); "NEW" is inserted mid-step before the newest step's
 * second fragment; the newest step may end with a progress "0/3". The name words, the texts after them and the steps
 * are each read by an ordered table of {@link TokenRule}s.
 */
public final class QuestRules {

    private QuestRules() {}

    private static final Pattern NAME_WORD = Pattern.compile("^[\\p{L}][\\p{L}'’-]*$");
    private static final Pattern PROGRESS = Pattern.compile("^(\\d[\\d,]*) ?/ ?(\\d[\\d,]*)$");
    private static final Set<String> CONNECTORS = Set.of(
            "the", "a", "an", "at", "in", "on", "to", "of", "for", "from", "with", "and", "or", "your", "his", "her",
            "their", "its", "into", "by", "near", "all", "any", "that", "this", "these", "those", "before", "after",
            "until", "as");

    /** A quest entry (kind QUEST, title = the name words, rows {"step", text, state, isNew, cur, max}) and the index after it. */
    record Found(Objective quest, int end) {}

    // ------------------------------------------------------------------ the quest's name words

    static final class Name {
        final DrHudText.Parsed p;
        final List<String> seq;
        final boolean anyBold;
        final List<String> words = new ArrayList<>();
        int i;
        boolean done;

        Name(DrHudText.Parsed p, List<String> seq, int i) {
            this.p = p;
            this.seq = seq;
            this.i = i;
            this.anyBold = anyBold(p, seq, i);
        }
    }

    /** Whether any text up to the party is in faux bold (then only bold texts are name words). */
    private static boolean anyBold(DrHudText.Parsed p, List<String> seq, int from) {
        for (int k = from; k < seq.size() && !seq.get(k).startsWith("PARTY"); k++)
            if (p.bold.contains(k) && !seq.get(k).startsWith("%") && !seq.get(k).startsWith("#")) return true;
        return false;
    }

    static final List<TokenRule<Name>> NAME_WORDS = List.of(
            TokenRule.when("name.swatch", (n, s, m) -> s.startsWith("%"), (n, s, m) -> {}),
            TokenRule.when(
                    "name.end",
                    (n, s, m) -> s.startsWith("#") || s.equals("@HEAD") || s.startsWith("PARTY"),
                    (n, s, m) -> n.done = true),
            TokenRule.when(
                    "name.not-a-word",
                    (n, s, m) -> n.anyBold
                            ? !n.p.bold.contains(n.i)
                            : !NAME_WORD.matcher(s).matches(),
                    (n, s, m) -> n.done = true),
            TokenRule.when("name.word", (n, s, m) -> true, (n, s, m) -> n.words.add(s)));

    // ------------------------------------------------------------------ the texts after the name

    static final class Body {
        final boolean marked;
        final List<String> texts = new ArrayList<>();
        boolean checks, stop, notAQuest;

        Body(boolean marked) {
            this.marked = marked;
        }
    }

    static final List<TokenRule<Body>> BODY = List.of(
            // the current step's progress bar; its count follows as "0/3"
            TokenRule.when("body.bar", (b, s, m) -> s.startsWith("%") || s.startsWith("#top_bar"), (b, s, m) -> {}),
            TokenRule.when("body.check", (b, s, m) -> s.equals("#check"), (b, s, m) -> {
                b.checks = true;
                b.texts.add(s);
            }),
            // the next objective's icon ends a marked quest; inside an unmarked one it means: not this shape
            TokenRule.when("body.icon", (b, s, m) -> s.startsWith("#") || s.equals("@HEAD"), (b, s, m) -> {
                b.stop = true;
                b.notAQuest = !b.marked;
            }),
            TokenRule.when("body.text", (b, s, m) -> true, (b, s, m) -> b.texts.add(s)));

    /**
     * The quest after "OBJECTIVES" (at {@code at}), or null when the entry is not a quest (an icon follows, or no name
     * words). Live 26.3 bars draw a diamond before the quest's name, and the Headhunter entry starts with the same icon.
     * Since DR's quest rework the Headhunter's title is bold too, so neither the icon nor the bold name tells them apart:
     * an entry is not a quest when its title is one of DR's own objective cards ({@link #isCard}) or when it lists
     * several labelled counts ("Resources 176/750", "Altars 0/1", ...), as a card does; a quest has one count at most
     * (its current step's).
     */
    static Found questAt(DrHudText.Parsed p, List<String> seq, int at) {
        int n = seq.size();
        int i = skipSwatches(seq, at + 1);
        boolean marked = i < n && seq.get(i).equals("#diamond");
        if (marked) {
            i = skipSwatches(seq, i + 1);
            if (i >= n || !p.bold.contains(i)) return null;
        }
        Name name = new Name(p, seq, i);
        while (name.i < n && !name.done) {
            TokenRule.first(NAME_WORDS, name, seq.get(name.i));
            if (!name.done) name.i++;
        }
        if (name.words.isEmpty() || isCard(String.join(" ", name.words))) return null;
        int end = name.i;
        if (!marked
                && end < n
                && (seq.get(end).startsWith("#") && !seq.get(end).equals("#check")
                        || seq.get(end).equals("@HEAD"))) return null;
        Body body = new Body(marked);
        while (end < n && !seq.get(end).startsWith("PARTY")) {
            TokenRule.first(BODY, body, seq.get(end));
            if (body.stop) break;
            end++;
        }
        if (body.notAQuest || (!body.checks && counts(body.texts) >= 2)) return null;
        Objective o = new Objective();
        o.title = String.join(" ", name.words);
        o.kind = Kind.QUEST;
        o.rows.addAll(body.checks || marked ? markedSteps(body.texts) : steps(body.texts));
        return new Found(o, end);
    }

    /** Whether {@code title} is one of DR's own objective cards (Headhunter, Hot Zone, ...), which are no quests. */
    private static boolean isCard(String title) {
        Objective o = new Objective();
        o.title = title;
        Kind k = DrPanels.classify(o);
        return k != Kind.OTHER && k != Kind.DUNGEON && k != Kind.NAMED_ELITE;
    }

    /** How many texts are a count ("176/750"). */
    private static int counts(List<String> texts) {
        int n = 0;
        for (String t : texts) if (PROGRESS.matcher(t).matches()) n++;
        return n;
    }

    private static int skipSwatches(List<String> seq, int from) {
        int i = from;
        while (i < seq.size() && seq.get(i).startsWith("%")) i++;
        return i;
    }

    // ------------------------------------------------------------------ steps

    /**
     * The steps of a quest as live 26.3 bars mark them: every finished step is a check icon followed by exactly one
     * text; the texts after the last finished step are the current step, wrapped over several texts, with "NEW"
     * inserted when it is new and its count ("0/3") last. Rows as in {@link #steps}; the finished ones state 0, the
     * current one 1.
     */
    static List<Object[]> markedSteps(List<String> texts) {
        List<Object[]> out = new ArrayList<>();
        StringBuilder cur = null;
        boolean curNew = false, done = false;
        long have = -1, need = 0;
        for (String s : texts) {
            if (s.equals("#check")) {
                done = true;
                continue;
            }
            if (done) {
                out.add(step(s, false));
                done = false;
                continue;
            }
            if (s.equals("NEW")) {
                curNew = true;
                continue;
            }
            Matcher pm = PROGRESS.matcher(s);
            if (pm.matches()) {
                have = Long.parseLong(pm.group(1).replace(",", ""));
                need = Long.parseLong(pm.group(2).replace(",", ""));
                continue;
            }
            if (cur == null) cur = new StringBuilder(s);
            else cur.append(' ').append(s);
        }
        if (cur != null) {
            Object[] c = step(cur, curNew);
            c[2] = 1;
            c[4] = have;
            c[5] = need;
            out.add(c);
        }
        return out;
    }

    /** The steps being read: the finished ones, the fragments of the current one and whether "NEW" flagged it. */
    static final class Steps {
        final List<String> texts;
        final List<Object[]> out = new ArrayList<>();
        StringBuilder cur;
        boolean curNew;
        int i;

        Steps(List<String> texts) {
            this.texts = texts;
        }

        void close() {
            out.add(step(cur, curNew));
            cur = null;
            curNew = false;
        }

        /** The next text that is not "NEW", or null. */
        String nextText() {
            for (int k = i + 1; k < texts.size(); k++) if (!texts.get(k).equals("NEW")) return texts.get(k);
            return null;
        }
    }

    static final List<TokenRule<Steps>> STEP_TEXT = List.of(
            TokenRule.when("step.new", (st, s, m) -> s.equals("NEW"), (st, s, m) -> {
                if (st.cur != null) st.curNew = true;
                else if (!st.out.isEmpty()) st.out.get(st.out.size() - 1)[3] = Boolean.TRUE;
            }),
            TokenRule.matching("step.progress", PROGRESS, (st, s, m) -> {
                if (st.cur != null) st.close();
                if (st.out.isEmpty()) return;
                Object[] last = st.out.get(st.out.size() - 1);
                last[4] = Long.parseLong(m.group(1).replace(",", ""));
                last[5] = Long.parseLong(m.group(2).replace(",", ""));
            }),
            TokenRule.when("step.fragment", (st, s, m) -> true, (st, s, m) -> {
                if (st.cur == null) {
                    st.cur = new StringBuilder(s);
                    st.curNew = false;
                } else st.cur.append(' ').append(s);
                if (stepEnds(st.cur.toString(), st.nextText())) st.close();
            }));

    /**
     * The steps of a quest from its texts after the name, as rows {"step", text, state, isNew, cur, max} (cur = -1
     * without progress). Fragments are joined until {@link #stepEnds}; every step but the last is done (state 0), the
     * last one is current (1); "NEW" flags the step it falls in (or the one just closed); a "0/3" progress belongs to
     * the last step.
     */
    static List<Object[]> steps(List<String> texts) {
        Steps st = new Steps(texts);
        for (st.i = 0; st.i < texts.size(); st.i++) TokenRule.first(STEP_TEXT, st, texts.get(st.i));
        if (st.cur != null) st.out.add(step(st.cur, st.curNew));
        for (int k = 0; k < st.out.size(); k++) st.out.get(k)[2] = k == st.out.size() - 1 ? 1 : 0;
        return st.out;
    }

    private static Object[] step(CharSequence text, boolean isNew) {
        return new Object[] {"step", text.toString(), 0, isNew, -1L, 0L};
    }

    /**
     * Whether a step is complete after {@code text}, given the next text (null = none). DR marks no line break, so a
     * text that ends with . ! ? or ) closes the step; otherwise it is a wrap, unless it reads as a whole step: it does
     * not end on a connecting word or a comma and the next text starts with a capital ("Talk to Ralph" / "Meet up
     * with Ralph near the blacksmith!"). A progress token is no continuation.
     */
    static boolean stepEnds(String text, String next) {
        char last = text.charAt(text.length() - 1);
        if (last == '.' || last == '!' || last == '?' || last == ')') return true;
        if (next == null || PROGRESS.matcher(next).matches()) return true;
        if (last == ',' || last == ':' || last == '-') return false;
        String w = text.substring(text.lastIndexOf(' ') + 1).toLowerCase(Locale.ROOT);
        if (CONNECTORS.contains(w)) return false;
        char c = next.charAt(0);
        return !(Character.isLowerCase(c) || Character.isDigit(c) || c == '(');
    }
}
