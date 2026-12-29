package com.drtheory.companion.feature.map.vaultkeys;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the stream of kills and chat lines into keys. The line {@code The key unlocks a nearby vault at x, y, z!} names the vault; the mob
 * that dropped the key is the <b>latest credited kill before the line, within {@value #WINDOW_MS} ms</b> (in the samples the line came
 * 0.1 to 3 s after the kill) and within {@value #MAX_DIST} blocks of the vault. The line {@code Your Key Find resulted in a vault key.}
 * arrives about 0.5 s before the unlock line of that key: the next unlock within {@value #KEY_FIND_MS} ms of it is a Key Find key (each
 * proc pairs once). The same vault named twice within {@value #DEDUPE_MS} ms is one message. One session per stream, fed in time order,
 * used live and by the replay of old logs. Pure.
 */
public final class VaultKeyAttribution {

    public static final long WINDOW_MS = 3000, KEY_FIND_MS = 3000, DEDUPE_MS = 3000, KEEP_MS = 10_000;
    public static final double MAX_DIST = 128;

    private final List<VaultKeyRows.Kill> recent = new ArrayList<>();
    private long keyFindAt = -1;
    private int lastVx, lastVy, lastVz;
    private long lastKeyAt = -1;

    /** A credited kill (call in time order). */
    public void onKill(VaultKeyRows.Kill k) {
        recent.add(k);
        recent.removeIf(o -> o.t() < k.t() - KEEP_MS);
    }

    public void onKeyFind(long t) {
        keyFindAt = t;
    }

    /** The key of an unlock line, or null when it repeats the previous one. */
    public VaultKeyRows.Key onUnlock(long t, int vx, int vy, int vz) {
        if (lastKeyAt >= 0
                && t - lastKeyAt >= 0
                && t - lastKeyAt < DEDUPE_MS
                && vx == lastVx
                && vy == lastVy
                && vz == lastVz) return null;
        lastKeyAt = t;
        lastVx = vx;
        lastVy = vy;
        lastVz = vz;
        boolean kf = keyFindAt >= 0 && t - keyFindAt >= 0 && t - keyFindAt <= KEY_FIND_MS;
        if (kf) keyFindAt = -1; // one proc, one key
        VaultKeyRows.Kill d = attribute(t, vx, vy, vz);
        if (d == null) return new VaultKeyRows.Key(t, vx, vy, vz, null, null, 0, 0, 0, null, -1, kf);
        return new VaultKeyRows.Key(t, vx, vy, vz, d.uuid(), d.name(), d.sx(), d.sy(), d.sz(), d.src(), t - d.t(), kf);
    }

    /** The latest kill within the window and {@link #MAX_DIST} of the vault, or null. */
    VaultKeyRows.Kill attribute(long t, int vx, int vy, int vz) {
        VaultKeyRows.Kill best = null;
        for (VaultKeyRows.Kill k : recent) {
            long dt = t - k.t();
            if (dt < 0 || dt > WINDOW_MS) continue;
            if (VaultKeyStats.dist(k.sx(), k.sy(), k.sz(), vx, vy, vz) > MAX_DIST) continue;
            if (best == null || k.t() >= best.t()) best = k;
        }
        return best;
    }
}
