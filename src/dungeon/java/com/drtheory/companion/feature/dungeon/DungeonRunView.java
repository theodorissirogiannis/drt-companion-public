package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.core.domain.dungeon.DungeonModifier;
import com.drtheory.companion.core.domain.dungeon.ModifierLine;
import com.drtheory.companion.feature.capture.model.RunRows;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * The lines the run browser shows for a dungeon run, one block per recorded dungeon of the run: a header (dungeon, completion
 * time, loot multiplier, kill rank and score, group), Key (the modifiers read back through {@link ModifierLine}, with quantity and the
 * wiki's difficulty; lines no wiki modifier matches are kept as text), Kills (per mob, bosses first), Gems and Drops. Pure: it
 * reads rows it is given. The kills and gem rows belong to the dungeon when their time {@code t} lies in the dungeon's span (its
 * row's {@code t} minus the completion time), else every row of the run is used.
 */
public final class DungeonRunView {

    /** The most mobs and items listed per section. */
    static final int MAX_LISTED = 8;

    private DungeonRunView() {}

    /**
     * The lines of every dungeon row.
     *
     * @param dungeons the run's {@code dungeons.jsonl} rows
     * @param kills the run's {@code kills.jsonl} rows
     * @param events the run's {@code chat_event} rows ({@code gems_received} ones are read)
     * @param wiki the wiki modifiers of a dungeon tier
     */
    public static List<String> lines(
            List<JsonObject> dungeons,
            List<JsonObject> kills,
            List<JsonObject> events,
            IntFunction<List<DungeonModifier>> wiki) {
        List<String> out = new ArrayList<>();
        for (JsonObject d : dungeons) {
            if (!out.isEmpty()) out.add("");
            block(out, d, kills, events, wiki);
        }
        return out;
    }

    private static void block(
            List<String> out,
            JsonObject d,
            List<JsonObject> kills,
            List<JsonObject> events,
            IntFunction<List<DungeonModifier>> wiki) {
        String name = text(d, "dungeon");
        long secs = num(d, "completionTimeSec");
        out.add("§6" + (name.isEmpty() ? "Dungeon" : name) + " §8· §7" + time(secs)
                + (d.has("lootMultiplier")
                        ? " §8· §7loot §fx" + trim(d.get("lootMultiplier").getAsDouble())
                        : "")
                + (d.has("killRank") && d.get("killRank").isJsonPrimitive()
                        ? " §8· §7kill rank §f#" + num(d, "killRank")
                                + (d.has("killScore") ? " §7(" + num(d, "killScore") + ")" : "")
                        : "")
                + (text(d, "group").isEmpty() ? "" : " §8· §7group §f" + text(d, "group")));
        key(out, d, wiki.apply(tierOf(name)));
        long end = num(d, "t"), from = secs > 0 && end > 0 ? end - secs * 1000 : 0;
        kills(out, kills, from, end);
        gems(out, d, events, from, end);
        drops(out, d);
    }

    private static int tierOf(String dungeon) {
        int t = PastRuns.tierOf(dungeon);
        return t == 0 ? 5 : t;
    }

    // ------------------------------------------------------------------ key

    private static void key(List<String> out, JsonObject d, List<DungeonModifier> wiki) {
        List<String> parts = new ArrayList<>();
        for (String line : strings(d, "modifiers")) {
            if (ModifierLine.clean(line).isEmpty() || ModifierLine.isTotal(line)) continue;
            ModifierLine.Match m = ModifierLine.match(line, wiki);
            if (m == null) {
                parts.add("§7" + ModifierLine.clean(line));
                continue;
            }
            String dif = m.mod().difficulty().isEmpty() ? "" : " §8(" + m.mod().difficulty() + ")";
            parts.add("§f" + m.mod().name() + (m.quantity() > 1 ? " §ex" + m.quantity() : "") + dif);
        }
        if (parts.isEmpty()) return;
        out.add("§7Key");
        for (String p : parts) out.add("   " + p);
    }

    // ------------------------------------------------------------------ kills

    private static void kills(List<String> out, List<JsonObject> rows, long from, long to) {
        Map<String, int[]> boss = new LinkedHashMap<>(), mobs = new LinkedHashMap<>();
        boolean bounded = from > 0 && to > 0 && anyIn(rows, from, to);
        int total = 0;
        for (JsonObject k : rows) {
            if (bounded && !within(k, from, to)) continue;
            String n = text(k, "name");
            if (n.isEmpty()) continue;
            total++;
            Map<String, int[]> into = k.has("bold") && k.get("bold").getAsBoolean() ? boss : mobs;
            into.computeIfAbsent(n, x -> new int[1])[0]++;
        }
        if (total == 0) return;
        out.add("§7Kills §f" + total + (bounded ? "" : " §8(whole run)"));
        List<String> bosses = counts(boss), others = counts(mobs);
        if (!bosses.isEmpty()) out.add("   §cBosses §f" + String.join("§8, §f", bosses));
        if (!others.isEmpty()) out.add("   §7Mobs §f" + String.join("§8, §f", others));
    }

    private static boolean anyIn(List<JsonObject> rows, long from, long to) {
        for (JsonObject k : rows) if (within(k, from, to)) return true;
        return false;
    }

    private static boolean within(JsonObject row, long from, long to) {
        long t = num(row, "t");
        return t >= from && t <= to;
    }

    /** "Name x3" entries, the most first, at most {@link #MAX_LISTED}, then "+n more". */
    private static List<String> counts(Map<String, int[]> m) {
        List<Map.Entry<String, int[]>> list = new ArrayList<>(m.entrySet());
        list.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(MAX_LISTED, list.size()); i++)
            out.add(list.get(i).getKey() + " §7x" + list.get(i).getValue()[0] + "§f");
        if (list.size() > MAX_LISTED) out.add("§7+" + (list.size() - MAX_LISTED) + " more");
        return out;
    }

    // ------------------------------------------------------------------ gems and drops

    private static void gems(List<String> out, JsonObject d, List<JsonObject> events, long from, long to) {
        long reward = num(d, "rewardGems"), picked = 0;
        boolean bounded = from > 0 && to > 0;
        for (JsonObject e : events) {
            if (!"gems_received".equals(text(e, "kind"))) continue;
            if (bounded && !within(e, from, to)) continue;
            picked += num(e, "amount");
        }
        if (reward == 0 && picked == 0) return;
        out.add("§7Gems" + (reward > 0 ? " §8· §7reward §a" + fmt(reward) : "")
                + (picked > 0 ? " §8· §7received in the dungeon §a" + fmt(picked) : ""));
    }

    private static void drops(List<String> out, JsonObject d) {
        List<String> items = new ArrayList<>();
        if (d.has("rewards") && d.get("rewards").isJsonArray())
            for (JsonElement el : d.getAsJsonArray("rewards")) {
                if (!el.isJsonObject()) continue;
                JsonObject r = el.getAsJsonObject();
                String n = text(r, "name");
                if (n.isEmpty()) continue;
                long c = Math.max(1, num(r, "count"));
                items.add("§f" + n + (c > 1 ? " §7x" + c : "") + "§f");
            }
        long wisdom = num(d, "wisdomOrbs"), trans = num(d, "transcendenceOrbs");
        if (items.isEmpty() && wisdom == 0 && trans == 0) return;
        out.add("§7Drops" + (trans > 0 ? " §8· §dTranscendence x" + trans : "")
                + (wisdom > 0 ? " §8· §bWisdom x" + wisdom : ""));
        for (int i = 0; i < Math.min(MAX_LISTED, items.size()); i++) out.add("   " + items.get(i));
        if (items.size() > MAX_LISTED) out.add("   §7+" + (items.size() - MAX_LISTED) + " more");
    }

    // ------------------------------------------------------------------ small readers

    private static List<String> strings(JsonObject o, String k) {
        List<String> out = new ArrayList<>();
        if (o.has(k) && o.get(k).isJsonArray())
            for (JsonElement e : o.getAsJsonArray(k)) if (e.isJsonPrimitive()) out.add(e.getAsString());
        return out;
    }

    private static String text(JsonObject o, String k) {
        String s = RunRows.str(o, k);
        return s == null ? "" : s;
    }

    private static long num(JsonObject o, String k) {
        try {
            return o.has(k) && o.get(k).isJsonPrimitive() ? (long) o.get(k).getAsDouble() : 0;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static String time(long secs) {
        return secs <= 0 ? "time unknown" : String.format(Locale.ROOT, "%d:%02d", secs / 60, secs % 60);
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.2f", v);
    }

    private static String fmt(long v) {
        return String.format(Locale.ROOT, "%,d", v);
    }
}
