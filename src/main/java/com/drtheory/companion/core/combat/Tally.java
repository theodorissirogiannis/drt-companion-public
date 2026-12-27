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

    /** Scorch: the target takes 15 % more. */
    static final double SCORCH = 1.15;
    /** Strength on you: you deal 20 % more. */
    static final double STRENGTH = 1.2;
    /** Purify on you: you deal 20 % less, so the hit is 80 % of what it would be and 20/80 of it was lost. */
    static final double PURIFY_LOST = 20 / 80.0;
    /** Resistance on you: 20 % less taken, so 20/80 of a hit taken was prevented. */
    static final double RESIST_PREVENTED = 20 / 80.0;

    /** What a hit was dealt with: the held melee weapon, the crossbow (a bolt that landed) or an ability (DR's ✾ mark). */
    public static final String MAIN = "main", CROSSBOW = "crossbow", ABILITY = "ability";
    /** Damage no weapon dealt, each on its own line and outside "All": your Thorns and your Reflect. */
    public static final String THORNS = "thorns", REFLECT = "reflect";
    /** The key of one ability's line in {@link #kinds}: this prefix and the ability's name ({@code ability:Smite}). */
    public static final String ABILITY_PREFIX = "ability:";
    /** The weapon kinds in the order the menu lists them; together they are "All" ({@link #dealt}). */
    public static final List<String> KINDS = List.of(MAIN, CROSSBOW, ABILITY);
    /** The lines outside "All", in menu order. */
    public static final List<String> SOURCES = List.of(THORNS, REFLECT);
    /** The ailments the menu adds up damage for (hits on a target while it was afflicted). */
    public static final List<Proc> AILMENTS =
            List.of(Proc.OUT_SCORCH, Proc.OUT_CHILL, Proc.OUT_POISON, Proc.OUT_PURIFY, Proc.OUT_SHOCK, Proc.OUT_VOID);
    /** Poison and chill last this long on you (patch notes: 8 s). */
    static final long DEBUFF_MS = 8000;
    /** The minimum seconds in each part (chilled and not) before a chill estimate says anything. */
    static final int CHILL_MIN_SECONDS = 5;
    /** A gap between two of your hits on a player longer than this does not measure their regeneration. */
    static final long REGEN_GAP = 30_000;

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
    }

    /** One target entity (its UUID, or its name when the entity is not known): the shock baseline. */
    static final class Base {
        double preSum, shockSum;
        long preN, shockN;
        boolean shockSeen;

        /** Shock: how far the average hit while it was shocked rose over the average before, times the shocked hits. */
        double shockExtra() {
            if (preN == 0 || shockN == 0) return 0;
            return Math.max(0, shockSum / shockN - preSum / preN) * shockN;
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
    /** Damage taken from the environment by source ({@code FALL}, {@code LAVA} ...), outside "All" taken. */
    public final Map<String, Side> env = new TreeMap<>();
    /** The damage of hits by the proc they carried (see {@link CombatRecord#phits}). */
    public final Map<String, Side> phits = new TreeMap<>();
    /**
     * Your hits by weapon kind and the combination of damage procs and effects they carried ({@code main.crit+crush@scorch}, {@code
     * crossbow.plain}; see {@link CombatTracker#comboOf}).
     */
    public final Map<String, Side> combos = new TreeMap<>();
    /** The extra your crit, shatter, cleave, crush and execute added ({@code crit} ...), by the measured multipliers. */
    private final Map<String, Double> procExtra = new LinkedHashMap<>();
    /** Void's share of the on-hit procs on voided targets. */
    private double voided;
    /** The baselines per target ({@link Base}); not saved, only their estimates are. */
    private final Map<String, Base> bases = new LinkedHashMap<>();
    /** Potion healing (the 3.1.1 totals); every source is in {@link #heals}. */
    public long healTotal, healCount;
    /** Your damage by weapon kind ({@link #KINDS}), by ability ({@link #ABILITY_PREFIX}) and by {@link #SOURCES source}. */
    public final Map<String, Side> kinds = new LinkedHashMap<>();
    /** Your procs by weapon kind and proc ({@code main.out.crit}); abilities have none. */
    public final Map<String, Long> kprocs = new TreeMap<>();
    /** Damage dealt to afflicted targets: {@code scorch} or {@code main.scorch} to {total, hits}. */
    public final Map<String, long[]> ail = new TreeMap<>();
    /** Health received by {@link HealSources source}: {total, count}. */
    public final Map<String, long[]> heals = new TreeMap<>();
    /** Ailments Shake It Off cleared early, by ailment key: {milliseconds of the ailment it removed, count}. */
    public final Map<String, long[]> shake = new TreeMap<>();
    /** Death Rites procs, key {@link #RITES}: {milliseconds taken off Death's Grasp, count}. */
    public final Map<String, long[]> rites = new TreeMap<>();
    /** Holy Blessing's estimated doubled heals by source ({@link HealSources}): {extra HP, count}. */
    public final Map<String, long[]> holy = new TreeMap<>();
    /** The key of {@link #rites}. */
    public static final String RITES = "grasp";
    /** Milliseconds in combat: the gaps between events up to {@link CombatTracker#FIGHT_GAP}, a second for each start. */
    public long combatMs;

    private long lastEvent;
    double scorch, purify, strength, resistance, purifyOpp, comboStrike;
    /** Poison and chill on you, and your chill on the player you fight (PvP). */
    private long poisonUntil, chillUntil, poisonMs, chillMs, theirChillUntil, theirChillMs;
    /** Each attacker's hits on you, and your chill on it: the PvE chill estimate (an entity's UUID or a name). */
    private final Map<String, MobChill> mobChill = new LinkedHashMap<>();

    /** One attacker: when it was first and last seen, your chill on it, and its hits on you while chilled and not. */
    static final class MobChill {
        long first, last, chilledUntil, chilledMs, chilledHits, clearHits, clearSum;

        /** About how much damage your chill on it prevented ({@link #chillDiff} over the time it was seen). */
        double prevented() {
            if (chilledMs <= 0) return 0;
            double secs = (last - first) / 1000.0 + 1;
            return chillDiff(secs, chilledMs, chilledHits, clearHits, clearSum);
        }
    }

    private long regenClear;
    private long hitsChilled, hitsClear, sumClear, takenChilled, takenClear, takenSumClear;
    /** What your hits' HP numbers show of each player's regeneration, and your poison on them. */
    private final Map<String, Regen> regen = new TreeMap<>();

    /** One player's regeneration as your hit lines show it, and the poison you put on them. */
    static final class Regen {
        long lastHp = -1, lastAt, clearMs, poisonUntil, poisonMs;
        double gained;

        /** Their regeneration per millisecond while not poisoned, or 0 before a second of it was seen. */
        double perMs() {
            return clearMs >= 1000 ? gained / clearMs : 0;
        }
    }

    /** Whether any hit, proc, heal or environment damage was added. */
    public boolean isEmpty() {
        return dealt.hits == 0
                && taken.hits == 0
                && procs.isEmpty()
                && heals.isEmpty()
                && shake.isEmpty()
                && rites.isEmpty()
                && holy.isEmpty()
                && env.isEmpty();
    }

    /** Damage taken from {@code source} (FALL, LAVA ...): its own line; it is no fight, so the combat time stays. */
    /** Books a hit's damage on its weapon's line of the combination it carried ({@link #combos}). */
    void comboHit(String key, long amount) {
        if (combos.size() < 200 || combos.containsKey(key))
            combos.computeIfAbsent(key, k -> new Side()).add(amount, false);
    }

    /** Books a hit's damage on the line of the proc it carried ({@code out.execute}, {@code out.plain}, {@code in.crit} ...). */
    void procHit(String key, long amount) {
        phits.computeIfAbsent(key, k -> new Side()).add(amount, false);
    }

    void envHit(String source, long amount) {
        env.computeIfAbsent(source, k -> new Side()).add(amount, false);
    }

    /**
     * The factors that raised one hit of {@code amount} ({@code crit} ×2.15, {@code crush} ×1.42, {@code scorch} ×1.15, {@code strength}
     * ×1.2 ...) multiply: together they added {@code amount × (1 − 1 / product)}, which is shared between them by the weight of each
     * factor ({@code ln factor : ln product}), so the shares add up to what the hit gained. On a {@code voided} target a quarter of each
     * proc's share is Void's too (void makes on-hit procs more likely).
     */
    void shares(long amount, Map<String, Double> factors, boolean voidedTarget) {
        double product = 1;
        for (double f : factors.values()) product *= f;
        if (product <= 1) return;
        double extra = amount * (1 - 1 / product), ln = Math.log(product);
        for (Map.Entry<String, Double> e : factors.entrySet()) {
            double share = extra * Math.log(e.getValue()) / ln;
            switch (e.getKey()) {
                case "scorch" -> scorch += share;
                case "strength" -> strength += share;
                case "combo" -> comboStrike += share;
                default -> {
                    procExtra.merge(e.getKey(), share, Double::sum);
                    if (voidedTarget) voided += share * CombatTracker.VOID_SHARE;
                }
            }
        }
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

    private Base base(String target) {
        Base b = bases.get(target);
        if (b == null) {
            if (bases.size() >= 500) return bases.computeIfAbsent("(others)", k -> new Base());
            b = new Base();
            bases.put(target, b);
        }
        return b;
    }

    /**
     * A weapon hit you dealt to {@code name} (the entity {@code target}: its UUID, or the name when it is not known): it counts in "All"
     * and on the opponent; what dealt it is booked by {@link #kindHit}, at once or once it is known.
     */
    void dealt(long now, String name, String target, long amount, boolean crit, Flags f) {
        touch(now);
        dealt.add(amount, crit);
        Opp o = opp(name);
        o.dealt.add(amount, crit);
        Base b = base(target);
        for (Proc a : f.afflicted()) if (onYourHits(a)) addAil(a.key().substring(4), amount);
        if (f.purified()) purify += amount * PURIFY_LOST;
        if (f.shock()) {
            b.shockSum += amount;
            b.shockN++;
            b.shockSeen = true;
        } else if (!b.shockSeen) {
            b.preSum += amount;
            b.preN++;
        }
        if (now < chillUntil) hitsChilled++;
        else {
            hitsClear++;
            sumClear += amount;
        }
        MobChill m = mobChill.get(target);
        if (m != null) m.last = Math.max(m.last, now);
    }

    /** Whether the ailment's row counts your hits on the afflicted target: not Chill and Purify, which change the target's hits on you. */
    private static boolean onYourHits(Proc a) {
        return a != Proc.OUT_PURIFY && a != Proc.OUT_CHILL;
    }

    /** A weapon hit whose {@code kind} is known at once: {@link #dealt} and {@link #kindHit} together. */
    void dealt(long now, String name, long amount, boolean crit, Flags f, String kind) {
        dealt(now, name, name, amount, crit, f);
        kindHit(kind, amount, crit, f.afflicted());
    }

    /** What dealt a hit already counted by {@link #dealt}: its {@code kind} line, and the kind's share of the ailments it hit under. */
    void kindHit(String kind, long amount, boolean crit, List<Proc> afflicted) {
        kinds.computeIfAbsent(kind, k -> new Side()).add(amount, crit);
        for (Proc a : afflicted) if (onYourHits(a)) addAil(kind + "." + a.key().substring(4), amount);
    }

    /** Damage your {@link #SOURCES Thorns or Reflect} dealt to {@code name}: its own line and the opponent's total, not "All". */
    void sourceHit(long now, String name, long amount, String source) {
        touch(now);
        opp(name).dealt.add(amount, false);
        kinds.computeIfAbsent(source, k -> new Side()).add(amount, false);
    }

    private void addAil(String key, long amount) {
        long[] a = ail.computeIfAbsent(key, k -> new long[2]);
        a[0] += amount;
        a[1]++;
    }

    /** A hit you took from {@code name}. */
    void taken(long now, String name, long amount, boolean crit, Flags f) {
        taken(now, name, name, amount, crit, f);
    }

    /**
     * A hit you took from {@code name} (the entity {@code attacker}: its UUID, or the name): your Purify on it makes its hits 20 % smaller,
     * your Chill makes it swing less often; both rows count its hits on you while afflicted.
     */
    void taken(long now, String name, String attacker, long amount, boolean crit, Flags f) {
        touch(now);
        taken.add(amount, crit);
        opp(name).taken.add(amount, crit);
        if (f.resistance()) resistance += amount * RESIST_PREVENTED;
        if (f.afflicted().contains(Proc.OUT_PURIFY)) {
            addAil("purify", amount);
            purifyOpp += amount * PURIFY_LOST;
        }
        boolean chilled = f.afflicted().contains(Proc.OUT_CHILL);
        if (chilled) addAil("chill", amount);
        MobChill m = mobChill(attacker, now);
        if (m != null) {
            m.last = Math.max(m.last, now);
            if (chilled || now < m.chilledUntil) m.chilledHits++;
            else {
                m.clearHits++;
                m.clearSum += amount;
            }
        }
        if (now < theirChillUntil) takenChilled++;
        else {
            takenClear++;
            takenSumClear += amount;
        }
    }

    /** A chill on you, from a player's or a mob's hit: for {@value #DEBUFF_MS} ms you swing less often. */
    void chillOnYou(long now) {
        chillMs += added(now, chillUntil);
        chillUntil = now + DEBUFF_MS;
    }

    /** Your chill on the player you fight. */
    void chillOnThem(long now) {
        theirChillMs += added(now, theirChillUntil);
        theirChillUntil = now + DEBUFF_MS;
    }

    /** Your chill on the mob {@code target} (its UUID, or its name). */
    void mobChilled(long now, String target) {
        MobChill m = mobChill(target, now);
        if (m == null) return;
        m.chilledMs += added(now, m.chilledUntil);
        m.chilledUntil = now + DEBUFF_MS;
        m.last = Math.max(m.last, now);
    }

    private @Nullable MobChill mobChill(String key, long now) {
        MobChill m = mobChill.get(key);
        if (m == null && mobChill.size() < 500) {
            m = new MobChill();
            m.first = m.last = now;
            mobChill.put(key, m);
        }
        return m;
    }

    /** Your poison on the player {@code name}: it stops their regeneration for {@value #DEBUFF_MS} ms. */
    void oppPoisoned(long now, String name) {
        Regen r = regen.computeIfAbsent(name, k -> new Regen());
        r.poisonMs += added(now, r.poisonUntil);
        r.poisonUntil = now + DEBUFF_MS;
    }

    /**
     * Your hit of {@code amount} on the player {@code name} left them at {@code hpAfter}: what they gained since your last hit is their
     * regeneration while not poisoned. A gain while poisoned is a heal by life steal, which ends the poison: what was left of it no longer
     * counts.
     */
    void oppHp(long now, String name, long amount, long hpAfter) {
        Regen r = regen.computeIfAbsent(name, k -> new Regen());
        if (r.lastHp >= 0) {
            long rise = hpAfter + amount - r.lastHp, gap = now - r.lastAt;
            if (r.lastAt < r.poisonUntil) {
                if (rise > 0 && now < r.poisonUntil) {
                    r.poisonMs -= r.poisonUntil - now;
                    r.poisonUntil = now;
                }
            } else if (gap <= REGEN_GAP) {
                r.clearMs += gap;
                if (rise > 0) r.gained += rise;
            }
        }
        r.lastHp = hpAfter;
        r.lastAt = now;
    }

    /** The new time a debuff of {@value #DEBUFF_MS} ms from {@code now} adds to one that lasts until {@code until}. */
    private static long added(long now, long until) {
        return now + DEBUFF_MS - Math.max(now, until);
    }

    void proc(long now, Proc p, @Nullable String opponent, @Nullable String kind) {
        touch(now);
        procs.merge(p.key(), 1L, Long::sum);
        if (opponent != null) opp(opponent).procs.merge(p.key(), 1L, Long::sum);
        if (kind != null) kproc(kind, p, opponent);
        if (p == Proc.IN_POISON) {
            poisonMs += added(now, poisonUntil);
            poisonUntil = now + DEBUFF_MS;
        }
    }

    /** Your proc {@code p} by the weapon {@code kind} of the hit it came with (an ability's procs are not split). */
    void kproc(String kind, Proc p, @Nullable String opponent) {
        if (!p.mine() || !(kind.equals(MAIN) || kind.equals(CROSSBOW))) return;
        kprocs.merge(kind + "." + p.key(), 1L, Long::sum);
        if (opponent != null) opp(opponent).kprocs.merge(kind + "." + p.key(), 1L, Long::sum);
    }

    /** An ailment Shake It Off cleared with {@code leftMs} of its time left. */
    void shakeClear(String ailment, long leftMs) {
        long[] s = shake.computeIfAbsent(ailment, k -> new long[2]);
        s[0] += Math.max(0, leftMs);
        s[1]++;
    }

    /** {@code procs} Death Rites procs, each taking {@link CooldownJumps#PROC_MS} off Death's Grasp. */
    void ritesProc(int procs) {
        long[] s = rites.computeIfAbsent(RITES, k -> new long[2]);
        s[0] += procs * CooldownJumps.PROC_MS;
        s[1] += procs;
    }

    /** A heal from {@code source} that Holy Blessing doubled: {@code extra} HP of it came from the double. */
    void holyDouble(String source, long extra) {
        long[] s = holy.computeIfAbsent(source, k -> new long[2]);
        s[0] += extra;
        s[1]++;
    }

    /** Health received from {@code source} ({@link HealSources}). */
    void heal(long now, String source, long amount) {
        if (lastEvent > 0 && now - lastEvent <= CombatTracker.FIGHT_GAP) touch(now); // inside a fight it keeps it going

        long[] h = heals.computeIfAbsent(source, k -> new long[2]);
        h[0] += amount;
        h[1]++;
        if (source.equals(HealSources.POTION)) {
            healTotal += amount;
            healCount++;
        }
        if (now >= poisonUntil) {
            if (source.equals(HealSources.REGEN)) regenClear += amount;
        } else if (source.equals(HealSources.LIFESTEAL)) { // a heal by life steal ends the poison on you
            poisonMs -= poisonUntil - now;
            poisonUntil = now;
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
        double shock = 0;
        for (Base b : bases.values()) shock += b.shockExtra();
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("scorch", scorch);
        m.put("purify", purify);
        m.put("strength", strength);
        m.put("combo", comboStrike);
        m.put("resistance", resistance);
        m.put("shock", shock);
        m.put("void", voided);
        for (String k : List.of("crit", "execute", "shatter", "cleave", "crush"))
            m.put(k, procExtra.getOrDefault(k, 0.0));
        m.put("poison", poisonLost());
        m.put("chill", chillLost());
        m.put("poisonOpp", oppPoisonLost());
        m.put("chillOpp", chillPrevented());
        m.put("purifyOpp", purifyOpp);
        return m;
    }

    /**
     * About how much regeneration the poison on you blocked (DR prints nothing for a blocked heal): your regeneration per second outside
     * poison (DR's "Healing" lines) times the poisoned seconds. The poison counts until it wears off, in combat or not, or until a heal by
     * life steal ends it. An estimate.
     */
    double poisonLost() {
        if (poisonMs <= 0) return 0;
        double poisoned = Math.min(poisonMs / 1000.0, seconds());
        double clear = seconds() - poisoned;
        return clear >= 1 && regenClear > 0 ? regenClear / clear * poisoned : 0;
    }

    /**
     * About how much regeneration your poison blocked on the players you fought: each one's regeneration per second while not poisoned
     * (the HP their name gained between two of your hits, {@link #oppHp}) times the seconds your poison was on them. An estimate.
     */
    double oppPoisonLost() {
        double lost = 0;
        for (Regen r : regen.values()) lost += r.perMs() * Math.max(0, r.poisonMs);
        return lost;
    }

    /**
     * About how much damage a chill on you cost (chill lowers your energy, so you swing less often): your hits per second
     * while not chilled, minus the same while chilled, times the chilled seconds and your average hit while not chilled. Only when each
     * part lasted {@value #CHILL_MIN_SECONDS} s; else 0. An estimate.
     */
    double chillLost() {
        return chillDiff(chillMs, hitsChilled, hitsClear, sumClear);
    }

    /**
     * About how much damage your chill prevented: on a player the same as {@link #chillLost} with their hits on you; on each mob its hits on
     * you per second while not chilled against while chilled, over the time it was seen.
     */
    double chillPrevented() {
        double sum = chillDiff(combatSeconds(), theirChillMs, takenChilled, takenClear, takenSumClear);
        for (MobChill m : mobChill.values()) sum += m.prevented();
        return sum;
    }

    private double chillDiff(long chilledMs, long chilledHits, long clearHits, long clearSum) {
        return chillDiff(combatSeconds(), chilledMs, chilledHits, clearHits, clearSum);
    }

    private static double chillDiff(double secs, long chilledMs, long chilledHits, long clearHits, long clearSum) {
        double chilled = Math.min(chilledMs / 1000.0, secs);
        double clear = secs - chilled;
        if (chilled < CHILL_MIN_SECONDS || clear < CHILL_MIN_SECONDS || clearHits == 0) return 0;
        double fewer = clearHits / clear - chilledHits / chilled;
        return Math.max(0, fewer) * chilled * (clearSum / (double) clearHits);
    }
}
