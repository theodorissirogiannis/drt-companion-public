package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

/**
 * The Wiki's Dungeons data: the five dungeons with their challenges and the Dungeoneer's modifiers. Built into the jar
 * (assets/drtcompanion/wiki/dungeons.json, written by scripts/wiki/gen_dungeons.py from recorded points of interest and the
 * Dungeoneer menu capture of 2026-12-03). Pure data: {@link DungeonWikiText} turns it into lines.
 */
public final class WikiDungeons {

    /** A spot inside a dungeon map (name, x, y, z). */
    public record Spot(String name, int x, int y, int z) {}

    /**
     * One thing to get past, in play order: kind = puzzle / lock / gate / boss. x / y / z are set only when a point of interest was placed
     * (the boss with no point, the Void Watcher, has no spot). spotName / points: the first point's name and the other points of a merged
     * challenge. phases = numbered steps of a fight; bullets = abilities, answers and the like.
     */
    public record Challenge(
            String name,
            String kind,
            String text,
            Integer x,
            Integer y,
            Integer z,
            String spotName,
            List<Spot> points,
            List<String> phases,
            List<String> bullets,
            String source) {
        public boolean hasSpot() {
            return x != null;
        }
    }

    public record Dungeon(
            String key,
            String name,
            int tier,
            String keyCost,
            int ex,
            int ey,
            int ez,
            String mount,
            List<Challenge> challenges) {}

    /**
     * A Dungeoneer modifier: loot = the loot multiplier one stack adds, damage = the % all monsters' damage rises; difficulty = low / medium /
     * high / very_high as the DRT webapp rates it; boss only on the T5-only ones.
     */
    public record Modifier(
            String name,
            double loot,
            String effect,
            int damage,
            int stack,
            String rarity,
            String difficulty,
            String boss) {}

    public record Modifiers(String price, List<Modifier> common, List<Modifier> t5) {}

    public record Data(List<Dungeon> dungeons, Modifiers modifiers) {}

    private static Data data;

    public static synchronized Data data() {
        if (data != null) return data;
        // A broken resource leaves the tab empty rather than breaking the game.
        data = BundledJson.read(
                "/assets/drtcompanion/wiki/dungeons.json",
                t -> parse(new StringReader(t)),
                new Data(List.of(), new Modifiers("", List.of(), List.of())));
        return data;
    }

    public static List<Dungeon> dungeons() {
        return data().dungeons();
    }

    public static Modifiers modifiers() {
        return data().modifiers();
    }

    public static Data parse(Reader r) {
        JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
        List<Dungeon> ds = new ArrayList<>();
        for (JsonElement de : root.getAsJsonArray("dungeons")) {
            JsonObject d = de.getAsJsonObject();
            JsonObject en = d.getAsJsonObject("entrance");
            List<Challenge> cs = new ArrayList<>();
            for (JsonElement ce : d.getAsJsonArray("challenges")) {
                JsonObject c = ce.getAsJsonObject();
                List<Spot> pts = new ArrayList<>();
                if (c.has("points"))
                    for (JsonElement pe : c.getAsJsonArray("points")) {
                        JsonObject p = pe.getAsJsonObject();
                        pts.add(new Spot(
                                p.get("name").getAsString(),
                                p.get("x").getAsInt(),
                                p.get("y").getAsInt(),
                                p.get("z").getAsInt()));
                    }
                cs.add(new Challenge(
                        c.get("name").getAsString(),
                        c.get("kind").getAsString(),
                        c.get("text").getAsString(),
                        c.has("x") ? c.get("x").getAsInt() : null,
                        c.has("y") ? c.get("y").getAsInt() : null,
                        c.has("z") ? c.get("z").getAsInt() : null,
                        c.has("spotName") ? c.get("spotName").getAsString() : null,
                        pts,
                        strings(c, "phases"),
                        strings(c, "bullets"),
                        c.has("source") ? c.get("source").getAsString() : "poi"));
            }
            ds.add(new Dungeon(
                    d.get("key").getAsString(),
                    d.get("name").getAsString(),
                    d.get("tier").getAsInt(),
                    d.get("keyCost").getAsString(),
                    en.get("x").getAsInt(),
                    en.get("y").getAsInt(),
                    en.get("z").getAsInt(),
                    d.get("mount").getAsString(),
                    cs));
        }
        JsonObject m = root.getAsJsonObject("modifiers");
        return new Data(
                ds,
                new Modifiers(
                        m.get("price").getAsString(), mods(m.getAsJsonArray("common")), mods(m.getAsJsonArray("t5"))));
    }

    private static List<Modifier> mods(JsonArray a) {
        List<Modifier> out = new ArrayList<>();
        for (JsonElement e : a) {
            JsonObject o = e.getAsJsonObject();
            out.add(new Modifier(
                    o.get("name").getAsString(),
                    o.get("loot").getAsDouble(),
                    o.get("effect").getAsString(),
                    o.get("damage").getAsInt(),
                    o.get("stack").getAsInt(),
                    o.get("rarity").getAsString(),
                    o.get("difficulty").getAsString(),
                    o.has("boss") ? o.get("boss").getAsString() : null));
        }
        return out;
    }

    private static List<String> strings(JsonObject o, String k) {
        List<String> out = new ArrayList<>();
        if (o.has(k)) for (JsonElement e : o.getAsJsonArray(k)) out.add(e.getAsString());
        return out;
    }

    private WikiDungeons() {}
}
