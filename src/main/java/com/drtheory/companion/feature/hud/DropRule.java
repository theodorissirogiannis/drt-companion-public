package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.domain.ItemKind;
import java.util.List;

/**
 * Which inventory slots the drop counter counts: weapons, armour and crossbows, and ability artifacts, except hotbar
 * slot 1 (the weapon in hand) and the equipped ability artifact (the first artifact on the hotbar, the one DR casts).
 */
public final class DropRule {

    private static final int HOTBAR = 9;

    /** For each slot (the {@code dr:type}s, null for an empty one), whether its item counts as a drop. */
    public static boolean[] counted(List<String> types) {
        boolean[] out = new boolean[types.size()];
        boolean equippedArtifactSeen = false;
        for (int i = 0; i < out.length; i++) {
            String type = types.get(i);
            if (ItemKind.isDropArtifact(type)) {
                boolean equipped = i < HOTBAR && !equippedArtifactSeen;
                if (i < HOTBAR) equippedArtifactSeen = true;
                out[i] = !equipped;
            } else {
                out[i] = i != 0 && ItemKind.isDropGear(type);
            }
        }
        return out;
    }

    private DropRule() {}
}
