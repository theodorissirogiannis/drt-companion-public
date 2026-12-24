package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.core.domain.RunCounters.Pvp;
import com.drtheory.companion.core.domain.RunCounters.PvpKills;
import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.feature.capture.ConquestResult;
import com.drtheory.companion.feature.capture.model.RunRows;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The lines the run browser shows for a conquest run: the final standings (rank, guild, points, your guild marked with a star) with every
 * player's points, then your own kills and deaths from the run's PvP counters. The run records only the last guild board, not the points
 * minute by minute, and only your own kills (not other players'), so those are not shown. Pure.
 */
public final class ConquestRunView {

    private ConquestRunView() {}

    /** The view of a run summary row; empty for a run that is not a conquest. */
    public static List<String> lines(JsonObject run) {
        List<Conquest.Entry> board = ConquestResult.board(run);
        String name = ConquestResult.field(run, "name");
        List<String> out = new ArrayList<>();
        if (name == null && board.isEmpty()) return out;
        out.add("§6Conquest" + (name == null ? "" : " " + name) + " §8· "
                + (ConquestResult.isFinal(run) ? "§7final standings" : "§7last board seen"));
        String mine = ConquestResult.field(run, "guild");
        for (Conquest.Entry e : board) {
            boolean me = mine != null && mine.equalsIgnoreCase(e.guild());
            out.add("   " + (me ? "§a★ " : "§f") + e.rank() + ". " + e.guild() + " §e" + fmt(e.points()));
            for (Conquest.Player p : e.players()) out.add("      §7" + p.name() + " §f" + fmt(p.points()) + "§7 pts");
        }
        long kills = RunRows.c(run, Pvp.CAT, Pvp.KILLS), deaths = RunRows.c(run, Pvp.CAT, Pvp.DEATHS);
        if (kills + deaths > 0) {
            out.add("§7Your PvP §8· §7kills §f" + kills + " §8· §7deaths §f" + deaths);
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Long> v : RunRows.nonZero(run, PvpKills.CAT))
                sb.append(sb.length() == 0 ? "" : "§8, §f")
                        .append(v.getKey())
                        .append(" §7x")
                        .append(v.getValue())
                        .append("§f");
            if (sb.length() > 0) out.add("   §7Killed §f" + sb);
        }
        return out;
    }

    private static String fmt(long v) {
        return String.format(Locale.ROOT, "%,d", v);
    }
}
