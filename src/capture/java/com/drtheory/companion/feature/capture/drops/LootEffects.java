package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.core.domain.event.ChatEvent;
import com.drtheory.companion.core.domain.event.DropEvent;
import com.drtheory.companion.core.domain.event.GemEvent;
import com.drtheory.companion.core.domain.event.ProfessionEvent;
import com.drtheory.companion.core.domain.event.SessionEvent;
import com.drtheory.companion.core.domain.event.VaultEvent;
import com.drtheory.companion.platform.input.ChatLine;

/** Hands a chat event to the effects of its domain: gems, vault, professions, drops, session. */
public final class LootEffects {

    public static void apply(ChatEvent event, ChatLine line) {
        switch (event) {
            case GemEvent e -> GemEffects.apply(e);
            case VaultEvent e -> VaultEffects.apply(e);
            case ProfessionEvent e -> ProfessionEffects.apply(e);
            case DropEvent e -> DropEffects.apply(e, line);
            case SessionEvent e -> SessionEffects.apply(e, line);
        }
    }

    /** Test hook: forgets the profession state. */
    public static void resetForTest() {
        ProfessionEffects.resetForTest();
    }

    private LootEffects() {}
}
