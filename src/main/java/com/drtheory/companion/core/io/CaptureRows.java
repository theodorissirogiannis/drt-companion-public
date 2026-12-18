package com.drtheory.companion.core.io;

import com.drtheory.companion.core.config.ModInfo;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * How the rows of the capture logs ({@code runs.jsonl}, {@code session.jsonl}, the run folders, {@code regions.jsonl},
 * {@code spawns.jsonl}, {@code fish.jsonl}, ...) of an older {@code schema} are read: each goes through one {@link RowUpcaster} per
 * schema, 1 to 9, up to {@link ModInfo#SCHEMA}. The rows on disk are never rewritten (P-14).
 *
 * <p>What each step does is what recorded captures of that schema show (no earlier source exists: the repository starts at schema 9).
 * Most steps change no existing value, because a schema bump added fields or event kinds, which a reader finds missing as it would in
 * any row that does not have them; they are listed so the chain is one per schema (field lists are the keys the captures show):
 * <pre>
 *  1 to 2  every row gains {@code run} (null when the row is in no run, as schema 2 writes it); kills gain {@code bold fightMs hits level msSinceLastHit nameKnown rawAtDeath tier via}
 *  2 to 3  {@code orbs} / {@code orbsByTier} counters are keyed by display name (was the enum name); item rows gain
 *          {@code isNewDrop originAgeMs}; kills gain {@code otherPlayersNearby}
 *  3 to 4  {@code ores} counter is keyed by the ore (was tier and ore), the tier detail is kept in {@code oresByTier};
 *          run summaries gain {@code startReason}
 *  5 to 6  reacquired item rows gain {@code item prevNbtHash}
 *  7 to 9  {@code transferred_in} rows lose {@code delta total}
 *  8 to 9  (no capture of schema 8 exists)
 *  9 to 10 the 26.3 port: {@code dim} was the 1.12.2 dimension number ({@code 0}), now its identifier ({@code minecraft:overworld});
 *          the other keys stay (git: {@code TelemetryState.baseRow} of 1.2.1 and of the first 26.3 build)
 * </pre>
 * The other bumps (4 to 5, 6 to 7) added event kinds and fields only. A field a step does not know stays where it is.
 */
public final class CaptureRows {

    /** The counter names of the {@code orbs} category before schema 3, as the display names the later schemas use. */
    private static final Map<String, String> ORB_NAMES = Map.of(
            "ALTERATION_ORB", "Orb of Alteration",
            "AUGMENT_ORB", "Orb of Augmentation",
            "CHAOS_ORB", "Orb of Chaos",
            "NULLIFY_ORB", "Orb of Nullification",
            "RELIC_ORB", "Relic Orb",
            "WISDOM_ORB", "Orb of Wisdom");

    private static final RowUpcaster SAME = row -> row;

    /** The chain: steps for schema 1 to 9. */
    public static final RowUpcasters SCHEMAS = new RowUpcasters(
            "schema",
            ModInfo.SCHEMA,
            1,
            ModInfo.SCHEMA, // a row without a schema is not a capture row: left as it is
            List.of(
                    CaptureRows::runNull, // 1 to 2
                    CaptureRows::orbsByDisplayName, // 2 to 3
                    CaptureRows::oresWithoutTier, // 3 to 4
                    SAME, // 4 to 5
                    SAME, // 5 to 6
                    SAME, // 6 to 7
                    SAME, // 7 to 8
                    SAME, // 8 to 9
                    CaptureRows::dimensionId)); // 9 to 10

    /** A capture row in the current schema ({@code row} is changed in place). */
    public static JsonObject current(JsonObject row) {
        return SCHEMAS.current(row);
    }

    /** The row of a line in the current schema, or null when the line is blank, cut off or not an object. */
    public static JsonObject object(String line) {
        JsonObject o = Jsonl.object(line);
        return o == null ? null : current(o);
    }

    /** The rows of a capture log in the current schema; a missing or damaged file or line gives fewer rows. */
    public static List<JsonObject> read(Path file) {
        return Jsonl.read(file, CaptureRows::current);
    }

    /** Schema 1 rows have no {@code run}; from schema 2 a row outside a run says {@code "run":null}. */
    private static JsonObject runNull(JsonObject row) {
        if (!row.has("run")) row.add("run", JsonNull.INSTANCE);
        return row;
    }

    /** The 1.12.2 dimension numbers the vanilla dimensions had; any other number (a dungeon instance) stays as it was. */
    private static final Map<Integer, String> DIMENSIONS =
            Map.of(0, "minecraft:overworld", -1, "minecraft:the_nether", 1, "minecraft:the_end");

    /** Schema 9 and below wrote {@code dim} as the number of the Forge dimension; schema 10 writes its identifier. */
    private static JsonObject dimensionId(JsonObject row) {
        JsonElement d = row.get("dim");
        if (d != null && d.isJsonPrimitive() && d.getAsJsonPrimitive().isNumber()) {
            String id = DIMENSIONS.get(d.getAsInt());
            if (id != null) row.addProperty("dim", id);
        }
        return row;
    }

    private static JsonObject counters(JsonObject row) {
        JsonElement c = row.get("counters");
        return c != null && c.isJsonObject() ? c.getAsJsonObject() : null;
    }

    /** Schema 2 counted orbs under the enum names: {@code orbs} {@code ALTERATION_ORB}, {@code orbsByTier} {@code ALTERATION_ORB T1}. */
    private static JsonObject orbsByDisplayName(JsonObject row) {
        JsonObject counters = counters(row);
        if (counters == null) return row;
        for (String cat : List.of("orbs", "orbsByTier"))
            if (counters.has(cat) && counters.get(cat).isJsonObject())
                counters.add(cat, rekey(counters.getAsJsonObject(cat), CaptureRows::orbName));
        return row;
    }

    private static String orbName(String key) {
        for (Map.Entry<String, String> e : ORB_NAMES.entrySet())
            if (key.equals(e.getKey())) return e.getValue();
            else if (key.startsWith(e.getKey() + " "))
                return e.getValue() + key.substring(e.getKey().length());
        return key;
    }

    /** Schema 3 counted ores under {@code T1 Coal Ore}; from 4 the ore alone, and the tiered key moved to {@code oresByTier}. */
    private static JsonObject oresWithoutTier(JsonObject row) {
        JsonObject counters = counters(row);
        if (counters == null || !counters.has("ores") || !counters.get("ores").isJsonObject()) return row;
        JsonObject ores = counters.getAsJsonObject("ores");
        JsonObject byTier =
                counters.has("oresByTier") && counters.get("oresByTier").isJsonObject()
                        ? counters.getAsJsonObject("oresByTier")
                        : new JsonObject();
        boolean any = false;
        for (String key : new ArrayList<>(ores.keySet())) {
            String ore = key.replaceFirst("^T\\d+ ", "");
            if (ore.equals(key)) continue;
            any = true;
            add(byTier, key, ores.get(key));
        }
        counters.add("ores", rekey(ores, key -> key.replaceFirst("^T\\d+ ", "")));
        if (any) counters.add("oresByTier", byTier);
        return row;
    }

    private static void add(JsonObject o, String key, JsonElement n) {
        o.addProperty(key, number(o.get(key)) + number(n));
    }

    private static long number(JsonElement e) {
        try {
            return e == null ? 0 : e.getAsLong();
        } catch (RuntimeException notANumber) {
            return 0;
        }
    }

    /** The same counts under new names, in the same order; counts that meet under one name are added. A value that is not a number keeps its key. */
    private static JsonObject rekey(JsonObject cat, java.util.function.UnaryOperator<String> name) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : cat.entrySet()) {
            String k = name.apply(e.getKey());
            JsonElement v = e.getValue();
            if (!out.has(k)) out.add(k, v);
            else if (v.isJsonPrimitive()
                    && v.getAsJsonPrimitive().isNumber()
                    && out.get(k).isJsonPrimitive()) add(out, k, v);
            else out.add(e.getKey(), v); // not a count: kept under its own name
        }
        return out;
    }

    private CaptureRows() {}
}
