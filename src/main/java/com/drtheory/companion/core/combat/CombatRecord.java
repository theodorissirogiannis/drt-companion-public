package com.drtheory.companion.core.combat;

import com.drtheory.companion.core.io.RowUpcasters;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * One row of {@code combat.jsonl}: a play session's PvE total ({@code kind "pve"}), one boss fight ({@code "boss"}), one fight on a training dummy ({@code "dummy"}) or one PvP fight
 * ({@code "pvp"}). A row is written again (same {@code id}, more in it) while it grows, and the last row of an id wins. Pure.
 *
 * <pre>
 * {"v":1,"id":"pvp-1796485000000-Name","kind":"pvp","name":"Name","session":1796484000000,"start":..,"end":..,
 *  "dealt":{"total":..,"hits":..,"biggest":..,"crits":..,"critSum":..,"plainHits":..,"plainSum":..},"taken":{..},
 *  "procs":{"out.crit":12,..},"est":{"scorch":..,"purify":..,"strength":..,"resistance":..,"shock":..,"void":..},
 *  "heal":{"total":..,"count":..},"opps":{"Name":{"dealt":{..},"taken":{..},"procs":{..}}}}
 * </pre>
 */
public final class CombatRecord {

    /** The row version; the rows have had no other. */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 1, 1, 1, List.of());

    /** Damage in one direction, as stored. */
    public record Side(
            long total,
            long hits,
            long biggest,
            long crits,
            long critSum,
            long plainHits,
            long plainSum,
            long[] samples) {

        public Side(long total, long hits, long biggest, long crits, long critSum, long plainHits, long plainSum) {
            this(total, hits, biggest, crits, critSum, plainHits, plainSum, new long[0]);
        }

        /** The middle hit; the average hit for a record that kept no sample. */
        public double median() {
            return samples.length > 0 ? HitSample.median(samples) : hits == 0 ? 0 : total / (double) hits;
        }

        public double critAvg() {
            return crits == 0 ? 0 : critSum / (double) crits;
        }

        public double plainAvg() {
            return plainHits == 0 ? 0 : plainSum / (double) plainHits;
        }
    }

    /** One opponent of a record. */
    public record Opp(String name, Side dealt, Side taken, Map<String, Long> procs, Map<String, Long> kprocs) {
        public Opp(String name, Side dealt, Side taken, Map<String, Long> procs) {
            this(name, dealt, taken, procs, Map.of());
        }
    }

    /** Damage dealt to afflicted targets: the total and the hits. */
    public record Ail(long total, long hits) {}

    public final String id, kind, name;
    public final long session, start, end;
    public final Side dealt, taken;
    public final Map<String, Long> procs;
    public final Map<String, Double> est;
    public final long healTotal, healCount;
    public final List<Opp> opps;
    /** Your damage by weapon kind ({@link Tally#KINDS}); empty in a record from before 3.1.2. */
    public final Map<String, Side> kinds;
    /** Your procs by weapon kind ({@code main.out.crit}). */
    public final Map<String, Long> kprocs;
    /** Damage to afflicted targets by ailment key ({@code scorch}, {@code main.scorch}). */
    public final Map<String, Ail> ail;
    /** Health received by {@link HealSources source}: total and count in {@link Ail}'s shape. */
    public final Map<String, Ail> heals;
    /** Ailments Shake It Off cleared by ailment key: milliseconds removed ({@code total}) and the count; empty before 3.2.3. */
    public final Map<String, Ail> shake;
    /** Death Rites procs under {@link Tally#RITES}: milliseconds taken off Death's Grasp ({@code total}) and the count; empty before 3.2.3. */
    public final Map<String, Ail> rites;
    /** Holy Blessing's estimated doubled heals by source: the extra HP ({@code total}) and the count; empty before 3.2.3. */
    public final Map<String, Ail> holy;
    /** Milliseconds in combat; 0 for a record from before 3.1.2. */
    public final long combatMs;
    /** Damage taken from the environment by source ({@code FALL} ...); empty in a record from before the combat rework. */
    public final Map<String, Side> env;
    /**
     * The damage of hits by the damage proc they carried ({@code out.crit}, {@code out.execute}, {@code out.shatter}, {@code out.cleave},
     * {@code out.crush}; {@code out.plain} for your normal hits with none, {@code in.crit} and {@code in.plain} for hits taken); empty in a
     * record from before the combat rework.
     */
    public final Map<String, Side> phits;
    /**
     * Your hits by weapon kind and the combination of damage procs and effects they carried ({@code main.crit+crush@scorch}, {@code
     * crossbow.plain}); empty in a record from before combo tracking.
     */
    public final Map<String, Side> pcombo;

    CombatRecord(
            String id,
            String kind,
            String name,
            long session,
            long start,
            long end,
            Side dealt,
            Side taken,
            Map<String, Long> procs,
            Map<String, Double> est,
            long healTotal,
            long healCount,
            List<Opp> opps,
            Map<String, Side> kinds,
            Map<String, Long> kprocs,
            Map<String, Ail> ail,
            Map<String, Ail> heals,
            long combatMs,
            Map<String, Side> env,
            Map<String, Side> phits,
            Map<String, Side> pcombo,
            Map<String, Ail> shake,
            Map<String, Ail> rites,
            Map<String, Ail> holy) {
        this.id = id;
        this.kind = kind;
        this.name = name;
        this.session = session;
        this.start = start;
        this.end = end;
        this.dealt = dealt;
        this.taken = taken;
        this.procs = procs;
        this.est = est;
        this.healTotal = healTotal;
        this.healCount = healCount;
        this.opps = opps;
        this.kinds = kinds;
        this.kprocs = kprocs;
        this.ail = ail;
        this.heals = heals;
        this.shake = shake;
        this.rites = rites;
        this.holy = holy;
        this.combatMs = combatMs;
        this.env = env;
        this.phits = phits;
        this.pcombo = pcombo;
    }

    /** The seconds in combat (the length plus one for a record that predates the measure). */
    public double combatSeconds() {
        return combatMs > 0 ? combatMs / 1000.0 : seconds();
    }

    /** The seconds from the first to the last event, plus one. */
    public double seconds() {
        return Math.max(0, end - start) / 1000.0 + 1.0;
    }

    public long count(Proc p) {
        return procs.getOrDefault(p.key(), 0L);
    }

    // ------------------------------------------------------------------ write

    static JsonObject toRow(String kind, String id, String name, long session, Tally t) {
        JsonObject o = new JsonObject();
        o.addProperty("v", ROWS.current());
        o.addProperty("id", id);
        o.addProperty("kind", kind);
        o.addProperty("name", name);
        o.addProperty("session", session);
        o.addProperty("start", t.start);
        o.addProperty("end", t.end);
        o.add("dealt", side(t.dealt));
        o.add("taken", side(t.taken));
        o.add("procs", counts(t.procs));
        JsonObject est = new JsonObject();
        t.estimates().forEach((k, v) -> est.addProperty(k, Math.round(v * 10) / 10.0));
        o.add("est", est);
        JsonObject heal = new JsonObject();
        heal.addProperty("total", t.healTotal);
        heal.addProperty("count", t.healCount);
        o.add("heal", heal);
        JsonObject kinds = new JsonObject();
        t.kinds.forEach((k, s) -> kinds.add(k, side(s)));
        o.add("kinds", kinds);
        if (!t.kprocs.isEmpty()) o.add("kprocs", counts(t.kprocs));
        o.add("ail", pairs(t.ail));
        o.add("heals", pairs(t.heals));
        if (!t.shake.isEmpty()) o.add("shake", pairs(t.shake));
        if (!t.rites.isEmpty()) o.add("rites", pairs(t.rites));
        if (!t.holy.isEmpty()) o.add("holy", pairs(t.holy));
        o.addProperty("combatMs", t.combatMs);
        if (!t.env.isEmpty()) {
            JsonObject env = new JsonObject();
            t.env.forEach((k, v) -> env.add(k, side(v)));
            o.add("env", env);
        }
        if (!t.phits.isEmpty()) {
            JsonObject phits = new JsonObject();
            t.phits.forEach((k, v) -> phits.add(k, side(v)));
            o.add("phits", phits);
        }
        if (!t.combos.isEmpty()) {
            JsonObject combos = new JsonObject();
            t.combos.forEach((k, v) -> combos.add(k, side(v)));
            o.add("pcombo", combos);
        }
        JsonObject opps = new JsonObject();
        t.opps.forEach((n, p) -> {
            JsonObject e = new JsonObject();
            e.add("dealt", side(p.dealt));
            e.add("taken", side(p.taken));
            if (!p.procs.isEmpty()) e.add("procs", counts(p.procs));
            if (!p.kprocs.isEmpty()) e.add("kprocs", counts(p.kprocs));
            opps.add(n, e);
        });
        o.add("opps", opps);
        return o;
    }

    private static JsonObject side(Tally.Side s) {
        JsonObject o = new JsonObject();
        o.addProperty("total", s.total);
        o.addProperty("hits", s.hits);
        o.addProperty("biggest", s.biggest);
        o.addProperty("crits", s.crits);
        o.addProperty("critSum", s.critSum);
        o.addProperty("plainHits", s.plainHits);
        o.addProperty("plainSum", s.plainSum);
        long[] sample = s.sample();
        if (sample.length > 0) {
            com.google.gson.JsonArray a = new com.google.gson.JsonArray();
            for (long v : sample) a.add(v);
            o.add("samples", a);
        }
        return o;
    }

    private static JsonObject pairs(Map<String, long[]> m) {
        JsonObject o = new JsonObject();
        m.forEach((k, v) -> {
            JsonObject e = new JsonObject();
            e.addProperty("total", v[0]);
            e.addProperty("count", v[1]);
            o.add(k, e);
        });
        return o;
    }

    private static JsonObject counts(Map<String, Long> m) {
        JsonObject o = new JsonObject();
        m.forEach(o::addProperty);
        return o;
    }

    // ------------------------------------------------------------------ read

    /** The record a row holds, or null when it is not one (no id, kind or times). */
    public static @Nullable CombatRecord parse(JsonObject row) {
        try {
            JsonObject o = ROWS.current(row);
            if (!o.has("id") || !o.has("kind") || !o.has("start") || !o.has("end")) return null;
            Map<String, Double> est = new LinkedHashMap<>();
            if (o.has("est") && o.get("est").isJsonObject())
                for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("est").entrySet())
                    est.put(e.getKey(), e.getValue().getAsDouble());
            JsonObject heal =
                    o.has("heal") && o.get("heal").isJsonObject() ? o.getAsJsonObject("heal") : new JsonObject();
            List<Opp> opps = new ArrayList<>();
            if (o.has("opps") && o.get("opps").isJsonObject())
                for (Map.Entry<String, JsonElement> e :
                        o.getAsJsonObject("opps").entrySet()) {
                    JsonObject p = e.getValue().getAsJsonObject();
                    opps.add(new Opp(
                            e.getKey(), side(p, "dealt"), side(p, "taken"), counts(p, "procs"), counts(p, "kprocs")));
                }
            return new CombatRecord(
                    o.get("id").getAsString(),
                    o.get("kind").getAsString(),
                    o.has("name") ? o.get("name").getAsString() : "",
                    o.has("session") ? o.get("session").getAsLong() : 0,
                    o.get("start").getAsLong(),
                    o.get("end").getAsLong(),
                    side(o, "dealt"),
                    side(o, "taken"),
                    counts(o, "procs"),
                    est,
                    heal.has("total") ? heal.get("total").getAsLong() : 0,
                    heal.has("count") ? heal.get("count").getAsLong() : 0,
                    opps,
                    sides(o, "kinds"),
                    counts(o, "kprocs"),
                    pairs(o, "ail"),
                    pairs(o, "heals"),
                    n(o, "combatMs"),
                    sides(o, "env"),
                    sides(o, "phits"),
                    sides(o, "pcombo"),
                    pairs(o, "shake"),
                    pairs(o, "rites"),
                    pairs(o, "holy"));
        } catch (RuntimeException notTheRightTypes) {
            return null;
        }
    }

    private static Map<String, Side> sides(JsonObject o, String key) {
        Map<String, Side> m = new LinkedHashMap<>();
        if (o.has(key) && o.get(key).isJsonObject())
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject(key).entrySet())
                if (e.getValue().isJsonObject()) m.put(e.getKey(), side(o.getAsJsonObject(key), e.getKey()));
        return m;
    }

    private static Map<String, Ail> pairs(JsonObject o, String key) {
        Map<String, Ail> m = new TreeMap<>();
        if (o.has(key) && o.get(key).isJsonObject())
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject(key).entrySet())
                if (e.getValue().isJsonObject())
                    m.put(
                            e.getKey(),
                            new Ail(
                                    n(e.getValue().getAsJsonObject(), "total"),
                                    n(e.getValue().getAsJsonObject(), "count")));
        return m;
    }

    private static Side side(JsonObject o, String key) {
        JsonObject s = o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : new JsonObject();
        long[] samples = new long[0];
        if (s.has("samples") && s.get("samples").isJsonArray()) {
            com.google.gson.JsonArray a = s.getAsJsonArray("samples");
            samples = new long[a.size()];
            for (int i = 0; i < samples.length; i++) samples[i] = a.get(i).getAsLong();
        }
        return new Side(
                n(s, "total"),
                n(s, "hits"),
                n(s, "biggest"),
                n(s, "crits"),
                n(s, "critSum"),
                n(s, "plainHits"),
                n(s, "plainSum"),
                samples);
    }

    private static long n(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : 0;
    }

    private static Map<String, Long> counts(JsonObject o, String key) {
        Map<String, Long> m = new TreeMap<>();
        if (o.has(key) && o.get(key).isJsonObject())
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject(key).entrySet())
                m.put(e.getKey(), e.getValue().getAsLong());
        return m;
    }
}
