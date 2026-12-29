package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.core.domain.dungeon.DungeonModifier;
import com.drtheory.companion.core.domain.dungeon.DungeonModifiers;
import com.drtheory.companion.core.domain.dungeon.ModifierLine;
import com.drtheory.companion.platform.run.RunLog;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The keys of dungeons the player has run, read from the capture's {@code dungeons.jsonl} rows (the "Dungeon Modifiers:" lines) and shown
 * next to the player's own keys, read only. A line is turned into a modifier and a quantity by {@link ModifierLine}; a line it cannot
 * place is kept as text ({@link Past#unknown}).
 */
public final class PastRuns {

    /**
     * One run's key.
     *
     * @param label "Run 2026-12-23 18:04"
     * @param tier the dungeon's tier, 0 when its name is not one DR's
     * @param mods modifier type to quantity
     * @param unknown the lines that matched no wiki modifier
     */
    public record Past(String label, int tier, Map<String, Integer> mods, List<String> unknown) {}

    private static @Nullable ServiceRef<RunLog> log;

    private PastRuns() {}

    /** Where the stored runs come from: the capture module's {@link RunLog}, asked at each load; none while no module provides it. */
    static void source(ServiceRef<RunLog> ref) {
        log = ref;
    }

    /** The tier of a dungeon by the name the capture records ("Crystal Void", "Bandit Trove" …), 0 when unknown. */
    public static int tierOf(String dungeon) {
        String d = dungeon.toLowerCase(Locale.ROOT);
        if (d.contains("bandit")) return 1;
        if (d.contains("conjurer") || d.contains("chapel")) return 2;
        if (d.contains("varenglade")) return 3;
        if (d.contains("infernal") || d.contains("abyss")) return 4;
        if (d.contains("crystal")) return 5;
        return 0;
    }

    /** The key a dungeon's modifier lines make; null when it had none. */
    public static Past of(String label, String dungeon, List<String> lines) {
        int tier = tierOf(dungeon);
        List<DungeonModifier> wiki = DungeonModifiers.forTier(tier == 0 ? 5 : tier);
        Map<String, Integer> mods = new LinkedHashMap<>();
        List<String> unknown = new ArrayList<>();
        for (String line : lines) {
            if (ModifierLine.clean(line).isEmpty() || ModifierLine.isTotal(line)) continue;
            ModifierLine.Match m = ModifierLine.match(line, wiki);
            if (m == null) unknown.add(ModifierLine.clean(line));
            else mods.merge(m.mod().type(), m.quantity(), Integer::sum);
        }
        if (mods.isEmpty() && unknown.isEmpty()) return null;
        return new Past(label, tier, mods, unknown);
    }

    /** The label of a run that began at {@code startedAt}. */
    static String label(long startedAt) {
        return "Run " + new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(startedAt));
    }

    /** The newest runs' keys, newest first. Reads the capture's files (none while nothing provides it): call it once and keep the result. */
    public static List<Past> load() {
        List<Past> out = new ArrayList<>();
        RunLog runLog = log == null ? null : log.find();
        if (runLog == null) return out;
        for (RunLog.DungeonEntry run : runLog.dungeonHistory()) {
            JsonObject row = run.row();
            if (!row.has("modifiers") || !row.get("modifiers").isJsonArray()) continue;
            List<String> lines = new ArrayList<>();
            for (JsonElement e : row.getAsJsonArray("modifiers")) if (e.isJsonPrimitive()) lines.add(e.getAsString());
            String dungeon = row.has("dungeon") ? row.get("dungeon").getAsString() : "";
            Past p = of(label(run.startedAt()), dungeon, lines);
            if (p != null) out.add(p);
        }
        return out;
    }
}
