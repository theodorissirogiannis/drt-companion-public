package com.drtheory.companion.core.combat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * What one stretch of combat added up to: damage dealt and taken (overall and per opponent), proc counts and the estimates of what
 * Scorch, Purify, Strength, Resistance, Shock and Void changed. The same class holds a play session's PvE total, one boss fight, one PvP
 * fight and the meter's current fight. Pure.
 */
public final class Tally {

    /** Scorch: the target takes 15 % more, so 15/115 of a hit on it is the effect's. */
    static final double SCORCH_SHARE = 15 / 115.0;
    /** Purify on you: you deal 20 % less, so the hit is 80 % of what it would be and 20/80 of it was lost. */
    static final double PURIFY_LOST = 20 / 80.0;
    /** Strength on you: 20 % more, so 20/120 of a hit is the effect's. */
    static final double STRENGTH_SHARE = 20 / 120.0;
    /** Resistance on you: 20 % less taken, so 20/80 of a hit taken was prevented. */
    static final double RESIST_PREVENTED = 20 / 80.0;
    /** Void: the target's chance procs happen 4/3 as often, so 1/4 of the procs seen on it are extra. */
    static final double VOID_EXTRA = 1 / 4.0;

    /** What a hit was dealt with: the held melee weapon, the crossbow (a bolt in flight) or an ability artifact. */
    public static final String MAIN = "main", CROSSBOW = "crossbow", ABILITY = "ability";
    /** The weapon kinds in the order the menu lists them. */
    public static final List<String> KINDS = List.of(MAIN, CROSSBOW, ABILITY);
    /** The ailments the menu adds up damage for (hits on a target while it was afflicted). */
    public static final List<Proc> AILMENTS =
            List.of(Proc.OUT_SCORCH, Proc.OUT_CHILL, Proc.OUT_POISON, Proc.OUT_PURIFY, Proc.OUT_SHOCK, Proc.OUT_VOID);
    /** Poison and chill last this long on you (patch notes: 8 s). */
    static final long DEBUFF_MS = 8000;
    /** The minimum seconds of hits in each part before the chill estimate says anything. */
    static final int CHILL_MIN_SECONDS = 5;

    /** Damage in one direction. */
    public static final class Side {
        public long total, hits, biggest, crits, critSum, plainHits, plainSum;
        private final HitSample sample = new HitSample();

        /** The kept hit amounts (for the median). */
        public long[] sample() {
            return sample.values();
        }

        /** The middle hit, or 0 without one. */
        public double median() {
            return sample.median();
        }

        void add(long amount, boolean crit) {
            sample.add(amount);
            total += amount;
            hits++;
            biggest = Math.max(biggest, amount);
            if (crit) {
                crits++;
                critSum += amount;
            } else {
                plainHits++;
                plainSum += amount;
            }
        }

        /** The average crit hit, or 0 without one. */
        public double critAvg() {
            return crits == 0 ? 0 : critSum / (double) crits;
        }

        /** The average hit that was not a crit, or 0 without one. */
        public double plainAvg() {
            return plainHits == 0 ? 0 : plainSum / (double) plainHits;
        }

        /** What a crit added over a plain hit on average (0 when either kind is missing). */
        public double critBonus() {
            return crits == 0 || plainHits == 0 ? 0 : Math.max(0, critAvg() - plainAvg());
        }
    }

    /** One opponent (a mob's name or a player). */
    public static final class Opp {
        public final Side dealt = new Side(), taken = new Side();
        public final Map<String, Long> procs = new TreeMap<>();
        /** Your procs on it by weapon kind ({@code main.out.crit}). */
        public final Map<String, Long> kprocs = new TreeMap<>();

        double preSum, shockSum, voidCrits;
        long preN, shockN;
        boolean shockSeen;

        /** Shock: how far the average hit while it was shocked rose over the average before, times the shocked hits. */
        double shockExtra() {
            if (preN == 0 || shockN == 0) return 0;
            return Math.max(0, shockSum / shockN - preSum / preN) * shockN;
        }

        /** Void: a quarter of the crits dealt while it was voided are extra, each worth the crit bonus. */
        double voidExtra() {
            return voidCrits * VOID_EXTRA * dealt.critBonus();
        }
    }

    /** What was in force when a hit landed. */
    public record Flags(
            boolean scorch,
            boolean shock,
            boolean voided,
            boolean strength,
            boolean purified,
            boolean resistance,
            List<Proc> afflicted) {
        public static final Flags NONE = new Flags(false, false, false, false, false, false, List.of());

        public Flags(
                boolean scorch, boolean shock, boolean voided, boolean strength, boolean purified, boolean resistance) {
            this(scorch, shock, voided, strength, purified, resistance, List.of());
        }
    }

    public long start, end;
    public final Side dealt = new Side(), taken = new Side();
    public final Map<String, Long> procs = new TreeMap<>();
    public final Map<String, Opp> opps = new TreeMap<>();
    /** Potion healing (the 3.1.1 totals); every source is in {@link #heals}. */
    public long healTotal, healCount;
    /** Your damage by weapon kind ({@link #KINDS}). */
    public final Map<String, Side> kinds = new LinkedHashMap<>();
    /** Your procs by weapon kind and proc ({@code main.out.crit}); abilities have none. */
    public final Map<String, Long> kprocs = new TreeMap<>();
    /** Damage dealt to afflicted targets: {@code scorch} or {@code main.scorch} to {total, hits}. */
    public final Map<String, long[]> ail = new TreeMap<>();
    /** Health received by {@link HealSources source}: {total, count}. */
    public final Map<String, long[]> heals = new TreeMap<>();
    /** Milliseconds in combat: the gaps between events up to {@link CombatTracker#FIGHT_GAP}, a second for each start. */
    public long combatMs;

    private long lastEvent;
    double scorch, purify, strength, resistance;
    private long poisonUntil, chillUntil, poisonMs, chillMs;
    private long dealtPoisoned, dealtClear, lifeStealClear, regenClear;
    private long dealtChilled, dealtUnchilled, chillBucket = -1, clearBucket = -1, chillActive, clearActive;

    /** Whether any hit, proc or heal was added. */
    public boolean isEmpty() {
        return dealt.hits == 0 && taken.hits == 0 && procs.isEmpty() && heals.isEmpty();
    }

    /** Seconds from the first to the last event, plus one (the meter's divisor, so a one-hit fight is not infinite). */
    public double seconds() {
        return Math.max(0, end - start) / 1000.0 + 1.0;
    }

    private void touch(long now) {
        if (start == 0) start = now;
        end = Math.max(end, now);
        long gap = lastEvent == 0 ? 1000 : now - lastEvent;
        combatMs += gap > CombatTracker.FIGHT_GAP || gap < 0 ? 1000 : gap;
        lastEvent = Math.max(lastEvent, now);
    }

    /** The seconds in combat (see {@link #combatMs}); the length plus one for records that predate it. */
    public double combatSeconds() {
        return combatMs > 0 ? combatMs / 1000.0 : seconds();
    }

    Opp opp(String name) {
        Opp o = opps.get(name);
        if (o == null) {
            if (opps.size() >= 200) return opps.computeIfAbsent("(others)", k -> new Opp());
            o = new Opp();
            opps.put(name, o);
        }
        return o;
    }

    /** A hit you dealt to {@code name} with a weapon of {@code kind} (null: Thorns, Reflect and the like). */
    void dealt(long now, String name, long amount, boolean crit, Flags f, @Nullable String kind) {
        touch(now);
        dealt.add(amount, crit);
        Opp o = opp(name);
        o.dealt.add(amount, crit);
        if (kind != null) kinds.computeIfAbsent(kind, k -> new Side()).add(amount, crit);
        for (Proc a : f.afflicted()) {
            String key = a.key().substring(4);
            addAil(key, amount);
            if (kind != null) addAil(kind + "." + key, amount);
        }
        if (f.scorch()) scorch += amount * SCORCH_SHARE;
        if (f.strength()) strength += amount * STRENGTH_SHARE;
        if (f.purified()) purify += amount * PURIFY_LOST;
        if (f.shock()) {
            o.shockSum += amount;
            o.shockN++;
            o.shockSeen = true;
        } else if (!o.shockSeen) {
            o.preSum += amount;
            o.preN++;
        }
        if (f.voided() && crit) o.voidCrits++;
        long bucket = now / 1000;
        if (now < poisonUntil) dealtPoisoned += amount;
        else dealtClear += amount;
        if (now < chillUntil) {
            dealtChilled += amount;
            if (bucket != chillBucket) chillActive++;
            chillBucket = bucket;
        } else {
            dealtUnchilled += amount;
            if (bucket != clearBucket) clearActive++;
            clearBucket = bucket;
        }
    }

    private void addAil(String key, long amount) {
        long[] a = ail.computeIfAbsent(key, k -> new long[2]);
        a[0] += amount;
        a[1]++;
    }

    /** A hit you took from {@code name}. */
    void taken(long now, String name, long amount, boolean crit, Flags f) {
        touch(now);
        taken.add(amount, crit);
        opp(name).taken.add(amount, crit);
        if (f.resistance()) resistance += amount * RESIST_PREVENTED;
    }

    void proc(long now, Proc p, String opponent, @Nullable String kind) {
        touch(now);
        procs.merge(p.key(), 1L, Long::sum);
        if (opponent != null) opp(opponent).procs.merge(p.key(), 1L, Long::sum);
        if (kind != null && !kind.equals(ABILITY) && p.mine()) {
            kprocs.merge(kind + "." + p.key(), 1L, Long::sum);
            if (opponent != null) opp(opponent).kprocs.merge(kind + "." + p.key(), 1L, Long::sum);
        }
        if (p == Proc.IN_POISON) poisonUntil = window(now, poisonUntil, true);
        if (p == Proc.IN_CHILL) chillUntil = window(now, chillUntil, false);
    }

    /** Extends a poison or chill window to eight seconds from {@code now}, adding the new time to the total. */
    private long window(long now, long until, boolean poison) {
        long from = Math.max(now, until);
        long added = now + DEBUFF_MS - from;
        if (poison) poisonMs += added;
        else chillMs += added;
        return now + DEBUFF_MS;
    }

    /** Health received from {@code source} ({@link HealSources}). */
    void heal(long now, String source, long amount) {
        touch(now);
        long[] h = heals.computeIfAbsent(source, k -> new long[2]);
        h[0] += amount;
        h[1]++;
        if (source.equals(HealSources.POTION)) {
            healTotal += amount;
            healCount++;
        }
        if (now >= poisonUntil) {
            if (source.equals(HealSources.LIFESTEAL)) lifeStealClear += amount;
            if (source.equals(HealSources.REGEN)) regenClear += amount;
        }
    }

    void heal(long now, long amount) {
        heal(now, HealSources.POTION, amount);
    }

    /** Proc count by proc. */
    public long count(Proc p) {
        return procs.getOrDefault(p.key(), 0L);
    }

    /** The totals of the six estimates (damage over the whole stretch): scorch, purify, strength, resistance, shock, void. */
    public Map<String, Double> estimates() {
        double shock = 0, voided = 0;
        for (Opp o : opps.values()) {
            shock += o.shockExtra();
            voided += o.voidExtra();
        }
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("scorch", scorch);
        m.put("purify", purify);
        m.put("strength", strength);
        m.put("resistance", resistance);
        m.put("shock", shock);
        m.put("void", voided);
        m.put("poison", poisonLost());
        m.put("chill", chillLost());
        return m;
    }

    /**
     * About how much healing the poison on you blocked (DR prints nothing for a blocked heal): the life steal your hits would have given
     * (your life steal per damage dealt outside poison, times the damage dealt while poisoned) plus the regeneration of the poisoned seconds
     * (your regeneration per second outside poison times the poisoned seconds). An estimate.
     */
    double poisonLost() {
        if (poisonMs == 0) return 0;
        double lost = 0;
        if (dealtClear > 0) lost += dealtPoisoned * (lifeStealClear / (double) dealtClear);
        double poisoned = Math.min(poisonMs / 1000.0, seconds());
        double clear = seconds() - poisoned;
        if (clear >= 1 && regenClear > 0) lost += regenClear / clear * poisoned;
        return lost;
    }

    /**
     * About how much damage the chill on you cost: (your damage per second of hits while not chilled, minus the same while chilled) times
     * the chilled seconds. Only when each part has {@value #CHILL_MIN_SECONDS} seconds with hits; else 0. An estimate.
     */
    double chillLost() {
        if (chillMs == 0 || chillActive < CHILL_MIN_SECONDS || clearActive < CHILL_MIN_SECONDS) return 0;
        double base = dealtUnchilled / (double) clearActive;
        double chilled = dealtChilled / (double) chillActive;
        return Math.max(0, base - chilled) * Math.min(chillMs / 1000.0, seconds());
    }
}
