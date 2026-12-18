package com.drtheory.companion.feature.run;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.ProcPlace;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.hud.ProcTitle;
import com.drtheory.companion.feature.run.parse.ProcText;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.sound.ProcSounds;
import java.util.Optional;

/**
 * What a proc line does besides being counted: its sound, the Item Find title and, when the player chose so, the line in the
 * DRT chat section instead of the main chat ("main chat" is DR's own line, "hidden" drops it).
 */
public final class ProcFeedback {

    private ProcFeedback() {}

    /** Whether the main chat shows this incoming system line: false for a proc line the player moved to the DRT section or hid. */
    public static boolean mainChatShows(String clean) {
        Optional<ProcText.Proc> p = ProcText.read(Strip.strip(clean));
        return p.isEmpty() || place(p.get().kind()) == ProcPlace.MAIN;
    }

    /** Where DR's line of this kind goes now (the DRT section needs to be on; else it stays in the main chat). */
    static ProcPlace place(ProcKind kind) {
        ProcPlace p = Settings.procPlace(kind);
        return p == ProcPlace.DRT && !Settings.CHAT_SECTION_DRT.get() ? ProcPlace.MAIN : p;
    }

    /** A system line arrived (capture on or off): plays the proc's sound, arms the title and moves the line when asked. */
    public static void onChat(String clean) {
        Optional<ProcText.Proc> p = ProcText.read(clean);
        if (p.isEmpty()) return;
        ProcKind kind = p.get().kind();
        long now = System.currentTimeMillis();
        if (kind.hasSound() && Settings.procSound(kind).get()) ProcSounds.play(kind);
        if (kind == ProcKind.ITEM_FIND) {
            ItemFindLink.proc(now);
            ProcTitle.expect(now);
        }
        if (place(kind) == ProcPlace.DRT) Session.chat("§a" + clean.trim());
    }

    /** On disconnect. */
    public static void reset() {
        ItemFindLink.reset();
        ProcTitle.reset();
    }
}
