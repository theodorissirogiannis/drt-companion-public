package com.drtheory.companion.feature.map.obs.live;

import com.drtheory.companion.feature.map.obs.live.api.LiveMob;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keeps a mob on the map through a scan in which its nameplate could not be read (a text display being replaced, a health
 * bar swapped in for the name, a passenger not synced yet). Without it such a mob is missing from one 200 ms snapshot and its
 * icon blinks. A mob that was read before and whose entity is still alive and tracked in the scan stays for up to
 * {@value #HOLD_MS} ms; a mob whose entity is gone drops at once. Pure (no Minecraft types).
 */
public final class MobMemory {

    public static final long HOLD_MS = 1000L;

    private record Seen(LiveMob mob, long at) {}

    private final Map<String, Seen> seen = new HashMap<>();

    /**
     * @param now        the scan time
     * @param read       the mobs read in this scan
     * @param unreadLive the UUIDs of living entities that were scanned but gave no mob (not read, or not a mob at all)
     * @return {@code read} plus the remembered mobs among {@code unreadLive} that are fresh enough
     */
    public List<LiveMob> apply(long now, List<LiveMob> read, Set<String> unreadLive) {
        List<LiveMob> out = new ArrayList<>(read);
        for (LiveMob m : read) seen.put(m.uuid(), new Seen(m, now));
        var it = seen.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            Seen s = e.getValue();
            if (s.at == now) continue;
            if (now - s.at > HOLD_MS || !unreadLive.contains(e.getKey())) {
                it.remove();
                continue;
            }
            out.add(s.mob);
        }
        return out;
    }

    public void clear() {
        seen.clear();
    }
}
