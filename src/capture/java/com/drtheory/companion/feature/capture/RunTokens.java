package com.drtheory.companion.feature.capture;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.ui.CoreTokens;

/** The run module's colour tokens ({@code drtcompanion:capture/<name>}): the stats panel's backgrounds and bright text. */
final class RunTokens {

    private static final Id OWNER = Id.parse("drtcompanion:capture");

    /** The panel's body. */
    static final ColourToken BG = ColourToken.of(OWNER, "bg", 0xC20D1017, ThemeRole.BG);

    /** The panel's header strip. */
    static final ColourToken BG_HEADER = ColourToken.of(OWNER, "bg_header", 0xD8141923, ThemeRole.PANE);

    /** The accent while capture is idle. */
    static final ColourToken IDLE = ColourToken.of(OWNER, "idle", 0xFF6B7280, ThemeRole.TEXT_FAINT);

    /** Labels at a small HUD scale. */
    static final ColourToken LABEL_BOOST = ColourToken.of(OWNER, "label_boost", 0xFFC9D0DF, ThemeRole.TEXT);

    /** Section titles at a small HUD scale. */
    static final ColourToken MUTED_BOOST = ColourToken.of(OWNER, "muted_boost", 0xFFA3ACC0, ThemeRole.TEXT_DIM);

    private static final ColourToken PILL_IDLE = ColourToken.of(OWNER, "pill_idle", 0x336B7280, ThemeRole.TEXT_FAINT);
    private static final ColourToken PILL_RUN = ColourToken.of(OWNER, "pill_run", 0x3338BDF8, ThemeRole.ACCENT);
    private static final ColourToken PILL_REC = ColourToken.of(OWNER, "pill_rec", 0x334ADE80, ThemeRole.ON);

    /** The pill behind the status text: the accent at 20 % opacity. */
    static ColourToken pill(ColourToken accent) {
        return accent == IDLE ? PILL_IDLE : accent == CoreTokens.ACCENT ? PILL_RUN : PILL_REC;
    }

    private RunTokens() {}
}
