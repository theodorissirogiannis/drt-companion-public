package com.drtheory.companion.feature.combat;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The combat module's colour tokens ({@code drtcompanion:combat/<name>}): the DPS meter window's body and strips, and a token per data colour the meter lines carry. */
final class CombatTokens {

    private static final Id OWNER = Id.parse("drtcompanion:combat");

    /** The window's body. */
    static final ColourToken BODY = ColourToken.of(OWNER, "body", 0xB0101318, ThemeRole.BG);

    /** The dimmed hint line. */
    static final ColourToken MUTED = ColourToken.of(OWNER, "muted", 0xFF8A93A6, ThemeRole.TEXT_DIM);

    /** The PvP damage taken line. */
    static final ColourToken PVP_TAKEN = ColourToken.of(OWNER, "pvp_taken", 0xFFB62324, ThemeRole.DANGER);

    /** The window's title strip. */
    static final ColourToken TITLE = ColourToken.of(OWNER, "title", 0xE0181C24, ThemeRole.PANE);

    /** The estimates header row under the meter lines. */
    static final ColourToken EXTRA_HEADER = ColourToken.of(OWNER, "extra_header", 0x60181C24, ThemeRole.PANE);

    private static final Map<Integer, ColourToken> DATA = new ConcurrentHashMap<>();

    /** The token of a data colour (a meter line's, a combat row's): one per distinct ARGB value. */
    static ColourToken data(int argb) {
        return DATA.computeIfAbsent(argb, v -> ColourToken.fixed(OWNER, "data_" + Integer.toHexString(v), v));
    }

    private CombatTokens() {}
}
