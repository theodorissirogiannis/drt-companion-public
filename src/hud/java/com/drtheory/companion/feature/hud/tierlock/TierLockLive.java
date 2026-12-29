package com.drtheory.companion.feature.hud.tierlock;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import com.drtheory.companion.platform.hudtext.parse.TierLockRules;
import com.drtheory.companion.platform.session.PlayerState;
import java.io.File;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The tier lock of the character who is playing: fed by the chat lines ({@link TierLockRules}), kept per character in
 * {@code tierlock.json} ({@link TierLockStore}, written when something changed) and drawn as the Tierlock entry of the objectives. The
 * mod never sends {@code /tierlock}: the entry asks the player to, and fills in when the output arrives.
 */
public final class TierLockLive {

    private static TierLock state = new TierLock();
    private static String character = "";
    private static Map<String, TierLock.Snapshot> all;

    /** On disconnect: the next join picks its character again. */
    public static void reset() {
        state = new TierLock();
        character = "";
        all = null;
    }

    /** The highest tier the character has unlocked, 0 when none is known yet. */
    static int topTier() {
        int top = 0;
        for (int t : state.unlockedTiers()) top = Math.max(top, t);
        return top;
    }

    /** Client tick: when the player's character changes, switches to its stored state. */
    public static void tick(UUID id) {
        String key = PlayerState.characterKey(id);
        if (key.equals(character)) return;
        File dir = DataDirs.of(DataLayout.HUD);
        if (all == null) all = dir == null ? new TreeMap<>() : new TreeMap<>(TierLockStore.read(dir));
        character = key;
        TierLock.Snapshot s = all.get(key);
        state = s == null ? new TierLock() : new TierLock(s);
    }

    /** One chat line (colour codes removed). */
    public static void onChat(String clean) {
        if (character.isEmpty()) return;
        boolean changed = false;
        long now = System.currentTimeMillis();
        for (TierLockRules.Reading r : TierLockRules.parse(clean)) changed |= state.apply(r, now);
        if (changed) save();
    }

    /** The level in DR's tab list (0 when unknown): tells which tiers the character may use when the level-up line was never seen. */
    public static void onLevel(int level) {
        if (character.isEmpty()) return;
        if (state.observeLevel(level)) save();
    }

    private static void save() {
        File dir = DataDirs.of(DataLayout.HUD);
        if (dir == null || all == null) return;
        all.put(character, state.snapshot());
        TierLockStore.write(dir, all);
    }

    /** The Tierlock entry of the objectives, or null when it is hidden (every tier open). */
    public static DrPanels.Objective bar(long now) {
        return character.isEmpty() ? null : state.bar(now);
    }

    private TierLockLive() {}
}
