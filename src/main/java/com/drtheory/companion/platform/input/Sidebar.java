package com.drtheory.companion.platform.input;

import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * The sidebar scoreboard as the server shows it: the objective's title and one entry per visible line, as legacy
 * {@code §}-coded text (team prefix and suffix applied) with its score. Read per poll, not pushed by a packet.
 *
 * @param title the objective's display name
 * @param entries the visible lines, in the scoreboard's order
 */
public record Sidebar(String title, List<Entry> entries) {

    /**
     * One line.
     *
     * @param text the line with its team prefix and suffix
     * @param score the line's score
     */
    public record Entry(String text, int score) {}

    /** The sidebar of {@code mc}'s level, or null when no objective is shown in that slot. */
    public static Sidebar take(Minecraft mc) {
        Scoreboard sb = mc.level.getScoreboard();
        Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (obj == null) return null;
        List<Entry> lines = new ArrayList<>();
        for (PlayerScoreEntry e : sb.listPlayerScores(obj)) {
            if (e.isHidden()) continue;
            PlayerTeam team = sb.getPlayersTeam(e.owner());
            lines.add(new Entry(Legacy.of(PlayerTeam.formatNameForTeam(team, e.ownerName())), e.value()));
        }
        return new Sidebar(Legacy.of(obj.getDisplayName()), lines);
    }
}
