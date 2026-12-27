package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.combat.AbilityState;
import com.drtheory.companion.core.combat.CooldownJumps;
import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.skills.ClassAbilities;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.session.CastArtifact;
import com.drtheory.companion.platform.session.SharedAbilities;
import com.drtheory.companion.platform.session.SharedCooldownJumps;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Timers for DR's status-row slots (2026-11; DR no longer prints "Dash [6s]" / "[3/5] Potions: [50s]"), read from the
 * overlay DR draws over each icon (captured 2026-11-28):
 *  - "ability": the class ability's item sprite in a slot frame. While it runs (The Fast: 8 s) the overlay is full and
 *    stays full; then it shrinks to nothing over the cooldown (~37 s). Its key label ("F") is shown only while ready.
 *  - "dash": the dash / double jump icon; overlay full → 0 over ~7 s; key label "J" only while ready.
 *  - "artifact": the ability artifact's sprite (after the dash icon), its own overlay (~4 s).
 *  - "potion_health": drawn only while a potion charge recharges, overlay full → 0 over ~60 s, the charges left after it.
 * Remaining = the overlay's height / 16 (DR's own value). Seconds left = that × the slot's full length, learned from
 * the overlay's first full frame until it is gone (state/cooldowns.json, ms; defaults until then).
 * DR draws one framed item sprite for whatever is equipped there: the class ability or an ability artifact. A framed
 * slot's length and name are therefore kept per sprite ({@code ability@<sprite>}, {@code name@<sprite>}), never shared:
 * an artifact's 4 s must not become the class ability's length, nor the other way round. A sprite with no learned
 * length shows DR's percentage until one cycle (or a chat line "X is on cooldown for another 41s") teaches it.
 */
public final class DrSlots {

    public static final class Cd {
        public final String name;
        final long defaultMs;
        public boolean present, cooling, active;
        /** When the current overlay appeared / when it started shrinking (end of the active phase) / when it went. */
        public long start, shrinkStart, readyAt;

        public float overlay;
        public int count = -1;
        /** The framed item's sprite id ("" for DR's own glyphs: dash, double jump, potion). */
        public String sprite = "";
        /** When the overlay last changed height (DR steps it in 1/16ths): the countdown is interpolated from there. */
        long levelAt;
        /** What started this cycle ("Divine Protection", "Smite"), or null when not known. */
        public @Nullable String cycle;
        /** Whether this cycle was seen from DR's first, full overlay frame. */
        boolean fromFull;
        /** When the countdown expects the slot to be ready: kept smooth and pulled inside DR's 1/16 step whenever it leaves it. */
        long endAt;
        /** Whether something (Chill's dip, an overlay step up, a Death Rites step) made this cycle's overlay unreliable: nothing is learned from it. */
        boolean disturbed;
        /** When the slot's overlay went missing during this cycle, 0 while it is drawn. */
        long missingAt;
        /** When the last overlay step of the class ability implied the slot to be ready (0 = none yet). */
        long lastEnd;

        Cd(String name, long defaultMs) {
            this.name = name;
            this.defaultMs = defaultMs;
        }

        /**
         * Learned (or default) length of the shrinking part, ms; 0 when unknown. A framed sprite has no default; a named cycle
         * without a learned length of its own uses the slot's.
         */
        public long length() {
            if (!sprite.isEmpty()) return GameState.cooldowns().getInt(lengthKey(), 0);
            ClassAbilities.Ability named = name.equals("ability") && cycle != null ? ClassAbilities.of(cycle) : null;
            if (named != null) return GameState.cooldowns().getInt(lengthKey(), (int) named.cooldownMs());
            int shared = GameState.cooldowns().getInt(name, (int) defaultMs);
            return cycle == null ? shared : GameState.cooldowns().getInt(lengthKey(), shared);
        }

        /** Where the length is kept: {@code <name>@<sprite>} for a framed item, {@code <name>@<cycle>} for a named cycle, else the name. */
        String lengthKey() {
            if (!sprite.isEmpty()) return name + "@" + sprite;
            return cycle == null ? name : name + "@" + cycle;
        }

        /** The name chat taught for this slot's sprite ("Divine Protection", "Smite"), or null. */
        public String learnedName() {
            if (sprite.isEmpty()) return null;
            String n = GameState.cooldowns().getString("name@" + sprite, "");
            return n.isEmpty() ? null : n;
        }

        /** Remaining fraction: DR's overlay, drained smoothly between its 1/16 steps once the length is known. */
        public float remaining() {
            long l = length();
            return l > 0 && !active ? secondsLeft() * 1000F / l : overlay;
        }

        /**
         * Seconds left of the cooldown, -1 when the length is unknown. DR's overlay of k/16 means between (k-1)/16 and k/16 of the
         * length is left; the countdown runs on its own clock ({@link #endAt}, set at the cycle's start or by a "for another Ns"
         * line) and is pulled back inside that step only when it leaves it, so it neither stalls nor jumps at each step.
         */
        public float secondsLeft() {
            return secondsLeft(System.currentTimeMillis());
        }

        float secondsLeft(long now) {
            long l = length();
            if (l <= 0) return -1F;
            float hi = overlay * l, lo = Math.max(0F, (overlay - 1F / 16F) * l);
            if (active) return hi / 1000F;
            if (endAt <= 0) endAt = levelAt + (long) hi;
            float est = endAt - now;
            if (DrSlots.chilled(now)) return Math.max(0F, est) / 1000F;
            if (est > hi) {
                endAt = now + (long) hi;
                est = hi;
            } else if (est < lo) {
                endAt = now + (long) lo;
                est = lo;
            }
            return est / 1000F;
        }
    }

    private static final Map<String, Cd> CD = new HashMap<>();
    /** Key labels: the class ability's (first of the two) and the dash's — remembered, since a cooling key is hidden. */
    private static String abilityKey = "F", jumpKey = "J";
    /** The labels DR itself printed ("" until it did, in this session or an earlier one): the ready icons fall back to the vanilla binds without them. */
    private static String drAbilityKey = "", drJumpKey = "";
    /** Whether DR's slots are being read (the 2026-11 HUD is on screen). */
    private static boolean active;

    private static boolean keysLoaded;

    /** The class ability's key label. */
    public static String abilityKey() {
        return abilityKey;
    }

    /** The dash's key label. */
    public static String jumpKey() {
        return jumpKey;
    }

    /** The ability key label DR printed, or "" when it showed none yet. */
    public static String drAbilityKey() {
        return drAbilityKey;
    }

    /** The dash key label DR printed, or "" when it showed none yet. */
    public static String drJumpKey() {
        return drJumpKey;
    }

    /** Whether DR's slots are being read. */
    public static boolean active() {
        return active;
    }

    /** On disconnect: the slots read so far are forgotten (the learned lengths stay in the config). */
    public static void reset() {
        CD.clear();
        chillUntil = 0;
        active = false;
    }

    public static Cd get(String name) {
        // Defaults until a full cycle is seen: the game timers of ClassAbilities.
        return CD.computeIfAbsent(
                name,
                n -> new Cd(
                        n,
                        n.equals("potion_health")
                                ? ClassAbilities.POTION_COOLDOWN_MS
                                : n.equals("dash")
                                        ? ClassAbilities.DASH_COOLDOWN_MS
                                        : n.equals("ability")
                                                ? ClassAbilities.ABILITY_COOLDOWN_MS
                                                : n.equals("artifact") ? ClassAbilities.ARTIFACT_COOLDOWN_MS : 0L));
    }

    public static void update(List<DrHudText.Slot> slots, List<String> keys, boolean drHud) {
        update(slots, keys, drHud, System.currentTimeMillis());
    }

    static void update(List<DrHudText.Slot> slots, List<String> keys, boolean drHud, long now) {
        active = drHud && !slots.isEmpty();
        if (!drHud) return;
        if (!keysLoaded) {
            keysLoaded = true;
            drAbilityKey = stored("abilityKey");
            drJumpKey = stored("jumpKey");
            if (!drAbilityKey.isEmpty()) abilityKey = drAbilityKey;
            if (!drJumpKey.isEmpty()) jumpKey = drJumpKey;
        }
        if (keys.size() >= 2 && (!keys.get(0).equals(abilityKey) || !keys.get(1).equals(jumpKey))) {
            abilityKey = drAbilityKey = keys.get(0);
            jumpKey = drJumpKey = keys.get(1);
            GameState.cooldowns().setString("abilityKey", abilityKey);
            GameState.cooldowns().setString("jumpKey", jumpKey);
        }
        Set<String> seen = new HashSet<>();
        for (DrHudText.Slot s : slots) {
            seen.add(s.name);
            Cd c = get(s.name);
            c.present = true;
            c.missingAt = 0;
            if (!s.sprite.equals(c.sprite)) {
                // Another item in the frame (an artifact equipped, a class switched): its own cycle, nothing learned
                // from the last one.
                c.sprite = s.sprite;
                c.cooling = false;
                c.active = false;
                c.overlay = 0;
                c.readyAt = 0;
                c.cycle = null;
            }
            float ov = s.overlay();
            boolean cooling = s.cooling() && ov > 0;
            if (cooling && !c.cooling) {
                c.start = now;
                c.disturbed = false;
                c.lastEnd = 0;
                c.shrinkStart = ov < 0.999F ? now : 0;
                c.fromFull = ov >= 0.999F;
                c.cycle = starter(c.name, now);
                c.endAt = 0;
                if (c.fromFull) {
                    long l = c.length();
                    if (l > 0) c.endAt = now + l;
                }
            }
            if (cooling && c.shrinkStart == 0 && ov < 0.999F) {
                c.shrinkStart = now;
                // A full overlay held for more than ~1.5 s before shrinking was the active phase (the ability running).
            }
            c.active = cooling && s.name.equals("ability") && abilityRuns(c, ov, now);
            if (!cooling && c.cooling) finish(c, now);
            if (s.name.equals("potion_health")) c.count = s.count.matches("\\d+") ? Integer.parseInt(s.count) : c.count;
            if (s.name.equals("potion_health") && c.count >= 0 && c.count >= potionMax())
                GameState.cooldowns().setInt("potionMax", c.count + 1);
            float nv = cooling ? ov : 0F;
            if (s.name.equals("ability") && cooling && c.cooling && c.overlay > 0F) {
                // Chill makes DR draw the overlay lower while it lasts and it jumps back up after; a cycle's overlay
                // otherwise only goes down: both are held at the last good step.
                if (chilled(now)) {
                    c.disturbed = true;
                    nv = c.overlay;
                } else if (nv > c.overlay) {
                    c.disturbed = true;
                    nv = c.overlay;
                }
            }
            if (s.name.equals("ability") && nv != c.overlay) publishStep(c, nv, now);
            if (nv != c.overlay) c.levelAt = now;
            c.overlay = nv;
            c.cooling = cooling;
        }
        for (Cd c : CD.values()) {
            if (seen.contains(c.name)) continue;
            if (c.cooling) {
                // The slot vanishes for a moment on a realm entry or a screen: the cycle goes on, it is not ready.
                if (c.missingAt == 0) c.missingAt = now;
                if (now - c.missingAt < MISSING_MS) continue;
                finish(c, now);
            }
            c.present = false;
            c.cooling = false;
            c.active = false;
            c.overlay = 0;
            if (c.name.equals("potion_health")) c.count = -1;
        }
    }

    /**
     * Death's Grasp's overlay steps go to the shared {@link SharedCooldownJumps}, where the combat module finds the Death Rites
     * procs (a step that comes 2 s early after a kill); the other class abilities' are not published.
     */
    private static void publishStep(Cd c, float overlay, long now) {
        long l = c.length();
        if (l > 0 && overlay > 0F) {
            long end = now + Math.round(overlay * l);
            // A step that brings the end 0.7 s or more earlier than the last one did is a Death Rites proc.
            if (c.lastEnd > 0 && c.lastEnd - end >= CooldownJumps.MIN_EARLY_MS) c.disturbed = true;
            c.lastEnd = end;
        }
        String grasp = ClassAbilities.DEATHS_GRASP.name();
        if (grasp.equals(c.cycle) || grasp.equals(c.learnedName()))
            SharedCooldownJumps.get().step(now, Math.round(overlay * 16F), c.length());
    }

    /** A stored key label, "" when none was ever stored (reading writes nothing back). */
    private static String stored(String key) {
        return GameState.cooldowns().getString(key, "");
    }

    private static void finish(Cd c, long now) {
        // A cycle seen from its first frame that began shrinking on DR's schedule (its first 1/16 step) drained from
        // the start:
        // its length is the whole cycle (Death's Grasp, Divine Protection).
        long whole = now - c.start;
        long d;
        if (c.fromFull && c.shrinkStart > 0 && c.shrinkStart - c.start <= whole * 3 / 32 + 300L) d = whole;
        else {
            // The shrinking part's length: from its start (or the overlay's first frame) until it is gone.
            long from = c.shrinkStart > 0 ? c.shrinkStart : c.start;
            d = now - from;
            // A shrink seen after a held-full phase is first noticed one height step (1/16) in.
            if (c.shrinkStart > c.start + 1500L) d = d * 16 / 15;
        }
        if (c.start > 0 && !c.disturbed && d >= 1000L && d <= 600000L && c.overlay < 0.2F)
            GameState.cooldowns().setInt(c.lengthKey(), (int) d);
        c.cooling = false;
        c.active = false;
        c.readyAt = now;
        c.endAt = 0;
        c.missingAt = 0;
    }

    /** How long a vanished slot keeps its cycle. */
    private static final long MISSING_MS = 3000L;
    /** The Chill dip is held for this long after the effect was last seen: DR draws the overlay back up as it ends. */
    private static final long CHILL_GRACE_MS = 1500L;

    private static long chillUntil;

    /** Whether the player has the Chill effect (wind_charged): fed each frame by the HUD. */
    public static void chill(boolean on, long now) {
        if (on) chillUntil = now + CHILL_GRACE_MS;
    }

    static boolean chilled(long now) {
        return now < chillUntil;
    }

    /**
     * Whether the chat says the class ability is running at {@code now}: from "has activated" to "has worn off" (Death's Grasp:
     * to its explosion), as the shared {@link AbilityState} holds it.
     */
    public static boolean chatActive(long now) {
        return SharedAbilities.get().anyActive(now);
    }

    /**
     * Whether a chat line named the ability of this cycle (the last activation, within one cooldown): its active phase is then
     * the chat's, not the overlay's.
     */
    private static boolean chatKnows(long now) {
        AbilityState st = SharedAbilities.get();
        String last = st.lastActivated();
        if (last == null) return false;
        ClassAbilities.Ability a = ClassAbilities.of(last);
        long cooldown = a == null ? ClassAbilities.ABILITY_COOLDOWN_MS : a.cooldownMs();
        if (now - st.startedAt(last) >= cooldown) return false;
        return st.endedAt(last) < 0 || a == null || !a.wornOffLine();
    }

    /** The active phase: from the chat lines when one was seen, else a full overlay held for more than 1.5 s (The Fast). */
    private static boolean abilityRuns(Cd c, float ov, long now) {
        if (chatKnows(now)) return chatActive(now);
        return ov >= 0.999F && now - c.start > 1500L;
    }

    /** The class ability named by the last activation line, kept a moment for the overlay that follows it. */
    private static @Nullable String pendingAbility;

    private static long pendingAt;

    /** What starts a cycle of {@code slot} now: the class ability activated a moment ago, the artifact a quickcast put in the hand. */
    private static @Nullable String starter(String slot, long now) {
        if (slot.equals("ability")) return pendingAbility != null && now - pendingAt <= 3000L ? pendingAbility : null;
        if (slot.equals("artifact")) return CastArtifact.recent(now, 2000L);
        return null;
    }

    /** "&lt;you&gt; has activated X.": names the class ability's cycle that is starting (the line and DR's overlay come together). */
    public static void activated(String ability) {
        activated(ability, System.currentTimeMillis());
    }

    static void activated(String ability, long now) {
        pendingAbility = ability;
        pendingAt = now;
        Cd c = CD.get("ability");
        if (c != null && c.cooling && now - c.start <= 3000L && c.cycle == null) {
            c.cycle = ability;
            long l = c.length();
            if (c.fromFull && l > 0) c.endAt = c.start + l;
        }
    }

    /**
     * A chat line named the framed item: "&lt;me&gt; has activated The Fast." ({@code secs} -1) or "Smite is on cooldown for another
     * 3s.". The slot it belongs to is the framed one that is cooling (the newest), or for an activation the one present; its sprite
     * keeps the name, and a cooldown line also gives the length: seconds left / DR's overlay.
     */
    public static void named(String name, int secs) {
        Cd best = null;
        for (String n : new String[] {"ability", "artifact"}) {
            Cd c = CD.get(n);
            if (c == null || !c.present || c.sprite.isEmpty()) continue;
            if (secs >= 0 && !c.cooling) continue;
            if (best == null || c.start > best.start) best = c;
        }
        if (best == null) return;
        GameState.cooldowns().setString("name@" + best.sprite, name);
        if (secs > 0 && !best.active && !best.disturbed && best.overlay > 0.05F && best.overlay < 0.999F) {
            long l = Math.round(secs * 1000.0 / best.overlay);
            if (l >= 1000L && l <= 600000L) GameState.cooldowns().setInt(best.lengthKey(), (int) l);
        }
    }

    /**
     * "X is on cooldown for another 38s.": the cooling slot it is about gets the time left (DR rounds down, so half a second is
     * added) and, for a cycle seen from its start, the cycle's length. The class ability's cooldown is shared by the classes (a
     * switch keeps it), so any class ability's line is about the "ability" slot; an artifact's names the artifact slot, and names
     * its cycle when that was not known.
     */
    public static void cooldownLine(String name, boolean classAbility, int secs, long now) {
        Cd c = CD.get(classAbility ? "ability" : "artifact");
        if (c == null || !c.cooling || c.active || secs < 0) return;
        if (!classAbility) {
            if (c.cycle == null) c.cycle = name;
            else if (!same(c.cycle, name)) return;
        }
        c.endAt = now + secs * 1000L + 500L;
        long l = c.endAt - c.start;
        if (c.fromFull && !c.disturbed && c.sprite.isEmpty() && c.cycle != null && l >= 1000L && l <= 600000L)
            GameState.cooldowns().setInt(c.lengthKey(), (int) l);
    }

    /** Two ability names alike apart from apostrophes ("Deaths Grasp" in DR's cooldown line, "Death's Grasp" elsewhere). */
    static boolean same(String a, String b) {
        return a.replace("'", "").equalsIgnoreCase(b.replace("'", ""));
    }

    public static int potionMax() {
        return GameState.cooldowns().getInt("potionMax", 5);
    }

    private DrSlots() {}
}
