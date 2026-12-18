package com.drtheory.companion.core.domain.event;

import com.drtheory.companion.core.domain.VaultType;

/** Key-opened vaults and chests, and beacons. */
public sealed interface VaultEvent extends ChatEvent {

    /** "The key unlocks a nearby vault at x, y, z!" */
    record VaultUnlocked(int x, int y, int z, String text, VaultType type) implements VaultEvent {}

    /** "The key unlocks a nearby chest at x, y, z!" */
    record KeyChestUnlocked(int x, int y, int z) implements VaultEvent {}

    /** "Beacon Buff: +18% vs. MONSTERS (2m)". */
    record BeaconBuff(String buff, String duration) implements VaultEvent {}
}
