package com.drtheory.companion.core.combat;

import com.drtheory.companion.core.domain.KillCredit;
import com.drtheory.companion.core.text.Strip;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The decisions of the kill watch's per-tick scan, apart from Minecraft: the tick's entities come in as {@link Ent}
 * records, what the watch has to do comes out as {@link Action}s in the order the old inline code did it (log a death, count
 * an XP popup, record a player death). The memory of the scan (hit targets, our arrows, last health-bar-free names, which deaths
 * and popups were handled) is {@link State}.
 *
 * Attribution: a death is yours when you hit the mob within the kill window, by melee ({@link State#hit}) or by a crossbow shot:
 * the mob's hurt timer rose this tick while one of your arrows was within 3 blocks of it in the last 3 ticks. A death you did
 * not hit is still reported when it is within {@link KillCredit#SOLO_RANGE} of you, so the one range decides both what is logged
 * and what {@link KillCredit#soloInferred} may credit.
 */
public final class KillScan {

    /** Mobs this close are followed (names, crossbow hits, deaths). */
    private static final double SCAN_RANGE = 64;

    /** An "N XP" popup this close is yours. */
    private static final double POPUP_RANGE = 24;

    private static final Pattern XP_POPUP = Pattern.compile("^\\+?([\\d,]+) XP$");

    private KillScan() {}

    /** What kind of entity this is for the scan. */
    public enum Kind {
        ARROW,
        /** A living entity that is neither you, another player nor an armor stand (hologram). */
        MOB,
        ARMOR_STAND,
        OTHER
    }

    /**
     * One entity of the tick. Fields of other kinds are zero.
     *
     * @param ref         the entity itself (compared by identity, handed back in {@link Death})
     * @param ownArrow    an arrow whose owner is you
     * @param eyeDistSq   an arrow's squared distance to your eyes
     * @param distSq      squared distance to you
     * @param dying       health at most 0 or a death animation running
     * @param name        the §-coded custom name, only called for named mobs and armor stands that are close enough to matter
     */
    public record Ent(
            Object ref,
            int id,
            Kind kind,
            double x,
            double y,
            double z,
            double bbHeight,
            boolean ownArrow,
            double eyeDistSq,
            double distSq,
            int hurtTime,
            boolean dying,
            boolean named,
            int tickCount,
            Supplier<String> name) {}

    /** A mob you hit. */
    public static final class Target {
        public final Object ref;
        public final long firstHit;
        public long lastHit;
        public int hits;
        public String via;

        Target(Object ref, long t, String via) {
            this.ref = ref;
            this.firstHit = t;
            this.lastHit = t;
            this.via = via;
        }
    }

    /** What the scan remembers between ticks. */
    public static final class State {
        final Map<Integer, Target> targets = new HashMap<>();
        final Set<Integer> logged = new HashSet<>();
        /** entityId -> last real (non health-bar) display name. */
        public final Map<Integer, String> names = new HashMap<>();
        /** our arrows: entityId -> {x, y, z, tick} */
        final Map<Integer, double[]> arrows = new HashMap<>();
        /** every arrow seen: entityId -> owned-by-us decision made when first seen */
        final Map<Integer, Boolean> arrowOwner = new HashMap<>();
        /** entityId -> hurtTime last tick, for rising-edge hurt detection */
        final Map<Integer, Integer> prevHurt = new HashMap<>();

        final Set<Integer> xpSeen = new HashSet<>();
        long tick = 0;
        boolean playerWasDead = false;

        /** No world: everything per entity is forgotten (popups already seen are kept, as are the tick and the death flag). */
        public void clearWorld() {
            targets.clear();
            logged.clear();
            names.clear();
            arrows.clear();
            arrowOwner.clear();
            prevHurt.clear();
        }

        /** You hit {@code ref} (melee, or a crossbow shot the scan matched). */
        public void hit(Object ref, int id, String via, long now) {
            Target tg = targets.get(id);
            if (tg == null || tg.ref != ref) targets.put(id, tg = new Target(ref, now, via));
            tg.lastHit = now;
            tg.hits++;
            if (!tg.via.equals(via)) tg.via = "mixed";
        }

        /** The mob you hit most recently, if within {@code withinMs}, else null. */
        public Object lastHitTarget(long withinMs, long now) {
            Target best = null;
            for (Target tg : targets.values())
                if (now - tg.lastHit <= withinMs && (best == null || tg.lastHit > best.lastHit)) best = tg;
            return best == null ? null : best.ref;
        }

        /** Whether you hit this entity within the last {@code withinMs}. */
        public boolean hitWithin(Object ref, int id, long withinMs, long now) {
            Target tg = ref == null ? null : targets.get(id);
            return tg != null && tg.ref == ref && now - tg.lastHit <= withinMs;
        }
    }

    /** One thing the tracker has to do. */
    public sealed interface Action {}

    /** A death to log: {@code target} is the hit record when the kill is yours, else null. */
    public record Death(Object ref, Target target, String outcome) implements Action {}

    /** An "N XP" popup hologram near you: the XP shown. */
    public record XpPopup(long xp) implements Action {}

    /** Another hologram text near you, for discovery (zone popups, countdowns). */
    public record OtherPopup(String text, String raw) implements Action {}

    /** You died (health 0 or removed), once per death. */
    public record PlayerDied() implements Action {}

    /**
     * One tick of the scan.
     *
     * @param windowMs   how long after a hit a death still counts as yours
     * @param playerDead you are dead now
     * @param isRemoved  whether an entity handed back in a {@link Target} has been removed from the world
     */
    public static List<Action> step(
            State st, List<Ent> ents, long now, long windowMs, boolean playerDead, Predicate<Object> isRemoved) {
        st.tick++;
        List<Action> out = new ArrayList<>();
        arrows(st, ents);
        mobs(st, ents, now, windowMs, out);
        vanished(st, now, windowMs, isRemoved, out);
        if (st.logged.size() > 5000) st.logged.clear();
        if (st.prevHurt.size() > 5000) st.prevHurt.clear();
        if (st.names.size() > 5000) st.names.clear();
        if (playerDead && !st.playerWasDead) out.add(new PlayerDied());
        st.playerWasDead = playerDead;
        popups(st, ents, out);
        return out;
    }

    /** Our arrows' latest positions. */
    private static void arrows(State st, List<Ent> ents) {
        for (Ent e : ents) {
            if (e.kind() != Kind.ARROW) continue;
            boolean mine = st.arrowOwner.computeIfAbsent(e.id(), id -> e.ownArrow() || e.eyeDistSq() <= 16.0);
            if (mine) st.arrows.put(e.id(), new double[] {e.x(), e.y(), e.z(), st.tick});
        }
        Iterator<double[]> ai = st.arrows.values().iterator();
        while (ai.hasNext()) if (st.tick - ai.next()[3] > 3) ai.remove();
        if (st.arrowOwner.size() > 2000) st.arrowOwner.clear();
    }

    /** Names, crossbow hits, deaths. */
    private static void mobs(State st, List<Ent> ents, long now, long windowMs, List<Action> out) {
        for (Ent e : ents) {
            if (e.kind() != Kind.MOB || e.distSq() > SCAN_RANGE * SCAN_RANGE) continue;
            if (e.named()) {
                String n = e.name().get();
                if (n.indexOf('▌') < 0) st.names.put(e.id(), n); // '▌' = health bar
            }
            Integer prevHurt = st.prevHurt.put(e.id(), e.hurtTime());
            if (e.hurtTime() > (prevHurt == null ? 0 : prevHurt) && arrowNear(st, e))
                st.hit(e.ref(), e.id(), "crossbow", now);
            if (e.dying() && !st.logged.contains(e.id())) died(st, e, now, windowMs, out);
        }
    }

    private static void died(State st, Ent e, long now, long windowMs, List<Action> out) {
        Target tg = st.targets.remove(e.id());
        boolean attributed = tg != null && now - tg.lastHit <= windowMs;
        if ((attributed || e.distSq() <= KillCredit.SOLO_RANGE * KillCredit.SOLO_RANGE) && st.logged.add(e.id()))
            out.add(new Death(e.ref(), attributed ? tg : null, "died"));
    }

    /** Targets that vanished (despawn / death without a status packet) or went stale. */
    private static void vanished(State st, long now, long windowMs, Predicate<Object> isRemoved, List<Action> out) {
        Iterator<Map.Entry<Integer, Target>> it = st.targets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Target> e = it.next();
            Target tg = e.getValue();
            boolean fresh = now - tg.lastHit <= windowMs;
            if (isRemoved.test(tg.ref)) {
                if (fresh && st.logged.add(e.getKey())) out.add(new Death(tg.ref, tg, "removed"));
                it.remove();
            } else if (!fresh) {
                it.remove();
            }
        }
    }

    private static boolean arrowNear(State st, Ent e) {
        double cy = e.y() + e.bbHeight() / 2.0;
        for (double[] a : st.arrows.values()) {
            double dx = a[0] - e.x(), dy = a[1] - cy, dz = a[2] - e.z();
            if (dx * dx + dy * dy + dz * dz <= 9.0) return true;
        }
        return false;
    }

    /** DR spawns an armor-stand hologram "N XP" (when Experience display is on) per kill. */
    private static void popups(State st, List<Ent> ents, List<Action> out) {
        for (Ent e : ents) {
            if (e.kind() != Kind.ARMOR_STAND
                    || !e.named()
                    || st.xpSeen.contains(e.id())
                    || e.distSq() > POPUP_RANGE * POPUP_RANGE) continue;
            String raw = e.name().get();
            String holo = Strip.strip(raw).trim();
            Matcher m = XP_POPUP.matcher(holo);
            if (m.matches()) {
                st.xpSeen.add(e.id());
                out.add(new XpPopup(Long.parseLong(m.group(1).replace(",", ""))));
            } else if (e.distSq() <= 10 * 10 && e.tickCount() < 60) {
                st.xpSeen.add(e.id());
                out.add(new OtherPopup(holo, raw));
            }
        }
        if (st.xpSeen.size() > 5000) st.xpSeen.clear();
    }
}
