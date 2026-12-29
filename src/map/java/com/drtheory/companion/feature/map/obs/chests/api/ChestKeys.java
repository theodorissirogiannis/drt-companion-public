package com.drtheory.companion.feature.map.obs.chests.api;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.feature.map.vaultkeys.api.VaultKeyCategory;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The key data of the loot chests: how many mobs around a chest can drop its key, and the drop chance per kill. <b>Nothing is bundled now</b>: the
 * only list there was (a drmap CSV export) is unofficial and sits in {@code data/standby/chest_keys.json}, not in the jar. The UI asks
 * {@link #active()} (a {@link ChestKeySource}); while it has no data for a world the hover has no "Key:" line, the Chests flyout no KEY DROP section and the
 * key-range filter lets every chest through, and all three return by themselves once a source has data (the planned observed data: keys per vault,
 * kills, unique mobs; {@link #setSource}). The data format is {@code {"version":1,"rows":[[x,y,z,count,chance],...]}}
 * ({@code scripts/map/gen_chest_keys.py}); it is never written into a player's {@code chests.json}. It covers the overworld, which Andalucia and Avalon City share ({@link #appliesTo}). {@link #find} matches the exact block position first,
 * else the nearest row within {@value #NEAR_XZ} block horizontally and {@value #NEAR_Y} vertically. Pure (no Minecraft types).
 */
public final class ChestKeys implements ChestKeySource {

    private static volatile ChestKeySource source;

    /** The source the UI uses: the one set by {@link #setSource}, else the bundled list (empty: nothing is bundled). */
    public static ChestKeySource active() {
        ChestKeySource s = source;
        return s != null ? s : bundled();
    }

    /** Replaces the source (null = the bundled one again). */
    public static void setSource(ChestKeySource s) {
        source = s;
    }

    public static final String RESOURCE = "/assets/drtcompanion/map/chest_keys.json";
    public static final int NEAR_XZ = 1, NEAR_Y = 2;
    /** The lowest and highest mob counts in the data (the count slider's range). */
    public static final int MIN_COUNT = 1, MAX_COUNT = 25;
    /** The key chances (percent) the data holds, ascending: the chance slider's steps. */
    private static final double[] CHANCE_STEPS = {1.25, 2, 2.5, 3, 4, 5, 7.5, 10, 15, 20, 25, 30, 50, 100};

    /** A copy of {@link #CHANCE_STEPS}. */
    public static double[] chanceSteps() {
        return CHANCE_STEPS.clone();
    }

    /**
     * One chest's key data. {@code chance} is a fraction 0..1, 0 when it is not known. Observed data ((the vault key statistics)) also carries its
     * sample: {@code kills}, base {@code keys}, {@code keyFind} keys and the {@code droppers} (mob names, most frequent first); a listed
     * (stashed) row has {@code kills} 0.
     */
    public record Key(int count, double chance, int kills, int keys, int keyFind, List<String> droppers) {

        public Key(int count, double chance) {
            this(count, chance, 0, 0, 0, List.of());
        }

        /** The chance in percent, 0 when unknown. */
        public double percent() {
            return chance * 100;
        }

        /** Whether the data is observed (it has a sample) rather than a listed value. */
        public boolean observed() {
            return kills > 0 || keys > 0 || keyFind > 0;
        }

        /** Whether the chance is a usable value: listed and above 0, or observed over at least {@value VaultKeyCategory#MIN_KILLS} kills. */
        public boolean chanceKnown() {
            return observed() ? kills >= VaultKeyCategory.MIN_KILLS : chance > 0;
        }
    }

    private final Map<Long, Key> rows;

    private ChestKeys(Map<Long, Key> rows) {
        this.rows = rows;
    }

    /** Whether the data covers the map world (the overworld's two worlds). */
    public static boolean appliesTo(String world) {
        return MapWorld.ANDALUCIA.equals(world) || MapWorld.AVALON.equals(world) || MapWorld.WEFERI.equals(world);
    }

    public static long pack(int x, int y, int z) {
        return ((long) (x + 0x100000) & 0x1FFFFF) << 42
                | ((long) (z + 0x100000) & 0x1FFFFF) << 21
                | ((long) (y + 0x400) & 0x1FFFFF);
    }

    /** Reads the data's JSON; a damaged or unexpected file gives an empty set. */
    public static ChestKeys parse(String json) {
        Map<Long, Key> m = new HashMap<>();
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            for (JsonElement e : o.getAsJsonArray("rows")) {
                try {
                    JsonArray a = e.getAsJsonArray();
                    m.put(
                            pack(
                                    a.get(0).getAsInt(),
                                    a.get(1).getAsInt(),
                                    a.get(2).getAsInt()),
                            new Key(a.get(3).getAsInt(), a.get(4).getAsDouble()));
                } catch (RuntimeException err) {
                    Failures.skipped("ChestKeys.pack", err);
                    // a bad row is skipped
                }
            }
        } catch (RuntimeException err) {
            Failures.skipped("ChestKeys.pack#2", err);
            // empty
        }
        return new ChestKeys(m);
    }

    private static volatile ChestKeys bundled;

    /** The bundled data (read once); empty while the resource is absent (it is not shipped). */
    public static ChestKeys bundled() {
        ChestKeys b = bundled;
        if (b == null) {
            bundled = b = parse(BundledJson.text(RESOURCE, "{}"));
        }
        return b;
    }

    @Override
    public boolean hasData(String world) {
        return !rows.isEmpty() && appliesTo(world);
    }

    /** The key data of the chest block at that position of the world: the exact row, else the nearest within the tolerance; null when none or the world is not covered. */
    public Key find(String world, int x, int y, int z) {
        if (!appliesTo(world)) return null;
        Key exact = rows.get(pack(x, y, z));
        if (exact != null) return exact;
        Key best = null;
        int bestD = Integer.MAX_VALUE;
        for (int dx = -NEAR_XZ; dx <= NEAR_XZ; dx++)
            for (int dz = -NEAR_XZ; dz <= NEAR_XZ; dz++)
                for (int dy = -NEAR_Y; dy <= NEAR_Y; dy++) {
                    Key k = rows.get(pack(x + dx, y + dy, z + dz));
                    int d = dx * dx + dz * dz + dy * dy;
                    if (k != null && d < bestD) {
                        best = k;
                        bestD = d;
                    }
                }
        return best;
    }

    public int size() {
        return rows.size();
    }

    // ------------------------------------------------------------------ text

    /** "10", "7.5", "1.25": a percent without trailing zeros. */
    public static String percentText(double percent) {
        return BigDecimal.valueOf(Math.round(percent * 100) / 100.0)
                .stripTrailingZeros()
                .toPlainString();
    }

    /**
     * The hover's key line. Observed data shows its sample size always: "Key: 8% (3/37 kills) · 12 mobs", "Key: 0/14 kills · 12 mobs" (kills, no key
     * yet); the mob count is the spawn points around the vault and is left out when none is known. Listed data: "Key: 10% from 15 mobs",
     * "Key: always, from 3 mobs" at 100 %, "Key: from 8 mobs" when the chance is not known.
     */
    public static String describe(Key k) {
        if (k.observed()) {
            String s = "Key: ";
            if (k.keys() > 0 && k.kills() > 0)
                s += percentText(Math.round(100.0 * k.keys() / k.kills() * 10) / 10.0) + "% (" + k.keys() + "/"
                        + k.kills() + " kills)";
            else s += k.keys() + "/" + k.kills() + " kills";
            return k.count() > 0 ? s + " \u00b7 " + k.count() + " mob" + (k.count() == 1 ? "" : "s") : s;
        }
        String mobs = k.count() + " mob" + (k.count() == 1 ? "" : "s");
        if (k.chance() <= 0) return "Key: from " + mobs;
        if (k.chance() >= 1) return "Key: always, from " + mobs;
        return "Key: " + percentText(k.percent()) + "% from " + mobs;
    }

    /** The most dropper names the second hover line lists. */
    public static final int MAX_DROPPERS = 4;

    /** The second, muted hover line of observed data: the Key Find keys and the mobs that dropped the key; null when there is neither. */
    public static String describeMore(Key k) {
        List<String> parts = new ArrayList<>();
        if (k.keyFind() > 0) parts.add(k.keyFind() + " from Key Find");
        if (!k.droppers().isEmpty()) {
            List<String> d = k.droppers();
            parts.add("dropped by " + String.join(", ", d.subList(0, Math.min(d.size(), MAX_DROPPERS)))
                    + (d.size() > MAX_DROPPERS ? ", ..." : ""));
        }
        return parts.isEmpty() ? null : String.join(" \u00b7 ", parts);
    }

    /** The index in {@link #CHANCE_STEPS} nearest to a percent. */
    public static int stepOf(double percent) {
        int best = 0;
        for (int i = 1; i < CHANCE_STEPS.length; i++)
            if (Math.abs(CHANCE_STEPS[i] - percent) < Math.abs(CHANCE_STEPS[best] - percent)) best = i;
        return best;
    }
}
