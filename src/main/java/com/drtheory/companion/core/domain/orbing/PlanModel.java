package com.drtheory.companion.core.domain.orbing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.TreeMap;

/**
 * The orbing planner's model of one goal ({@link PlanGoal}): the orb mechanics on a concrete item, the abstract states the
 * solver works on, and the transitions between them, estimated by simulation with a fixed seed.
 *
 * <p>Mechanics (owner-checked): Alteration rerolls every line but the imprinted one,
 * the new count uniform 1..cap with the imprinted line counted; draws are weighted, without repeats and with one type per
 * exclusive family. Augmentation adds one such draw below the cap. Nullification removes a random non-imprinted line. An
 * imprint click locks a random line (replacing the old imprint). Greater Nullification removes the imprinted line.
 *
 * <p>A state is (which wanted targets are hit, how many other lines, where the imprint sits). A family target is hit by
 * any member of its family, an attribute target by any attribute (the end step's affixes convert them; {@link PlanEndStep}),
 * an exact target only by itself. Attribute hits are a count: the first {@code c} attribute targets are marked hit.
 */
public final class PlanModel {

    /** Imprint codes of a state: none, on an other line, or a target index (0..k-1). */
    public static final int NONE = -1, JUNK = -2;

    public static final int DEFAULT_SAMPLES = 1500;
    public static final long SEED = 0x0B1A_5EEDL;

    private static final int EXACT = 0, FAMILY = 1, POOL = 2;
    private static final int ANY = 0, MEMBER = 1, POOL_ATTR = 2, OTHER = 3;
    private static final int MAX_LINES = 8;
    private static final int ACTIONS = PlanAction.values().length;
    private static final PlanAction[] ACTION = PlanAction.values();

    /** A concrete item: its bonus types (indices of {@link #type}, -1 for one the kind's table lacks) and imprinted line. */
    public static final class Item {
        final int[] t = new int[MAX_LINES];
        int n;
        int imp = -1;

        Item() {}

        public Item copy() {
            Item c = new Item();
            System.arraycopy(t, 0, c.t, 0, n);
            c.n = n;
            c.imp = imp;
            return c;
        }

        /** The number of bonus lines. */
        public int size() {
            return n;
        }

        /** The type index of line {@code i}; -1 for a type the kind's table lacks. */
        public int line(int i) {
            return t[i];
        }

        /** The imprinted line, -1 for none. */
        public int imprinted() {
            return imp;
        }

        void add(int ty) {
            if (n < MAX_LINES) t[n++] = ty;
        }

        void remove(int i) {
            System.arraycopy(t, i + 1, t, i, n - i - 1);
            n--;
            if (imp == i) imp = -1;
            else if (imp > i) imp--;
        }
    }

    private final PlanGoal goal;
    private final BonusRules rules;
    private final String[] types;
    private final double[] weight;
    private final int[] family;
    private final boolean[] attr;
    private final String[] familyName;
    private final int cap, k, full, poolMask;
    private final int[] targetType, mode, targetFamily, exactTarget, famTarget, pool;

    private final List<int[]> states = new ArrayList<>();
    private final Map<Integer, Integer> index = new HashMap<>();
    private final List<int[][]> next = new ArrayList<>();
    private final List<double[][]> prob = new ArrayList<>();

    private PlanModel(BonusRules rules, PlanGoal goal, Map<String, Double> weights) {
        this.rules = rules;
        this.goal = goal;
        List<String> fams = rules.familyNames();
        familyName = fams.toArray(new String[0]);
        Map<String, BonusRules.TypeWeight> kt = rules.types(goal.kind());
        types = kt.keySet().toArray(new String[0]);
        int nt = types.length;
        weight = new double[nt];
        family = new int[nt];
        attr = new boolean[nt];
        for (int i = 0; i < nt; i++) {
            Double w = weights == null ? null : weights.get(types[i]);
            weight[i] = w != null ? w : kt.get(types[i]).weight();
            String f = rules.family(types[i]);
            family[i] = f == null ? -1 : fams.indexOf(f);
            attr[i] = rules.attribute(types[i]);
        }
        cap = rules.cap(goal.rarity());
        k = goal.wanted().size();
        full = (1 << k) - 1;
        targetType = new int[k];
        mode = new int[k];
        targetFamily = new int[k];
        exactTarget = new int[nt];
        famTarget = new int[fams.size()];
        Arrays.fill(exactTarget, -1);
        Arrays.fill(famTarget, -1);
        List<Integer> poolList = new ArrayList<>();
        for (int i = 0; i < k; i++) {
            String w = goal.wanted().get(i);
            int ty = typeIndex(w);
            targetType[i] = ty;
            targetFamily[i] = family[ty];
            boolean exact = goal.exact().contains(w);
            // only a family an affix can convert is a family goal: Execute is no Crushing, Chain no Impale
            if (!exact && rules.affixFamily(w) != null) {
                mode[i] = FAMILY;
                famTarget[family[ty]] = i;
            } else if (!exact && attr[ty]) {
                mode[i] = POOL;
                poolList.add(i);
            } else {
                mode[i] = EXACT;
                exactTarget[ty] = i;
            }
        }
        pool = poolList.stream().mapToInt(Integer::intValue).toArray();
        int pm = 0;
        for (int p : pool) pm |= 1 << p;
        poolMask = pm;
    }

    /** Why the goal can't be planned ("Mythic items can't be orbed", ...), or null when it can. */
    public static String problem(BonusRules rules, PlanGoal goal) {
        Map<String, BonusRules.TypeWeight> kt = rules.types(goal.kind());
        if (kt.isEmpty()) return "No modifier data for " + goal.kind();
        if (goal.rarity() != null && goal.rarity().endsWith("MYTHIC")) return "Mythic items can't take these orbs";
        int cap = rules.cap(goal.rarity());
        if (cap == 0) return "Unknown rarity " + goal.rarity();
        if (goal.wanted().isEmpty()) return "Pick at least one wanted modifier";
        if (goal.wanted().size() > cap)
            return "A " + goal.rarity().toLowerCase(java.util.Locale.ROOT) + " item has at most " + cap + " modifiers";
        java.util.Set<String> seen = new java.util.HashSet<>(), fams = new java.util.HashSet<>();
        for (String w : goal.wanted()) {
            if (!kt.containsKey(w)) return w + " doesn't roll on " + goal.kind();
            if (!seen.add(w)) return w + " is wanted twice";
            String f = rules.family(w);
            if (f != null && !fams.add(f)) return "Only one " + f + " modifier fits on an item";
        }
        return null;
    }

    /** The model of a goal with its transitions; {@code weights} (type → weight) replace the baseline, null for none. */
    public static PlanModel build(
            BonusRules rules, PlanGoal goal, Map<String, Double> weights, int samples, long seed) {
        String p = problem(rules, goal);
        if (p != null) throw new IllegalArgumentException(p);
        PlanModel m = new PlanModel(rules, goal, weights);
        m.explore(samples, seed);
        return m;
    }

    public static PlanModel build(BonusRules rules, PlanGoal goal) {
        return build(rules, goal, null, DEFAULT_SAMPLES, SEED);
    }

    // ---- facts ----

    public PlanGoal goal() {
        return goal;
    }

    public BonusRules rules() {
        return rules;
    }

    /** The most lines Alteration rolls and Augmentation allows. */
    public int cap() {
        return cap;
    }

    /** The type id of an index. */
    public String type(int index) {
        return index < 0 || index >= types.length ? "?" : types[index];
    }

    /** The index of a type id, -1 when the kind doesn't roll it. */
    public int typeIndex(String id) {
        for (int i = 0; i < types.length; i++) if (types[i].equals(id)) return i;
        return -1;
    }

    /** The roll weight of a type index (the kind's table, or the weights the model was built with). */
    public double weight(int ty) {
        return ty < 0 || ty >= weight.length ? 0 : weight[ty];
    }

    /** The sum of all roll weights of the kind. */
    public double totalWeight() {
        double sum = 0;
        for (double w : weight) sum += w;
        return sum;
    }

    boolean attribute(int ty) {
        return ty >= 0 && attr[ty];
    }

    /** The concrete item of a tooltip: its bonus types and the imprinted one (null for none). */
    public Item item(List<String> lines, String imprinted) {
        Item it = new Item();
        for (String l : lines) {
            if (imprinted != null && l.equals(imprinted) && it.imp < 0) it.imp = it.n;
            it.add(typeIndex(l));
        }
        return it;
    }

    /** An item without bonus lines. */
    public Item empty() {
        return new Item();
    }

    /** The type ids of an item's lines. */
    public List<String> names(Item it) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < it.n; i++) out.add(type(it.t[i]));
        return out;
    }

    // ---- states ----

    public int states() {
        return states.size();
    }

    public int mask(int s) {
        return states.get(s)[0];
    }

    /** The number of non-wanted lines of a state. */
    public int junk(int s) {
        return states.get(s)[1];
    }

    /** The imprint code of a state: {@link #NONE}, {@link #JUNK} or a target index. */
    public int imprint(int s) {
        return states.get(s)[2];
    }

    public int lines(int s) {
        return Integer.bitCount(mask(s)) + junk(s);
    }

    public boolean terminal(int s) {
        return mask(s) == full;
    }

    /** The successor states of {@code a} in {@code s}, null when the action can't be used there. */
    public int[] next(int s, PlanAction a) {
        return next.get(s)[a.ordinal()];
    }

    /** Their probabilities, parallel to {@link #next}. */
    public double[] prob(int s, PlanAction a) {
        return prob.get(s)[a.ordinal()];
    }

    /** The state of a concrete item; -1 when the model has not seen it (an item with more lines than an orb rolls). */
    public int find(Item it) {
        int[] c = code(it);
        Integer s = index.get(key(c[0], c[1], c[2]));
        return s == null ? -1 : s;
    }

    /** Whether every wanted target is hit. */
    public boolean done(Item it) {
        return code(it)[0] == full;
    }

    /** Whether {@code a} can be used on the item (imprint actions also need the goal's imprint switch). */
    public boolean usable(PlanAction a, Item it) {
        int nonImp = it.n - (it.imp >= 0 ? 1 : 0);
        return switch (a) {
            case ALTERATION -> true;
            case AUGMENTATION -> it.n < cap;
            case NULLIFICATION -> nonImp > 0;
            case IMPRINT -> goal.imprint() && it.n > 0;
            case GREATER_NULLIFICATION -> goal.imprint() && it.imp >= 0;
        };
    }

    private boolean usable(int[] st, int a) {
        int n = Integer.bitCount(st[0]) + st[1];
        int nonImp = n - (st[2] != NONE ? 1 : 0);
        return switch (ACTION[a]) {
            case ALTERATION -> true;
            case AUGMENTATION -> n < cap;
            case NULLIFICATION -> nonImp > 0;
            case IMPRINT -> goal.imprint() && n > 0;
            case GREATER_NULLIFICATION -> goal.imprint() && st[2] != NONE;
        };
    }

    private int key(int mask, int junk, int imp) {
        return (mask * (MAX_LINES + 1) + junk) * (k + 2) + imp + 2;
    }

    private int stateIndex(int mask, int junk, int imp) {
        int key = key(mask, junk, imp);
        Integer s = index.get(key);
        if (s != null) return s;
        states.add(new int[] {mask, junk, imp});
        index.put(key, states.size() - 1);
        return states.size() - 1;
    }

    /** {mask, junk, imprint code} of an item. */
    private int[] code(Item it) {
        int mask = 0, poolCount = 0, imp = it.imp < 0 ? NONE : JUNK, hits = 0;
        for (int l = 0; l < it.n; l++) {
            int ty = it.t[l], tgt = -1;
            boolean inPool = false;
            if (ty >= 0) {
                if (exactTarget[ty] >= 0) tgt = exactTarget[ty];
                else if (family[ty] >= 0 && famTarget[family[ty]] >= 0) tgt = famTarget[family[ty]];
                else if (attr[ty] && poolCount < pool.length) {
                    inPool = true;
                    poolCount++;
                }
            }
            if (tgt >= 0 && (mask & (1 << tgt)) != 0) tgt = -1; // a second line of a family (an Orb of Chaos item)
            if (tgt >= 0) {
                mask |= 1 << tgt;
                hits++;
            }
            if (inPool) hits++;
            if (l == it.imp) imp = tgt >= 0 ? tgt : inPool ? pool[0] : JUNK;
        }
        for (int c = 0; c < poolCount; c++) mask |= 1 << pool[c];
        return new int[] {mask, it.n - hits, imp};
    }

    private int classify(Item it) {
        int[] c = code(it);
        return stateIndex(c[0], c[1], c[2]);
    }

    private boolean canonicalPool(int mask) {
        int c = Integer.bitCount(mask & poolMask);
        for (int i = 0; i < c; i++) if ((mask & (1 << pool[i])) == 0) return false;
        return true;
    }

    // ---- mechanics ----

    private boolean free(Item it, int ty) {
        for (int l = 0; l < it.n; l++) {
            int o = it.t[l];
            if (o == ty) return false;
            if (o >= 0 && family[ty] >= 0 && family[o] == family[ty]) return false;
        }
        return true;
    }

    private boolean ok(int ty, int how, int arg) {
        return switch (how) {
            case MEMBER -> family[ty] == arg;
            case POOL_ATTR -> attr[ty] && exactTarget[ty] < 0;
            case OTHER ->
                exactTarget[ty] < 0
                        && (family[ty] < 0 || famTarget[family[ty]] < 0)
                        && (!attr[ty] || (arg & poolMask) == poolMask);
            default -> true;
        };
    }

    /** A weighted draw among the types the item can still take; -1 when none is left. */
    private int draw(Item it, int how, int arg, SplittableRandom r) {
        double total = 0;
        for (int ty = 0; ty < types.length; ty++) if (ok(ty, how, arg) && free(it, ty)) total += weight[ty];
        if (total <= 0) return -1;
        double x = r.nextDouble() * total;
        int last = -1;
        for (int ty = 0; ty < types.length; ty++) {
            if (!ok(ty, how, arg) || !free(it, ty)) continue;
            last = ty;
            x -= weight[ty];
            if (x < 0) return ty;
        }
        return last;
    }

    /** Uses {@code a} on the item (one random outcome); an action the item can't take leaves it as it is. */
    public void apply(PlanAction a, Item it, SplittableRandom r) {
        if (!usable(a, it) && a != PlanAction.IMPRINT && a != PlanAction.GREATER_NULLIFICATION) return;
        switch (a) {
            case ALTERATION -> {
                boolean keep = it.imp >= 0;
                int kept = keep ? it.t[it.imp] : -1;
                it.n = 0;
                it.imp = -1;
                if (keep) {
                    it.add(kept);
                    it.imp = 0;
                }
                int total = 1 + r.nextInt(cap);
                while (it.n < total) {
                    int ty = draw(it, ANY, 0, r);
                    if (ty < 0) break;
                    it.add(ty);
                }
            }
            case AUGMENTATION -> {
                int ty = draw(it, ANY, 0, r);
                if (ty >= 0) it.add(ty);
            }
            case NULLIFICATION -> {
                int pick = r.nextInt(it.n - (it.imp >= 0 ? 1 : 0));
                for (int l = 0; l < it.n; l++) {
                    if (l == it.imp) continue;
                    if (pick-- == 0) {
                        it.remove(l);
                        break;
                    }
                }
            }
            case IMPRINT -> {
                if (it.n > 0) it.imp = r.nextInt(it.n);
            }
            case GREATER_NULLIFICATION -> {
                if (it.imp >= 0) it.remove(it.imp);
            }
        }
    }

    /** A random concrete item of a state; null when the draw runs out of types. */
    Item sample(int s, SplittableRandom r) {
        int[] st = states.get(s);
        int mask = st[0];
        Item it = new Item();
        int[] lineOf = new int[k];
        Arrays.fill(lineOf, -1);
        for (int i = 0; i < k; i++) {
            if ((mask & (1 << i)) == 0 || mode[i] != EXACT) continue;
            if (!free(it, targetType[i])) return null;
            lineOf[i] = it.n;
            it.add(targetType[i]);
        }
        for (int i = 0; i < k; i++) {
            if ((mask & (1 << i)) == 0 || mode[i] != FAMILY) continue;
            int ty = draw(it, MEMBER, targetFamily[i], r);
            if (ty < 0) return null;
            lineOf[i] = it.n;
            it.add(ty);
        }
        int pc = Integer.bitCount(mask & poolMask);
        if (pc > 0) lineOf[pool[0]] = it.n;
        for (int c = 0; c < pc; c++) {
            int ty = draw(it, POOL_ATTR, 0, r);
            if (ty < 0) return null;
            it.add(ty);
        }
        int junkFrom = it.n;
        for (int q = 0; q < st[1]; q++) {
            int ty = draw(it, OTHER, mask, r);
            if (ty < 0) return null;
            it.add(ty);
        }
        if (st[2] == JUNK) it.imp = junkFrom + r.nextInt(st[1]);
        else if (st[2] >= 0) it.imp = lineOf[st[2]];
        return it;
    }

    /**
     * A random stream of its own for each state and action, from the seed and the state's key: a state has the same
     * transitions whichever other states the goal has, so allowing imprint only adds options (never noise that makes the
     * plan dearer).
     */
    private static SplittableRandom stream(long seed, long key, int action) {
        return new SplittableRandom(seed ^ (key * 0x9E37_79B9_7F4A_7C15L) ^ ((action + 1L) * 0xC2B2_AE3D_27D4_EB4FL));
    }

    private void explore(int samples, long seed) {
        for (int mask = 0; mask <= full; mask++) {
            if (!canonicalPool(mask)) continue;
            int h = Integer.bitCount(mask);
            for (int j = 0; h + j <= cap; j++) {
                List<Integer> imps = new ArrayList<>();
                imps.add(NONE);
                if (goal.imprint()) {
                    if (j > 0) imps.add(JUNK);
                    for (int i = 0; i < k; i++)
                        if ((mask & (1 << i)) != 0 && (mode[i] != POOL || i == pool[0])) imps.add(i);
                }
                for (int imp : imps) {
                    int s = stateIndex(mask, j, imp);
                    boolean feasible = false;
                    SplittableRandom r = stream(seed, key(mask, j, imp), -1);
                    for (int t = 0; t < 30 && !feasible; t++) feasible = sample(s, r) != null;
                    if (!feasible) {
                        states.remove(s);
                        index.remove(key(mask, j, imp));
                    }
                }
            }
        }
        Map<Integer, Object[]> altCache = new HashMap<>();
        for (int s = 0; s < states.size(); s++) {
            int[] st = states.get(s);
            int[][] nx = new int[ACTIONS][];
            double[][] pr = new double[ACTIONS][];
            next.add(nx);
            prob.add(pr);
            if (st[0] == full) continue;
            for (int a = 0; a < ACTIONS; a++) {
                if (!usable(st, a)) continue;
                boolean cacheable = ACTION[a] == PlanAction.ALTERATION && st[2] != JUNK;
                if (cacheable && altCache.containsKey(st[2])) {
                    Object[] c = altCache.get(st[2]);
                    nx[a] = (int[]) c[0];
                    pr[a] = (double[]) c[1];
                    continue;
                }
                // Alteration without an imprint (or with a wanted one) doesn't depend on the other lines: one estimate
                // per
                // imprint code, from a stream of its own.
                SplittableRandom r =
                        cacheable ? stream(seed, -(st[2] + 10L), a) : stream(seed, key(st[0], st[1], st[2]), a);
                TreeMap<Integer, Integer> count = new TreeMap<>();
                int got = 0;
                for (int q = 0; q < samples; q++) {
                    Item it = sample(s, r);
                    if (it == null) continue;
                    apply(ACTION[a], it, r);
                    count.merge(classify(it), 1, Integer::sum);
                    got++;
                }
                if (got == 0) continue;
                int[] ns = new int[count.size()];
                double[] ps = new double[count.size()];
                int i = 0;
                for (Map.Entry<Integer, Integer> e : count.entrySet()) {
                    ns[i] = e.getKey();
                    ps[i++] = e.getValue() / (double) got;
                }
                nx[a] = ns;
                pr[a] = ps;
                if (cacheable) altCache.put(st[2], new Object[] {ns, ps});
            }
        }
    }
}
