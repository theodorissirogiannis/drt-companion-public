package com.drtheory.companion.feature.hud.objectives.api;

import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.feature.hud.objectives.MiniQuests;
import net.minecraft.client.Minecraft;

/** The mini quest cards as the rest of the HUD module sees them. */
public final class Quests {

    private Quests() {}

    /** The cards as a contribution of the bottom-right corner. */
    public static UiContribution contribution() {
        return MiniQuests.contribution();
    }

    /** Forgets the quests of the previous world. */
    public static void reset() {
        MiniQuests.reset();
    }

    /** Reads the quests from the player's parchments. */
    public static void tick(Minecraft mc) {
        MiniQuests.tick(mc);
    }

    /** Whether the cards hang under the objectives instead of the bottom-right corner. */
    public static boolean underObjectives() {
        return MiniQuests.underObjectives();
    }

    /** Whether the cards are hidden in the player's current dimension. */
    public static boolean hiddenHere(Minecraft mc) {
        return MiniQuests.hiddenHere(mc);
    }

    /** The parchments as one objective window for the objectives' column. */
    public static ObjectiveBars.Bar window(int maxRows) {
        return MiniQuests.window(maxRows);
    }

    /** The heights of the cards, one per row. */
    public static int[] rowHeights() {
        return MiniQuests.rowHeights();
    }
}
