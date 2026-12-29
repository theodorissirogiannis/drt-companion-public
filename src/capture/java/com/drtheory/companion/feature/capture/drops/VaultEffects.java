package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.core.domain.RunCounters.BeaconBuffs;
import com.drtheory.companion.core.domain.RunCounters.BeaconsCounts;
import com.drtheory.companion.core.domain.RunCounters.Misc;
import com.drtheory.companion.core.domain.RunCounters.Vaults;
import com.drtheory.companion.core.domain.RunCounters.VaultsBySource;
import com.drtheory.companion.core.domain.VaultType;
import com.drtheory.companion.core.domain.event.VaultEvent;
import com.drtheory.companion.core.domain.event.VaultEvent.BeaconBuff;
import com.drtheory.companion.core.domain.event.VaultEvent.KeyChestUnlocked;
import com.drtheory.companion.core.domain.event.VaultEvent.VaultUnlocked;
import com.drtheory.companion.feature.capture.ChatRow;
import com.drtheory.companion.feature.capture.ChestTracker;
import com.drtheory.companion.feature.capture.RunTracker;

/** Applies the vault events: the chest tracker, run counters and events.jsonl rows. */
final class VaultEffects {

    /** When the last "Your Key Find resulted in a vault key." arrived (links the proc to the vault it opens). */
    private static long lastKeyFindAt = 0;

    private VaultEffects() {}

    /** A Key Find proc: the key is used on pickup, so its vault line follows ~0.5 s later. */
    static void keyFindProc() {
        lastKeyFindAt = System.currentTimeMillis();
    }

    static void apply(VaultEvent event) {
        switch (event) {
            case VaultUnlocked e -> {
                ChestTracker.vaultUnlocked(e.x(), e.y(), e.z(), counterKey(e.type()));
                boolean keyFind = System.currentTimeMillis() - lastKeyFindAt < 3000L;
                RunTracker.count(VaultsBySource.CAT, keyFind ? "Key Find proc" : "Dropped key", 1);
                ChatRow.of("vault_unlocked")
                        .put("text", e.text())
                        .put("fromKeyFind", keyFind)
                        .write();
            }
            case BeaconBuff e -> {
                RunTracker.count(BeaconsCounts.CAT, BeaconsCounts.DESTROYED, 1);
                RunTracker.count(BeaconBuffs.CAT, e.buff(), 1);
                ChatRow.of("beacon_buff")
                        .put("buff", e.buff())
                        .put("duration", e.duration())
                        .write();
            }
            case KeyChestUnlocked e -> {
                RunTracker.count(Misc.CAT, Misc.KEY_CHESTS_UNLOCKED, 1);
                ChatRow.of("key_chest")
                        .put("x", e.x())
                        .put("y", e.y())
                        .put("z", e.z())
                        .write();
            }
        }
    }

    /** The name the vault type has in run counters and vault rows. */
    private static String counterKey(VaultType type) {
        return switch (type) {
            case FOOD -> Vaults.FOOD;
            case NORMAL -> Vaults.NORMAL;
            case ELITE -> Vaults.ELITE;
            case UNKNOWN -> "unknown";
        };
    }
}
