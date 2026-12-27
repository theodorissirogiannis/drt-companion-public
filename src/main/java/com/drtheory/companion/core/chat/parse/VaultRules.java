package com.drtheory.companion.core.chat.parse;

import com.drtheory.companion.core.chat.DrLine;
import com.drtheory.companion.core.domain.VaultType;
import com.drtheory.companion.core.domain.event.VaultEvent.BeaconBuff;
import com.drtheory.companion.core.domain.event.VaultEvent.KeyChestUnlocked;
import com.drtheory.companion.core.domain.event.VaultEvent.VaultUnlocked;
import com.drtheory.companion.core.text.Text;
import java.util.Optional;
import java.util.regex.Pattern;

/** Chat rules for key-opened vaults and chests, and beacons. */
public final class VaultRules {

    private VaultRules() {}

    static final Rule<DrLine> UNLOCKED = ChatRule.trimmedLine(
            "vaults.unlocked",
            Pattern.compile("^The key unlocks a nearby vault at (-?\\d+), (-?\\d+), (-?\\d+)!$"),
            (m, l) -> Optional.of(new VaultUnlocked(
                    Integer.parseInt(m.group(1)),
                    Integer.parseInt(m.group(2)),
                    Integer.parseInt(m.group(3)),
                    m.group(0),
                    VaultType.fromColourCode(Text.firstColour(l.raw())))));

    /** Breaking a beacon gives everyone nearby a short buff: "Beacon Buff: +18% vs. MONSTERS (2m)". */
    static final Rule<DrLine> BEACON = ChatRule.trimmed(
            "vaults.beacon",
            Pattern.compile("^Beacon Buff: (.+?) \\((\\d+[ms])\\)$"),
            m -> new BeaconBuff(m.group(1), m.group(2)));

    static final Rule<DrLine> KEY_CHEST = ChatRule.clean(
            "vaults.key-chest",
            Pattern.compile("^The key unlocks a nearby chest at (-?\\d+), (-?\\d+), (-?\\d+)!$"),
            m -> new KeyChestUnlocked(
                    Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))));
}
