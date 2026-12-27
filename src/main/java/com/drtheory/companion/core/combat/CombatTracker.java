package com.drtheory.companion.core.combat;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * Turns DR's damage lines, combat notices, sounds and potion heals into what the combat feature keeps, with every time passed in
 * ({@code now} in epoch ms), so a replay of a log and the game behave the same:
 *
 * <ul>
 *   <li>PvE: all damage on mobs of one play session (join to disconnect) is one tally;
 *   <li>a boss ({@code isBoss}) gets one tally per fight, a PvP opponent one per fight, and each ends after {@link #END_GAP} ms without
 *       damage to or from it;
 *   <li>the meter's {@link #live() current fight} restarts after {@link #FIGHT_GAP} ms without a hit, proc or heal (a heal outside a
 *       fight starts none) and carries the estimates the HUD; the PvE and PvP {@link #clock fights} give the meter its divisor
 *       shows.
 * </ul>
 *
 * A proc is told by its notice, and by its sound when the notice is off: a sound counts only when no notice for the same proc comes within
 * {@link #MATCH} ms, a notice only when no sound already counted for it, so nothing counts twice. Accuracy is not counted: DR broadcasts
 * nothing for it (the splash sound is an elemental hit's). Your crit, shatter, cleave, crush and execute raise the hit they came with by
 * their measured multipliers ({@link #CRIT}, {@link #SHATTER} ...), Scorch and Strength by theirs; what they added together is shared
 * between them by the weight of each factor, and the hit is booked on the line of its combination by weapon ("crit+crush" with
 * Scorch on); on a voided target a quarter of every on-hit proc's share is Void's.
 * Damage from the environment (FALL, LAVA ...) is kept on its own lines. A finished boss or PvP tally, and the PvE tally every
 * {@link #SAVE_EVERY} ms while it changes and when the session ends, goes to the sink as a row of {@link CombatRecord}.
 *
 * <p>What dealt a hit you dealt: an ability when DR marks it {@code ✾} (named after the artifact in hand, {@link Env#ability}); your
 * Thorns or Reflect when the line names them (their own lines, outside "All"); the crossbow when one of your bolts is removed next to
 * an entity within {@link #LAND_MATCH} ms of the line, or the hit came within {@link #PIERCE_AFTER_SPAWN} ms after a bolt of yours
 * left and that bolt lands within {@link #PIERCE_LAND} ms (impact passes through the first target). Otherwise a hit within
 * {@link #MELEE} ms after your own attack on an entity is the main weapon's; else a bolt of yours still in flight that left at most
 * {@link #FLIGHT} ms before the hit and no other hit used makes it the crossbow's (a bolt that kills its target flies on, so its removal
 * comes late or never); else the first hit within {@link #UNSEEN_SHOT} ms after a shot whose bolt the client never saw (the server
 * removed it before sending it) is the crossbow's; else the main weapon. Each landed bolt counts once for each entity it hits (multishot, chain, impact). A hit waits until its weapon is known;
 * "All" and the opponent count it at once. Pure.
 */
public final class CombatTracker {

    public static final long FIGHT_GAP = FightClock.GAP,
            END_GAP = 15000,
            WINDOW = 8000,
            MATCH = 150,
            ATTRIB = 2500,
            SAVE_EVERY = 30000,
            /** A hit line this close to one of your bolts being removed next to an entity is that bolt's (measured: 0–2 ms). */
            LAND_MATCH = 20,
            /** A hit this soon after one of your bolts left may be its first target when the bolt goes through (impact). */
            PIERCE_AFTER_SPAWN = 60,
            /** ... if one of your bolts lands this soon after the hit. */
            PIERCE_LAND = 1000,
            /** A hit this soon after your own attack on an entity is the main weapon's, unless a bolt landed with it. */
            MELEE = 500,
            /** A bolt still in flight this long after it left can be the hit's. */
            FLIGHT = 800,
            /** A shot whose bolt never showed: the first hit this soon after it is the bolt's. */
            UNSEEN_SHOT = 700,
            /** A bolt that appears this close to a shot sound is that shot's. */
            SHOT_SPAWN = 10;

    /** The measured damage of a hit with the proc against a plain hit (combat rework 2.1). */
    public static final double CRIT = 2.15, SHATTER = 1.74, CLEAVE = 1.47, CRUSH = 1.42, EXECUTE_SLOPE = 1.23;
    /** Void makes on-hit procs 4/3 as likely: a quarter of what they added on a voided target is Void's. */
    static final double VOID_SHARE = 1 / 4.0;

    /** The status effects on the player that change damage (DR's status-bar glyphs). */
    public interface Env {
        boolean strength();

        boolean resistance();

        /**
         * The ailments on the entity {@code target} (its UUID) by the icons on its name plate ({@link Proc#OUT_SCORCH} ... {@link
         * Proc#OUT_VOID}), or null when its plate cannot be read (then your notices of the last {@link #WINDOW} ms count).
         */
        default @Nullable Set<Proc> ailments(String target) {
            return null;
        }

        /** The maximum HP of the entity {@code target} by its plate's health bar, or -1 when not known. */
        default long maxHp(String target) {
            return -1;
        }

        /** Whether Combo Strike works now: The Fast is running and the skill tree shows that modifier chosen. */
        default boolean comboStrike() {
            return false;
        }

        /** The ability of the artifact in hand or held a moment ago ("Smite"), or null. */
        default @Nullable String ability() {
            return null;
        }
    }

    /** One open tally with what it is. */
    private static final class Ctx {
        final String kind, name;
        final Tally tally = new Tally();
        long last;
        boolean dirty;

        Ctx(String kind, String name) {
            this.kind = kind;
            this.name = name;
        }
    }

    /** A weapon hit whose weapon is not known yet, and your procs that came with it. */
    private static final class Pending {
        final long t, amount;
        final boolean crit, pierce, unseenShot;
        final String name;
        final List<Proc> afflicted;
        final Tally tally, live;
        final List<Proc> procs = new ArrayList<>();
        /** The weapon once decided, and the hit's proc combination ({@link #comboOf}) once its procs are in; booked when both are. */
        @Nullable
        String kind, combo;

        Pending(
                long t,
                String name,
                long amount,
                boolean crit,
                List<Proc> afflicted,
                Tally tally,
                Tally live,
                boolean pierce,
                boolean unseenShot) {
            this.t = t;
            this.name = name;
            this.amount = amount;
            this.crit = crit;
            this.afflicted = afflicted;
            this.tally = tally;
            this.live = live;
            this.pierce = pierce;
            this.unseenShot = unseenShot;
        }
    }

    /** A PvP fight as the HUD lists it. */
    public record PvpLine(String name, long dealt, long taken) {}

    private final Predicate<String> isPlayer;
    private final Predicate<String> isBoss;
    private final Env env;
    private final Consumer<JsonObject> sink;
    private final BooleanSupplier soundFallback;

    private long session;
    private @Nullable Ctx pve;
    private long pveSaved;
    private final Map<String, Ctx> bosses = new TreeMap<>(), pvp = new TreeMap<>(), dummies = new TreeMap<>();
    private @Nullable Ctx lastCtx;
    private long lastCtxAt;
    private @Nullable String lastOut, lastOutTarget, lastIn, lastOutKind;
    private long lastOutAt, lastInAt;
    private long lastShotAt, lastSpawnAt, lastLandAt;
    private boolean shotSeen, shotUsed;
    private long attackedAt;
    /** Your bolts in flight: {leave time, 1 once a hit used it}, oldest first. */
    private final ArrayDeque<long[]> flying = new ArrayDeque<>();

    private final List<Pending> pending = new ArrayList<>();
    private @Nullable Pending lastPending;

    private final FightClock pveClock = new FightClock(), pvpClock = new FightClock();
    private Tally live = new Tally();
    private long liveLast;

    private final TargetAilments until;
    private final List<Object[]> pendingAilments = new ArrayList<>(); // {Proc, time}
    private long purifyUntil;

    private final Map<Proc, ArrayDeque<Long>> soundCounted = new EnumMap<>(Proc.class);
    private final Map<Proc, Long> noticeAt = new EnumMap<>(Proc.class);
    private @Nullable Struck struck;
    /** Whether the last hit you dealt carried a damage proc or a crit, and whether its line (proc or normal) is booked for good. */
    private boolean struckProc, struckCrit, struckDone = true;
    /** The damage procs that came with the last hit you dealt. */
    private final EnumSet<Proc> struckProcs = EnumSet.noneOf(Proc.class);

    private final List<Object[]> earlyProcs =
            new ArrayList<>(); // {Proc, time}: your procs that came before their hit line

    /** A tracker that counts procs from sounds when their notices are off (tests; the game passes its setting). */
    public CombatTracker(Predicate<String> isPlayer, Predicate<String> isBoss, Env env, Consumer<JsonObject> sink) {
        this(isPlayer, isBoss, env, sink, () -> true, new TargetAilments());
    }

    /** {@code soundFallback}: whether a sound counts as its proc when no notice does. */
    public CombatTracker(
            Predicate<String> isPlayer,
            Predicate<String> isBoss,
            Env env,
            Consumer<JsonObject> sink,
            BooleanSupplier soundFallback) {
        this(isPlayer, isBoss, env, sink, soundFallback, new TargetAilments());
    }

    /** {@code ailments}: where your ailments on targets are kept, shared with the features that read them. */
    public CombatTracker(
            Predicate<String> isPlayer,
            Predicate<String> isBoss,
            Env env,
            Consumer<JsonObject> sink,
            BooleanSupplier soundFallback,
            TargetAilments ailments) {
        this.until = ailments;
        this.isPlayer = isPlayer;
        this.isBoss = isBoss;
        this.env = env;
        this.sink = sink;
        this.soundFallback = soundFallback;
    }

    /** The meter's current fight. */
    public Tally live() {
        return live;
    }

    /** The PvE or the PvP fight: hits dealt and taken against mobs (or players) and the heals inside it. */
    public FightClock clock(boolean pvp) {
        return pvp ? pvpClock : pveClock;
    }

    /** When the current fight last changed (0 = never). */
    public long liveLast() {
        return liveLast;
    }

    /** The PvP fights still open, those with a hit in the last {@code withinMs} ms. */
    public List<PvpLine> pvpLines(long now, long withinMs) {
        List<PvpLine> out = new ArrayList<>();
        for (Ctx c : pvp.values())
            if (now - c.last <= withinMs) out.add(new PvpLine(c.name, c.tally.dealt.total, c.tally.taken.total));
        return out;
    }

    // ------------------------------------------------------------------ hits

    /** A hit line: {@code out} for damage you dealt to {@code name}, else taken from it; {@code mark} is the crit mark (✦) or a space. */
    public void hit(long now, boolean out, String name, long amount, char mark) {
        hit(now, out, name, amount, mark, null);
    }

    /**
     * Like {@link #hit(long, boolean, String, long, char)}; {@code source} is the line's "(Thorns)" or "(Reflect)", which no weapon dealt.
     * A boss is told by the name without DR's element mark (so "✹ The Dark One" is the boss the map knows); the menu keeps the mark in
     * front of a mob's name. Damage taken from the environment (FALL, LAVA ...) goes on its own line per source.
     */
    public void hit(long now, boolean out, String rawName, long amount, char mark, @Nullable String source) {
        hit(now, out, rawName, amount, mark, source, null);
    }

    /**
     * Like {@link #hit(long, boolean, String, long, char, String)}; {@code target} is the entity the hit landed on (its UUID) when the
     * game knows it: its ailments, shock and void are its own, so two mobs with the same name never share them.
     */
    public void hit(
            long now,
            boolean out,
            String rawName,
            long amount,
            char mark,
            @Nullable String source,
            @Nullable String target) {
        hit(now, out, rawName, amount, mark, source, target, -1);
    }

    /**
     * Like {@link #hit(long, boolean, String, long, char, String, String)}; {@code hpAfter} is the target's HP the line shows after the
     * hit ({@code [N HP]}, -1 unknown), which with its plate's maximum gives the share it was missing (the execute bonus).
     */
    public void hit(
            long now,
            boolean out,
            String rawName,
            long amount,
            char mark,
            @Nullable String source,
            @Nullable String target,
            long hpAfter) {
        advance(now);
        String clean = isPlayer.test(rawName) ? rawName : Names.clean(rawName);
        if (!out && Names.environment(clean) && !isPlayer.test(clean)) {
            ensureSession(now);
            Ctx c = ctxOf(clean, now);
            c.tally.envHit(clean, amount);
            c.dirty = true;
            return; // on its own line; it neither starts nor keeps a fight
        }
        String name = shown(rawName);
        boolean crit = mark == '✦';
        String key = target != null ? target : clean;
        double missing = missing(target, amount, hpAfter);
        (isPlayer.test(name) ? pvpClock : pveClock).hit(now);
        Tally.Flags f = flags(now, out, key, target != null);
        ensureSession(now);
        Ctx c = ctxOf(name, now);
        resetLive(now);
        if (out) {
            dealt(now, name, key, amount, crit, mark == '✾', source, f, c.tally);
            if (source == null) {
                String kind = mark == '✾' ? Tally.ABILITY : lastPending == null ? lastOutKind : null;
                Pending waiting = kind == null ? lastPending : null;
                struck(
                        new Struck(
                                now,
                                amount,
                                missing,
                                f.voided(),
                                f.scorch(),
                                f.strength(),
                                mark == '✾' ? 1 : comboFactor(name),
                                kind,
                                waiting,
                                c.tally,
                                live),
                        crit);
            }
            if (hpAfter >= 0 && isPlayer.test(name)) {
                c.tally.oppHp(now, name, amount, hpAfter);
                live.oppHp(now, name, amount, hpAfter);
            }
            lastOut = name;
            lastOutTarget = key;
            lastOutAt = now;
            applyPending(key, now);
        } else {
            c.tally.taken(now, name, key, amount, crit, f);
            live.taken(now, name, key, amount, crit, f);
            c.tally.procHit(crit ? "in.crit" : "in.plain", amount);
            live.procHit(crit ? "in.crit" : "in.plain", amount);
            lastIn = name;
            lastInAt = now;
        }
        c.last = now;
        c.dirty = true;
        lastCtx = c;
        lastCtxAt = now;
        if (!out && crit) count(Proc.IN_CRIT, name, now);
    }

    /** The share of its HP the target was missing before the hit (0–1), or -1 when its maximum is not known. */
    private double missing(@Nullable String target, long amount, long hpAfter) {
        if (target == null || hpAfter < 0) return -1;
        long max = env.maxHp(target);
        if (max <= 0) return -1;
        return Math.max(0, Math.min(1, 1 - (hpAfter + amount) / (double) max));
    }

    /**
     * A weapon or ability hit you dealt, which your procs within {@link #MATCH} ms belong to: whether Scorch was on the target and
     * Strength on you, and what dealt it ({@code kind}, or the {@code pending} hit whose weapon is decided later).
     */
    private record Struck(
            long t,
            long amount,
            double missing,
            boolean voided,
            boolean scorch,
            boolean strength,
            double combo,
            @Nullable String kind,
            @Nullable Pending pending,
            Tally tally,
            Tally live) {}

    private void struck(Struck s, boolean crit) {
        finishStruck();
        struck = s;
        struckProc = false;
        struckCrit = crit;
        struckDone = false;
        struckProcs.clear();
        if (crit) procHit(s, "out.crit");
        for (Iterator<Object[]> it = earlyProcs.iterator(); it.hasNext(); ) {
            Object[] e = it.next();
            if (s.t() - (Long) e[1] <= MATCH) procOnHit((Proc) e[0], s);
            it.remove();
        }
    }

    /** Your proc {@code p} came with the hit {@code s}: a damage proc is booked on its line and joins the hit's combination. */
    private void procOnHit(Proc p, Struck s) {
        if (!p.addsDamage()) return;
        if (s == struck) {
            struckProc = true;
            struckProcs.add(p);
        }
        procHit(s, p.key());
    }

    /**
     * A damage proc's measured multiplier on the hit {@code s} (shatter ×{@value #SHATTER}, cleave ×{@value #CLEAVE}, crush ×{@value
     * #CRUSH}, execute 1 + {@value #EXECUTE_SLOPE} × the share of HP missing), or 0 when not known.
     */
    private static double mult(Proc p, Struck s) {
        return switch (p) {
            case OUT_SHATTER -> SHATTER;
            case OUT_CLEAVE -> CLEAVE;
            case OUT_CRUSH -> CRUSH;
            case OUT_EXECUTE -> s.missing() >= 0 ? 1 + EXECUTE_SLOPE * s.missing() : 0;
            default -> 0;
        };
    }

    /**
     * The hit's combination: its damage procs in {@link Proc} order ({@code crit+crush}, {@code plain} with none), then {@code @} and
     * the effects that raised it ({@code @scorch}, {@code @strength}, {@code @scorch+strength}).
     */
    static String comboOf(boolean crit, Set<Proc> procs, boolean scorch, boolean strength) {
        List<String> parts = new ArrayList<>();
        if (crit) parts.add("crit");
        for (Proc p : procs) if (p != Proc.OUT_CRIT) parts.add(p.key().substring(4));
        String c = parts.isEmpty() ? "plain" : String.join("+", parts);
        if (scorch && strength) return c + "@scorch+strength";
        if (scorch) return c + "@scorch";
        return strength ? c + "@strength" : c;
    }

    /** Books the hit {@code s} on the proc line {@code key} ({@link Tally#phits}). */
    private static void procHit(Struck s, String key) {
        for (Tally t : s.tally() == s.live() ? List.of(s.tally()) : List.of(s.tally(), s.live()))
            t.procHit(key, s.amount());
    }

    /**
     * The last hit you dealt is past {@link #MATCH}, so all its procs are in: with no damage proc and no crit it is a normal hit ({@code
     * out.plain}); what its crit, procs, Scorch and Strength added together is shared between them ({@link Tally#shares}); and it is booked
     * on its combination's line by weapon ({@link Tally#combos}), now or once its weapon is decided.
     */
    private void finishStruck() {
        Struck s = struck;
        if (s == null || struckDone) return;
        if (!struckProc && !struckCrit) procHit(s, "out.plain");
        Map<String, Double> factors = new LinkedHashMap<>();
        if (struckCrit) factors.put("crit", CRIT);
        for (Proc p : struckProcs) {
            double m = mult(p, s);
            if (m > 1) factors.put(p.key().substring(4), m);
        }
        if (s.scorch()) factors.put("scorch", Tally.SCORCH);
        if (s.strength()) factors.put("strength", Tally.STRENGTH);
        if (s.combo() > 1) factors.put("combo", s.combo());
        for (Tally t : tallies(s.tally(), s.live())) t.shares(s.amount(), factors, s.voided());
        String combo = comboOf(struckCrit, struckProcs, s.scorch(), s.strength());
        Pending p = s.pending();
        if (s.kind() != null) bookCombo(s.tally(), s.live(), s.kind(), combo, s.amount());
        else if (p != null && p.kind != null) bookCombo(p.tally, p.live, p.kind, combo, p.amount);
        else if (p != null) p.combo = combo;
        struckDone = true;
    }

    /** Combo Strike (The Fast's skill modifier): +5 % a consecutive hit on the same target, up to 40 %. */
    static final double COMBO_STEP = 0.05, COMBO_MAX = 0.40;

    private @Nullable String comboTarget;
    private int comboHits;

    /**
     * The factor Combo Strike gave a weapon hit on {@code name}: 1 while it is not working ({@link Env#comboStrike}), else 1 + 5 % for
     * each hit before it on the same target since the streak began (a new target starts a new one), at most 1.4.
     */
    private double comboFactor(String name) {
        if (!env.comboStrike()) {
            comboTarget = null;
            comboHits = 0;
            return 1;
        }
        if (!name.equals(comboTarget)) {
            comboTarget = name;
            comboHits = 0;
        }
        return 1 + Math.min(COMBO_STEP * comboHits++, COMBO_MAX);
    }

    private static void bookCombo(Tally tally, Tally live, String kind, String combo, long amount) {
        for (Tally t : tallies(tally, live)) t.comboHit(kind + "." + combo, amount);
    }

    private static List<Tally> tallies(Tally tally, Tally live) {
        return tally == live ? List.of(tally) : List.of(tally, live);
    }

    /** Books a hit you dealt by what dealt it (see the class comment); a weapon hit may wait for one of your bolts to land. */
    private void dealt(
            long now,
            String name,
            String key,
            long amount,
            boolean crit,
            boolean ability,
            @Nullable String source,
            Tally.Flags f,
            Tally tally) {
        String src = source == null ? null : sourceKey(source);
        if (src != null) {
            tally.sourceHit(now, name, amount, src);
            live.sourceHit(now, name, amount, src);
            lastOutKind = null;
            lastPending = null;
            return;
        }
        tally.dealt(now, name, key, amount, crit, f);
        live.dealt(now, name, key, amount, crit, f);
        if (ability) {
            String n = env.ability();
            for (Tally t : tallies(tally)) {
                t.kindHit(Tally.ABILITY, amount, crit, f.afflicted());
                if (n != null) t.kindHit(Tally.ABILITY_PREFIX + n, amount, crit, List.of());
            }
            lastOutKind = Tally.ABILITY;
            lastPending = null;
            return;
        }
        boolean unseen =
                lastShotAt > 0 && !shotSeen && !shotUsed && now >= lastShotAt && now - lastShotAt <= UNSEEN_SHOT;
        if (unseen) shotUsed = true;
        boolean pierce = lastSpawnAt > 0 && now >= lastSpawnAt && now - lastSpawnAt <= PIERCE_AFTER_SPAWN;
        Pending p = new Pending(now, name, amount, crit, f.afflicted(), tally, live, pierce, unseen);
        lastPending = p;
        lastOutKind = null;
        if (lastLandAt > 0 && now - lastLandAt <= LAND_MATCH) resolve(p, Tally.CROSSBOW);
        else pending.add(p);
    }

    /** {@code "Thorns"} / {@code "Reflect"} to their line's key; another source counts as Thorns would (no weapon dealt it). */
    private static String sourceKey(String source) {
        return source.trim().equalsIgnoreCase("Reflect") ? Tally.REFLECT : Tally.THORNS;
    }

    /** The fight's tally and the meter's, once each. */
    private List<Tally> tallies(Tally tally) {
        return tallies(tally, live);
    }

    private void resolve(Pending p, String kind) {
        for (Tally t : p.tally == p.live ? List.of(p.tally) : List.of(p.tally, p.live)) {
            t.kindHit(kind, p.amount, p.crit, p.afflicted);
            for (Proc pr : p.procs) t.kproc(kind, pr, p.name);
        }
        p.procs.clear();
        p.kind = kind;
        String combo = p.combo;
        if (combo != null) bookCombo(p.tally, p.live, kind, combo, p.amount);
        if (lastPending == p) {
            lastOutKind = kind;
            lastPending = null;
        }
    }

    /** Decides the hits that waited long enough: the main weapon, or the crossbow for the first hit after an unseen bolt. */
    private void resolveDue(long now, boolean all) {
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (all || now - p.t > (p.pierce ? PIERCE_LAND : LAND_MATCH)) {
                it.remove();
                resolve(p, undecided(p));
            }
        }
    }

    /** The weapon of a hit no bolt landed with: your attack just before it, else a bolt in flight, else an unseen shot, else melee. */
    private String undecided(Pending p) {
        if (attackedAt > 0 && p.t >= attackedAt && p.t - attackedAt <= MELEE) return Tally.MAIN;
        for (long[] b : flying)
            if (b[1] == 0 && p.t >= b[0] && p.t - b[0] <= FLIGHT) {
                b[1] = 1;
                return Tally.CROSSBOW;
            }
        return p.unseenShot ? Tally.CROSSBOW : Tally.MAIN;
    }

    /** You attacked an entity yourself (the client's own attack) at {@code now}. */
    public void attacked(long now) {
        attackedAt = now;
    }

    /** One of your bolts was removed away from any entity, or stuck: it is no longer in flight. */
    public void boltGone(long now) {
        flying.pollFirst();
        pruneFlying(now);
    }

    private void pruneFlying(long now) {
        while (!flying.isEmpty() && now - flying.peekFirst()[0] > 3 * FLIGHT) flying.pollFirst();
    }

    /** One of your crossbow shots was heard at {@code now}. */
    public void crossbowShot(long now) {
        lastShotAt = now;
        shotSeen = lastSpawnAt > 0 && Math.abs(now - lastSpawnAt) <= SHOT_SPAWN;
        shotUsed = false;
    }

    /** One of your bolts (or arrows) appeared at {@code now}. */
    public void boltSpawned(long now) {
        lastSpawnAt = now;
        pruneFlying(now);
        flying.addLast(new long[] {now, 0});
        if (lastShotAt > 0 && Math.abs(now - lastShotAt) <= SHOT_SPAWN) shotSeen = true;
    }

    /** One of your bolts was removed next to an entity at {@code now}: it landed (or was dodged or blocked). */
    public void boltLanded(long now) {
        lastLandAt = now;
        flying.pollFirst(); // the oldest bolt in flight is the one that landed (it may have been used by its hit
        // already)
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            boolean near = Math.abs(now - p.t) <= LAND_MATCH;
            boolean through = p.pierce && now >= p.t && now - p.t <= PIERCE_LAND;
            if (near || through) {
                it.remove();
                resolve(p, Tally.CROSSBOW);
            }
        }
    }

    /** A fight event after a pause starts the meter's fight over; the event itself belongs to the new one. */
    private void resetLive(long now) {
        if (liveLast > 0 && now - liveLast > FIGHT_GAP) live = new Tally();
        liveLast = now;
    }

    private void ensureSession(long now) {
        if (session == 0) session = now;
    }

    /** What was in force for a hit on {@code key}: its plate's ailments when the entity is known and readable, else your notices. */
    private Tally.Flags flags(long now, boolean out, String key, boolean entity) {
        if (!out) { // your purify on the attacker makes its hits 20 % smaller, your chill makes it swing less often
            Set<Proc> plate = entity ? env.ailments(key) : null;
            List<Proc> onIt = new ArrayList<>();
            for (Proc a : List.of(Proc.OUT_CHILL, Proc.OUT_PURIFY))
                if (plate != null ? plate.contains(a) : on(key, a, now)) onIt.add(a);
            return new Tally.Flags(false, false, false, false, false, env.resistance(), onIt);
        }
        Set<Proc> plate = entity ? env.ailments(key) : null;
        List<Proc> afflicted = new ArrayList<>();
        for (Proc a : Tally.AILMENTS) if (plate != null ? plate.contains(a) : on(key, a, now)) afflicted.add(a);
        return new Tally.Flags(
                afflicted.contains(Proc.OUT_SCORCH),
                afflicted.contains(Proc.OUT_SHOCK),
                afflicted.contains(Proc.OUT_VOID),
                env.strength(),
                now < purifyUntil,
                false,
                afflicted);
    }

    private boolean on(String name, Proc p, long now) {
        return until.has(name, p, now);
    }

    private void applyPending(String key, long now) {
        for (Iterator<Object[]> it = pendingAilments.iterator(); it.hasNext(); ) {
            Object[] a = it.next();
            if (now - (Long) a[1] <= 1000) until.mark(key, (Proc) a[0], now);
            it.remove();
        }
    }

    // ------------------------------------------------------------------ contexts

    private Ctx ctxOf(String shownName, long now) {
        String name = isPlayer.test(shownName) ? shownName : Names.clean(shownName);
        Map<String, Ctx> map =
                isPlayer.test(name) ? pvp : isBoss.test(name) ? bosses : Names.dummy(name) ? dummies : null;
        if (map == null) {
            if (pve == null) newPve(now);
            return pve;
        }
        Ctx c = map.get(name);
        if (c != null && now - c.last > END_GAP) {
            close(c);
            map.remove(name);
            c = null;
        }
        if (c == null) {
            c = new Ctx(map == pvp ? "pvp" : map == dummies ? "dummy" : "boss", name);
            c.last = now;
            map.put(name, c);
        }
        return c;
    }

    /** The context a proc belongs to: the named opponent's, else the one hit last, else PvE. */
    private Ctx ctxFor(@Nullable String name, long now) {
        ensureSession(now);
        if (name != null) return ctxOf(name, now);
        Ctx l = lastCtx;
        if (l != null && now - lastCtxAt <= ATTRIB) return l;
        if (pve == null) newPve(now);
        return pve;
    }

    private Ctx newPve(long now) {
        pveSaved = now;
        pve = new Ctx("pve", "");
        return pve;
    }

    private void close(Ctx c) {
        if (c.tally.isEmpty()) return;
        sink.accept(CombatRecord.toRow(c.kind, idOf(c), c.name, session, c.tally));
        c.dirty = false;
    }

    private String idOf(Ctx c) {
        return c.kind.equals("pve") ? "pve-" + session : c.kind + "-" + c.tally.start + "-" + c.name;
    }

    /** Closes the fights that ended and saves the PvE tally now and then; call it every second or so. */
    public void advance(long now) {
        resolveDue(now, false);
        Struck last = struck;
        if (last != null && now - last.t() > MATCH) finishStruck();
        earlyProcs.removeIf(e -> now - (Long) e[1] > MATCH);
        for (Map<String, Ctx> map : List.of(bosses, pvp, dummies))
            for (Iterator<Ctx> it = map.values().iterator(); it.hasNext(); ) {
                Ctx c = it.next();
                if (now - c.last > END_GAP) {
                    close(c);
                    it.remove();
                    if (lastCtx == c) lastCtx = null;
                }
            }
        Ctx p = pve;
        if (p != null && p.dirty && now - pveSaved >= SAVE_EVERY) {
            close(p);
            pveSaved = now;
        }
    }

    /** The session ends (disconnect): everything open is saved and forgotten. */
    public void end(long now) {
        resolveDue(now, true);
        finishStruck(); // the session ends: the last hit's proc can no longer come
        for (Map<String, Ctx> map : List.of(bosses, pvp, dummies)) {
            for (Ctx c : map.values()) close(c);
            map.clear();
        }
        Ctx p = pve;
        if (p != null) close(p);
        pve = null;
        session = 0;
        pveSaved = 0;
        lastCtx = null;
        lastOut = lastOutTarget = lastIn = lastOutKind = null;
        lastShotAt = lastSpawnAt = lastLandAt = 0;
        shotSeen = shotUsed = false;
        lastPending = null;
        live = new Tally();
        liveLast = 0;
        pveClock.reset();
        pvpClock.reset();
        until.clear();
        pendingAilments.clear();
        purifyUntil = 0;
        soundCounted.clear();
        noticeAt.clear();
        struck = null;
        struckDone = true;
        struckProcs.clear();
        flying.clear();
        attackedAt = 0;
        earlyProcs.clear();
    }

    // ------------------------------------------------------------------ procs

    /** A combat notice's inner text ("TARGET POISONED"); other notices are ignored. */
    public void notice(long now, String text) {
        Notices.Notice n = Notices.parse(text);
        if (n == null) return;
        Proc p = n.proc();
        ArrayDeque<Long> sounds = soundCounted.get(p);
        if (sounds != null) {
            while (!sounds.isEmpty() && now - sounds.peekFirst() > MATCH) sounds.pollFirst();
            if (!sounds.isEmpty()) { // the sound already counted this one
                sounds.pollFirst();
                return;
            }
        }
        noticeAt.put(p, now);
        count(p, n.name() == null ? null : shown(n.name()), now);
    }

    /** A sound that was heard; only those of a proc count (see {@link Notices#ofSound}). */
    public void sound(long now, String id, float pitch) {
        if (!soundFallback.getAsBoolean()) return;
        Proc p = Notices.ofSound(id, pitch);
        if (p == null) return;
        Long n = noticeAt.get(p);
        if (n != null && now - n <= MATCH) return; // the notice counted it
        soundCounted.computeIfAbsent(p, k -> new ArrayDeque<>()).addLast(now);
        count(p, null, now);
    }

    /**
     * Chill and poison: a chill on you (from a player or a mob); your chill on the player you fight, or on the mob you just hit (by its
     * entity); your poison on a player blocks their regeneration.
     */
    private void effect(Proc p, @Nullable String who, long now, Tally fight) {
        boolean player = who != null && isPlayer.test(who);
        String mob = !player && lastOutTarget != null && now - lastOutAt <= 2000 ? lastOutTarget : null;
        for (Tally t : tallies(fight, live)) {
            if (p == Proc.IN_CHILL) t.chillOnYou(now);
            if (p == Proc.OUT_CHILL && player) t.chillOnThem(now);
            if (p == Proc.OUT_CHILL && mob != null) t.mobChilled(now, mob);
            if (p == Proc.OUT_POISON && player) t.oppPoisoned(now, who);
        }
    }

    /** A player's name as it is, a mob's without DR's element or elite mark ({@link Names#clean}): one opponent per mob name. */
    private String shown(String name) {
        return isPlayer.test(name) ? name : Names.clean(name);
    }

    private void count(Proc p, @Nullable String name, long now) {
        String who = name;
        if (who == null) {
            if (p.theirs() || p.name().startsWith("MY_")) who = now - lastInAt <= ATTRIB ? lastIn : null;
            else who = now - lastOutAt <= ATTRIB ? lastOut : null;
        }
        Ctx c = ctxFor(who, now);
        if (p.mine() && p != Proc.OUT_CRIT) { // a landed crit is the hit's mark, counted with it
            Struck s = struck;
            if (s != null && now - s.t() <= MATCH) procOnHit(p, s);
            else earlyProcs.add(new Object[] {p, now});
        }
        boolean withHit = p.mine() && now - lastOutAt <= ATTRIB;
        Pending waiting = withHit ? lastPending : null;
        String kind = withHit && waiting == null ? lastOutKind : null;
        c.tally.proc(now, p, who, kind);
        c.dirty = true;
        resetLive(now);
        live.proc(now, p, who, kind);
        effect(p, who, now, c.tally);
        if (waiting != null) waiting.procs.add(p);
        if (p == Proc.IN_PURIFY) purifyUntil = now + WINDOW;
        if (p.mine() && p.ailment()) attach(p, now);
    }

    private void attach(Proc p, long now) {
        String t = lastOutTarget;
        if (t != null && now - lastOutAt <= 2000) until.mark(t, p, now);
        else pendingAilments.add(new Object[] {p, now});
    }

    // ------------------------------------------------------------------ potions

    /**
     * Shake It Off cleared the ailment {@code ailment} ({@code Ailments.Ailment#key}) with {@code leftMs} of its time left; it
     * counts on the fight running now and is dropped outside one.
     */
    public void shakeCleared(long now, String ailment, long leftMs) {
        if (!(pveClock.fighting(now) || pvpClock.fighting(now))) return;
        Ctx c = ctxFor(null, now);
        c.tally.shakeClear(ailment, leftMs);
        c.dirty = true;
        resetLive(now);
        live.shakeClear(ailment, leftMs);
    }

    /** Death Rites took 2 s off Death's Grasp {@code procs} times; counts on the fight running now, dropped outside one. */
    public void ritesProcs(long now, int procs) {
        if (procs <= 0 || !(pveClock.fighting(now) || pvpClock.fighting(now))) return;
        Ctx c = ctxFor(null, now);
        c.tally.ritesProc(procs);
        c.dirty = true;
        resetLive(now);
        live.ritesProc(procs);
    }

    /** The heal just booked from {@code source} was doubled by Holy Blessing, {@code extra} HP of it; counts on the fight running now. */
    public void holyDoubled(long now, String source, long extra) {
        if (extra <= 0 || !(pveClock.fighting(now) || pvpClock.fighting(now))) return;
        Ctx c = ctxFor(null, now);
        c.tally.holyDouble(source, extra);
        c.dirty = true;
        resetLive(now);
        live.holyDouble(source, extra);
    }

    /** Health a potion gave back. */
    public void heal(long now, long amount) {
        heal(now, HealSources.POTION, amount);
    }

    /** Health received from {@code source} ({@link HealSources}: regeneration, life steal, an ally's ability, a potion). */
    public void heal(long now, String source, long amount) {
        boolean inFight = pveClock.fighting(now) || pvpClock.fighting(now);
        pveClock.heal(now);
        pvpClock.heal(now);
        Ctx c = ctxFor(null, now);
        c.tally.heal(now, source, amount);
        c.dirty = true;
        if (!inFight) return; // a heal on its own makes no fight
        resetLive(now);
        live.heal(now, source, amount);
    }
}
