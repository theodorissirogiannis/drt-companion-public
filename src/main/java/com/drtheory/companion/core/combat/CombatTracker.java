package com.drtheory.companion.core.combat;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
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
 *   <li>the meter's {@link #live() current fight} restarts after {@link #FIGHT_GAP} ms without a hit and carries the estimates the HUD
 *       shows.
 * </ul>
 *
 * A proc is told by its notice, and by its sound when the notice is off: a sound counts only when no notice for the same proc comes within
 * {@link #MATCH} ms, a notice only when no sound already counted for it, so nothing counts twice. Accuracy has only a sound
 * ({@link Notices#ACCURACY_SOUND}): it counts when no opponent dodge or block notice comes within {@link #MATCH} ms of it. A finished
 * boss or PvP tally, and the PvE tally every {@link #SAVE_EVERY} ms while it changes and when the session ends, goes to the sink as a
 * row of {@link CombatRecord}. Pure.
 */
public final class CombatTracker {

    public static final long FIGHT_GAP = 8000,
            END_GAP = 15000,
            WINDOW = 8000,
            MATCH = 150,
            ATTRIB = 2500,
            SAVE_EVERY = 30000,
            /** A hit this soon after one of your crossbow shots is the bolt's. */
            BOLT_FLIGHT = 1500;

    /** The status effects on the player that change damage (DR's status-bar glyphs). */
    public interface Env {
        boolean strength();

        boolean resistance();

        /** Whether the main hand holds an ability artifact (a hit then is the ability's). */
        default boolean artifact() {
            return false;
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
    private final Map<String, Ctx> bosses = new TreeMap<>(), pvp = new TreeMap<>();
    private @Nullable Ctx lastCtx;
    private long lastCtxAt;
    private @Nullable String lastOut, lastIn, lastOutKind;
    private long lastOutAt, lastInAt, lastShotAt;

    private Tally live = new Tally();
    private long liveLast;

    private final Map<String, Long> until = new HashMap<>();
    private final List<Object[]> pendingAilments = new ArrayList<>(); // {Proc, time}
    private long purifyUntil;

    private final Map<Proc, ArrayDeque<Long>> soundCounted = new EnumMap<>(Proc.class);
    private final Map<Proc, Long> noticeAt = new EnumMap<>(Proc.class);
    private final ArrayDeque<Long> accuracySounds = new ArrayDeque<>();
    private final ArrayDeque<Long> defenceNotices = new ArrayDeque<>();

    /** A tracker that counts procs from sounds when their notices are off (tests; the game passes its setting). */
    public CombatTracker(Predicate<String> isPlayer, Predicate<String> isBoss, Env env, Consumer<JsonObject> sink) {
        this(isPlayer, isBoss, env, sink, () -> true);
    }

    /** {@code soundFallback}: whether a sound counts as its proc when no notice does (accuracy always has only its sound). */
    public CombatTracker(
            Predicate<String> isPlayer,
            Predicate<String> isBoss,
            Env env,
            Consumer<JsonObject> sink,
            BooleanSupplier soundFallback) {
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
     * The name loses DR's elite mark (so "✹ The Dark One" is the boss the map knows); damage taken from the environment (FALL, LAVA ...)
     * is not counted.
     */
    public void hit(long now, boolean out, String rawName, long amount, char mark, @Nullable String source) {
        advance(now);
        String name = isPlayer.test(rawName) ? rawName : Names.clean(rawName);
        if (!out && Names.environment(name) && !isPlayer.test(name)) return;
        boolean crit = mark == '✦';
        Tally.Flags f = flags(now, out, name);
        ensureSession(now);
        Ctx c = ctxOf(name, now);
        resetLive(now);
        if (out) {
            String kind = source != null ? null : kindAt(now);
            c.tally.dealt(now, name, amount, crit, f, kind);
            live.dealt(now, name, amount, crit, f, kind);
            lastOut = name;
            lastOutAt = now;
            lastOutKind = kind;
            applyPending(name, now);
        } else {
            c.tally.taken(now, name, amount, crit, f);
            live.taken(now, name, amount, crit, f);
            lastIn = name;
            lastInAt = now;
        }
        c.last = now;
        c.dirty = true;
        lastCtx = c;
        lastCtxAt = now;
        if (!out && crit) count(Proc.IN_CRIT, name, now);
    }

    /** One of your crossbow shots was heard at {@code now}: hits in its bolt's flight are the crossbow's. */
    public void crossbowShot(long now) {
        lastShotAt = now;
    }

    /** What a hit at {@code now} was dealt with: an ability artifact in hand, a bolt in flight, else the main weapon. */
    private String kindAt(long now) {
        if (env.artifact()) return Tally.ABILITY;
        if (lastShotAt > 0 && now >= lastShotAt && now - lastShotAt <= BOLT_FLIGHT) return Tally.CROSSBOW;
        return Tally.MAIN;
    }

    /** A fight event after a pause starts the meter's fight over; the event itself belongs to the new one. */
    private void resetLive(long now) {
        if (liveLast > 0 && now - liveLast > FIGHT_GAP) live = new Tally();
        liveLast = now;
    }

    private void ensureSession(long now) {
        if (session == 0) session = now;
    }

    private Tally.Flags flags(long now, boolean out, String name) {
        if (!out) return new Tally.Flags(false, false, false, false, false, env.resistance());
        List<Proc> afflicted = new ArrayList<>();
        for (Proc a : Tally.AILMENTS) if (on(name, a, now)) afflicted.add(a);
        return new Tally.Flags(
                on(name, Proc.OUT_SCORCH, now),
                on(name, Proc.OUT_SHOCK, now),
                on(name, Proc.OUT_VOID, now),
                env.strength(),
                now < purifyUntil,
                false,
                afflicted);
    }

    private boolean on(String name, Proc p, long now) {
        Long u = until.get(name + "|" + p.key());
        return u != null && now < u;
    }

    private void applyPending(String name, long now) {
        for (Iterator<Object[]> it = pendingAilments.iterator(); it.hasNext(); ) {
            Object[] a = it.next();
            if (now - (Long) a[1] <= 1000) until.put(name + "|" + ((Proc) a[0]).key(), now + WINDOW);
            it.remove();
        }
    }

    // ------------------------------------------------------------------ contexts

    private Ctx ctxOf(String name, long now) {
        Map<String, Ctx> map = isPlayer.test(name) ? pvp : isBoss.test(name) ? bosses : null;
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
            c = new Ctx(map == pvp ? "pvp" : "boss", name);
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
        flushAccuracy(now);
        for (Map<String, Ctx> map : List.of(bosses, pvp))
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
        flushAccuracy(now + MATCH + 1);
        for (Map<String, Ctx> map : List.of(bosses, pvp)) {
            for (Ctx c : map.values()) close(c);
            map.clear();
        }
        Ctx p = pve;
        if (p != null) close(p);
        pve = null;
        session = 0;
        pveSaved = 0;
        lastCtx = null;
        lastOut = lastIn = lastOutKind = null;
        lastShotAt = 0;
        live = new Tally();
        liveLast = 0;
        until.clear();
        pendingAilments.clear();
        purifyUntil = 0;
        soundCounted.clear();
        noticeAt.clear();
        accuracySounds.clear();
        defenceNotices.clear();
    }

    // ------------------------------------------------------------------ procs

    /** A combat notice's inner text ("TARGET POISONED"); other notices are ignored. */
    public void notice(long now, String text) {
        Notices.Notice n = Notices.parse(text);
        if (n == null) return;
        Proc p = n.proc();
        if (p == Proc.OPP_DODGE || p == Proc.OPP_BLOCK) defenceNotices.addLast(now);
        ArrayDeque<Long> sounds = soundCounted.get(p);
        if (sounds != null) {
            while (!sounds.isEmpty() && now - sounds.peekFirst() > MATCH) sounds.pollFirst();
            if (!sounds.isEmpty()) { // the sound already counted this one
                sounds.pollFirst();
                return;
            }
        }
        noticeAt.put(p, now);
        count(p, n.name() == null ? null : cleaned(n.name()), now);
    }

    /** A sound that was heard; only those of a proc count (see {@link Notices#ofSound}). */
    public void sound(long now, String id, float pitch) {
        if (Notices.isAccuracySound(id)) {
            accuracySounds.addLast(now);
            return;
        }
        if (!soundFallback.getAsBoolean()) return;
        Proc p = Notices.ofSound(id, pitch);
        if (p == null) return;
        Long n = noticeAt.get(p);
        if (n != null && now - n <= MATCH) return; // the notice counted it
        soundCounted.computeIfAbsent(p, k -> new ArrayDeque<>()).addLast(now);
        count(p, null, now);
    }

    private void flushAccuracy(long now) {
        while (!accuracySounds.isEmpty() && now - accuracySounds.peekFirst() >= MATCH) {
            long t = accuracySounds.pollFirst();
            boolean refused = false;
            for (long d : defenceNotices) if (Math.abs(d - t) <= MATCH) refused = true;
            if (!refused) count(Proc.OUT_ACCURACY, null, t);
        }
        long keepFrom = (accuracySounds.isEmpty() ? now : accuracySounds.peekFirst()) - MATCH;
        while (!defenceNotices.isEmpty() && defenceNotices.peekFirst() < keepFrom) defenceNotices.pollFirst();
    }

    private String cleaned(String name) {
        return isPlayer.test(name) ? name : Names.clean(name);
    }

    private void count(Proc p, @Nullable String name, long now) {
        String who = name;
        if (who == null) {
            if (p.theirs() || p.name().startsWith("MY_")) who = now - lastInAt <= ATTRIB ? lastIn : null;
            else who = now - lastOutAt <= ATTRIB ? lastOut : null;
        }
        Ctx c = ctxFor(who, now);
        String kind = p.mine() && now - lastOutAt <= ATTRIB ? lastOutKind : null;
        c.tally.proc(now, p, who, kind);
        c.dirty = true;
        resetLive(now);
        live.proc(now, p, who, kind);
        if (p == Proc.IN_PURIFY) purifyUntil = now + WINDOW;
        if (p.mine() && p.ailment()) attach(p, now);
    }

    private void attach(Proc p, long now) {
        String t = lastOut;
        if (t != null && now - lastOutAt <= 2000) until.put(t + "|" + p.key(), now + WINDOW);
        else pendingAilments.add(new Object[] {p, now});
    }

    // ------------------------------------------------------------------ potions

    /** Health a potion gave back. */
    public void heal(long now, long amount) {
        heal(now, HealSources.POTION, amount);
    }

    /** Health received from {@code source} ({@link HealSources}: regeneration, life steal, an ally's ability, a potion). */
    public void heal(long now, String source, long amount) {
        Ctx c = ctxFor(null, now);
        c.tally.heal(now, source, amount);
        c.dirty = true;
        resetLive(now);
        live.heal(now, source, amount);
    }
}
