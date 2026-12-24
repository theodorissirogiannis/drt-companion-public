package com.drtheory.companion.platform.session;

import com.drtheory.companion.platform.hudtext.parse.DrPanels;

/** DR's party frames / objectives panel as the last boss-bar parse read it; the HUD's tick publishes it. */
public final class PartyStatus {

    private static DrPanels.Panel panel;

    private PartyStatus() {}

    /** Stores the panel the last tick read (null when DR shows none). */
    public static void publish(DrPanels.Panel panel) {
        PartyStatus.panel = panel;
    }

    /** The last parsed panel, or null. */
    public static DrPanels.Panel panel() {
        return panel;
    }

    /** On disconnect: forgets the panel. */
    public static void reset() {
        panel = null;
    }
}
