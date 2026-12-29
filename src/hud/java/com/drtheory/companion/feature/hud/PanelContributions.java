package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.feature.hud.nameplates.api.Nameplates;
import com.drtheory.companion.feature.hud.objectives.api.Quests;
import java.util.ArrayList;
import java.util.List;

/**
 * The world layer and panels as contributions (modular C3c4): the nameplate cards (one fixed full-frame canvas, its entities
 * projected by the host), the target frame, the quest cards, the elite frames, the party frames, the objectives, the mini quests
 * and the proc title. Each is anchored to a vanilla part or to the one before it; none computes a screen position.
 * <p>
 * The host draws a phase's contributions after the phase's legacy elements, ascending by {@code order}: the waypoints and
 * shop markers, then the nameplates (30) and the target (40); the quest cards (10) and elites (11), the party (80),
 * objectives (81), mini quests (110) and proc title (130), the mini map after them in the foreground phase.
 */
final class PanelContributions {

    static List<UiContribution> all() {
        List<UiContribution> out = new ArrayList<>();
        out.add(Nameplates.contribution());
        out.add(MobHealthHud.contribution());
        out.add(BossBarsHud.questCards());
        out.add(BossBarsHud.elites());
        out.addAll(PanelsHud.contributions());
        out.add(Quests.contribution());
        out.add(ProcTitle.contribution());
        return out;
    }

    private PanelContributions() {}
}
