package com.drtheory.companion.core.domain.orbing;

import com.drtheory.companion.core.domain.StatNames;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The steps a solved plan takes from an item, in words (pure). It walks the policy: the best action of the state repeats
 * while the state stays the same, and ends at the most probable better state it can reach; the walk then goes on from
 * there, merging consecutive steps of the same action, and stops at the goal, at a state it has seen or after
 * {@link #MAX_LINES} lines.
 */
public final class PlanSteps {

    /** The most lines a step list has (the end-step line included). */
    public static final int MAX_LINES = 6;

    /**
     * The outline: the numbered-step texts without numbers, why the first action wins, and the end-step line (null when the
     * goal needs no affix); the end-step line counts towards {@link #MAX_LINES} but is shown only when affixes are on.
     */
    public record Steps(List<String> lines, String why, String endLine) {
        public static final Steps NONE = new Steps(List.of(), "", null);

        public boolean isEmpty() {
            return lines.isEmpty() && endLine == null;
        }
    }

    private static final class Step {
        final PlanAction action;
        final List<String> names = new ArrayList<>();
        boolean moreLines;
        boolean fewerJunk;

        Step(PlanAction action) {
            this.action = action;
        }

        void add(String name) {
            if (name != null && !names.contains(name)) names.add(name);
        }
    }

    private PlanSteps() {}

    /** The steps of {@code policy} from {@code start}; {@link Steps#NONE} when the item is at the goal or has no state. */
    public static Steps of(PlanSolver.Policy policy, PlanModel.Item start) {
        PlanModel m = policy.model();
        int s = m.find(start);
        if (s < 0 || m.terminal(s)) return Steps.NONE;
        String endLine = endLine(m);
        int limit = endLine == null ? MAX_LINES : MAX_LINES - 1;
        List<Step> steps = new ArrayList<>();
        List<Integer> seen = new ArrayList<>();
        seen.add(s);
        boolean toGoal = false;
        while (true) {
            PlanAction a = policy.best(s);
            if (a == null) break;
            int t = exit(policy, s, a);
            if (t < 0) break;
            Step st = steps.isEmpty() || steps.get(steps.size() - 1).action != a ? null : steps.get(steps.size() - 1);
            if (st == null) {
                if (steps.size() >= limit) break;
                st = new Step(a);
                steps.add(st);
            }
            describe(m, s, t, st);
            s = t;
            if (m.terminal(s)) {
                toGoal = true;
                break;
            }
            if (seen.contains(s)) break;
            seen.add(s);
        }
        List<String> lines = new ArrayList<>();
        for (Step st : steps) lines.add(text(st));
        int first = m.find(start);
        return new Steps(lines, why(policy, first), toGoal ? endLine : null);
    }

    /** The most probable successor of {@code a} that is better than {@code s} (else the most probable other state); -1 when none. */
    private static int exit(PlanSolver.Policy policy, int s, PlanAction a) {
        PlanModel m = policy.model();
        int[] nx = m.next(s, a);
        double[] p = m.prob(s, a);
        if (nx == null) return -1;
        int better = -1, other = -1;
        for (int i = 0; i < nx.length; i++) {
            if (nx[i] == s || p[i] <= 0) continue;
            if (policy.value(nx[i]) < policy.value(s) && (better < 0 || p[i] > prob(nx, p, better))) better = nx[i];
            if (other < 0 || p[i] > prob(nx, p, other)) other = nx[i];
        }
        return better >= 0 ? better : other;
    }

    private static double prob(int[] nx, double[] p, int state) {
        double sum = 0;
        for (int i = 0; i < nx.length; i++) if (nx[i] == state) sum += p[i];
        return sum;
    }

    private static void describe(PlanModel m, int s, int t, Step st) {
        // an imprint locks one line: the step lists the lines the click may end on, never what the item gained
        if (st.action == PlanAction.IMPRINT) {
            if (m.imprint(t) >= 0) st.add(name(m, m.imprint(t)));
        } else {
            int gained = m.mask(t) & ~m.mask(s);
            for (int i = 0; i < m.goal().wanted().size(); i++) if ((gained & (1 << i)) != 0) st.add(name(m, i));
        }
        if (m.lines(t) > m.lines(s)) st.moreLines = true;
        if (m.junk(t) < m.junk(s)) st.fewerJunk = true;
    }

    private static String name(PlanModel m, int wantedIndex) {
        return StatNames.label("dr:" + m.goal().wanted().get(wantedIndex));
    }

    private static String join(List<String> names) {
        return join(names, "and");
    }

    private static String join(List<String> names, String last) {
        if (names.size() <= 1) return String.join("", names);
        return String.join(", ", names.subList(0, names.size() - 1)) + " " + last + " " + names.get(names.size() - 1);
    }

    private static String text(Step st) {
        String label = st.action.label;
        return switch (st.action) {
            case ALTERATION ->
                st.names.isEmpty()
                        ? label + " until the roll is better"
                        : label + " until " + join(st.names) + (st.names.size() == 1 ? " is on" : " are on");
            case AUGMENTATION -> label + " to add a line" + (st.names.isEmpty() ? "" : " (" + join(st.names) + ")");
            case NULLIFICATION -> label + " to remove a line" + (st.fewerJunk ? " that is not wanted" : "");
            case IMPRINT ->
                st.names.isEmpty()
                        ? label + " until a line is locked"
                        : label + " until " + join(st.names, "or") + " is imprinted";
            case GREATER_NULLIFICATION -> label + " to free the imprint";
        };
    }

    /** The line for the affix step, null when every wanted line is reached as itself. */
    private static String endLine(PlanModel m) {
        BonusRules rules = m.rules();
        for (String w : m.goal().wanted())
            if (!m.goal().exact().contains(w) && (rules.affixFamily(w) != null || rules.attribute(w)))
                return "Affixes turn the lines of a family into the wanted ones (End step)";
        return null;
    }

    /** Why the first action wins: the rarest missing wanted line and the margin over the next best action. */
    private static String why(PlanSolver.Policy policy, int s) {
        PlanModel m = policy.model();
        List<PlanAction> ranked = policy.ranked(s);
        if (ranked.isEmpty()) return "";
        PlanAction first = ranked.get(0);
        String short1 = shortName(first);
        int rarest = -1;
        for (int i = 0; i < m.goal().wanted().size(); i++) {
            if ((m.mask(s) & (1 << i)) != 0) continue;
            int ty = m.typeIndex(m.goal().wanted().get(i));
            if (ty >= 0
                    && (rarest < 0
                            || m.weight(ty)
                                    < m.weight(m.typeIndex(m.goal().wanted().get(rarest))))) rarest = i;
        }
        StringBuilder b = new StringBuilder(short1).append(" first: ");
        if (rarest >= 0) {
            int ty = m.typeIndex(m.goal().wanted().get(rarest));
            b.append(name(m, rarest))
                    .append(" is the rarest missing line (weight ")
                    .append(fmt(m.weight(ty)))
                    .append(" of ")
                    .append(fmt(m.totalWeight()))
                    .append(")");
        } else b.append("it is the cheapest way on");
        if (ranked.size() > 1) {
            double a = policy.q(s, first), n = policy.q(s, ranked.get(1));
            if (a > 0 && Double.isFinite(n))
                b.append("; ")
                        .append(shortName(ranked.get(1)))
                        .append(" costs ")
                        .append(Math.round((n / a - 1) * 100))
                        .append("% more");
        }
        return b.toString();
    }

    private static String shortName(PlanAction a) {
        return a == PlanAction.IMPRINT ? "Imprint" : a.label.replace("Orb of ", "");
    }

    private static String fmt(double w) {
        return w == Math.rint(w) ? String.format(Locale.ROOT, "%d", (long) w) : String.format(Locale.ROOT, "%.1f", w);
    }
}
