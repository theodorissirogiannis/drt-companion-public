package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
        /** When the overlay last changed height (DR steps it in 1/16ths): the countdown is interpolated from there. */
        long levelAt;

        Cd(String name, long defaultMs) {
            this.name = name;
            this.defaultMs = defaultMs;
        }

        /** Learned (or default) length of the shrinking part, ms; 0 when unknown. */
        public long length() {
            return GameState.cooldowns().getInt(name, (int) defaultMs);
        }

        /** Remaining fraction: DR's overlay, drained smoothly between its 1/16 steps once the length is known. */
        public float remaining() {
            long l = length();
            return l > 0 && !active ? secondsLeft() * 1000F / l : overlay;
        }

        /**
         * Seconds left of the cooldown: overlay × learned length, counting down from the moment the overlay last stepped
         * (but never below the next step) — smooth instead of jumping every 1/16. -1 when the length is unknown.
         */
        public float secondsLeft() {
            long l = length();
            if (l <= 0) return -1F;
            float atStep = overlay * l / 1000F, floor = Math.max(0F, (overlay - 1F / 16F) * l / 1000F);
            if (active) return atStep;
            return Math.max(floor, atStep - (System.currentTimeMillis() - levelAt) / 1000F);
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
        active = false;
    }

    public static Cd get(String name) {
        // Defaults until a full cycle is seen (captured 2026-11-28): potion 60 s, dash 7 s, The Fast 37 s, artifact 4
        // s.
        return CD.computeIfAbsent(
                name,
                n -> new Cd(
                        n,
                        n.equals("potion_health")
                                ? 60000L
                                : n.equals("dash")
                                        ? 7000L
                                        : n.equals("ability") ? 37000L : n.equals("artifact") ? 4000L : 0L));
    }

    public static void update(List<DrHudText.Slot> slots, List<String> keys, boolean drHud) {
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
        long now = System.currentTimeMillis();
        Set<String> seen = new HashSet<>();
        for (DrHudText.Slot s : slots) {
            seen.add(s.name);
            Cd c = get(s.name);
            c.present = true;
            float ov = s.overlay();
            boolean cooling = s.cooling() && ov > 0;
            if (cooling && !c.cooling) {
                c.start = now;
                c.shrinkStart = ov < 0.999F ? now : 0;
            }
            if (cooling && c.shrinkStart == 0 && ov < 0.999F) {
                c.shrinkStart = now;
                // A full overlay held for more than ~1.5 s before shrinking was the active phase (the ability running).
            }
            c.active = cooling && s.name.equals("ability") && ov >= 0.999F && now - c.start > 1500L;
            if (!cooling && c.cooling) finish(c, now);
            if (s.name.equals("potion_health")) c.count = s.count.matches("\\d+") ? Integer.parseInt(s.count) : c.count;
            if (s.name.equals("potion_health") && c.count >= 0 && c.count >= potionMax())
                GameState.cooldowns().setInt("potionMax", c.count + 1);
            float nv = cooling ? ov : 0F;
            if (nv != c.overlay) c.levelAt = now;
            c.overlay = nv;
            c.cooling = cooling;
        }
        for (Cd c : CD.values()) {
            if (seen.contains(c.name)) continue;
            if (c.cooling) finish(c, now);
            c.present = false;
            c.cooling = false;
            c.active = false;
            c.overlay = 0;
            if (c.name.equals("potion_health")) c.count = -1;
        }
    }

    /** A stored key label, "" when none was ever stored (reading writes nothing back). */
    private static String stored(String key) {
        return GameState.cooldowns().getString(key, "");
    }

    private static void finish(Cd c, long now) {
        // The shrinking part's length: from its start (or the overlay's first frame) until it is gone.
        long from = c.shrinkStart > 0 ? c.shrinkStart : c.start;
        long d = now - from;
        // A shrink seen after a held-full phase is first noticed one height step (1/16) in.
        if (c.shrinkStart > c.start + 1500L) d = d * 16 / 15;
        if (from > 0 && d >= 1000L && d <= 600000L && c.overlay < 0.2F)
            GameState.cooldowns().setInt(c.name, (int) d);
        c.cooling = false;
        c.active = false;
        c.readyAt = now;
    }

    public static int potionMax() {
        return GameState.cooldowns().getInt("potionMax", 5);
    }

    private DrSlots() {}
}
