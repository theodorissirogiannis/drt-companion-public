package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * The text of the map tooltips' counting lines, kept apart from the drawing so the wording is tested. No tooltip carries a "last seen"
 * line. Pure.
 */
public final class MapTooltipLines {

    /**
     * "Mobs present: N": the most mobs of the area alive at once ({@link SpawnArea#peakAlive}). Peak alive is the size of the pack the
     * spawner keeps up; the number of distinct mobs ever seen only grows with every respawn and says nothing about the pack.
     */
    public static String mobsPresent(SpawnArea a) {
        return "Mobs present: " + a.peakAlive();
    }

    /** "Mob types: Zombie, Cave spider": the entity types only, no counts; null when none are known. */
    public static String mobTypes(SpawnArea a) {
        if (a.types().isEmpty()) return null;
        StringJoiner j = new StringJoiner(", ");
        for (String t : a.types().keySet()) j.add(MapIconKeys.typeLabel(t));
        return "Mob types: " + j;
    }

    /** "Mined: N": the ores mined in a vein. */
    public static String mined(int n) {
        return "Mined: " + n;
    }

    /**
     * The drops of a named elite for its marker's tooltip, as "§" coded lines: "Drops" and one line per item (its name in its colour and its
     * rarity); with {@code stats} (Shift held) each item is followed by its base stats (grey) and bonus stats (red); without them the last line
     * says that Shift shows them. Empty when the elite has no known drops.
     */
    public static List<String> eliteDrops(List<WorldCatalog.EliteItem> items, boolean stats) {
        if (items.isEmpty()) return List.of();
        List<String> out = new ArrayList<>();
        out.add("§7§lDrops");
        for (WorldCatalog.EliteItem it : items) {
            out.add("  §" + it.colour() + it.name() + " §8" + it.rarity());
            if (!stats) continue;
            for (String b : it.base()) out.add("    §7" + b);
            for (String b : it.bonus()) out.add("    §c" + b);
        }
        if (!stats) out.add("§8Hold Shift for stats");
        return out;
    }

    private MapTooltipLines() {}
}
