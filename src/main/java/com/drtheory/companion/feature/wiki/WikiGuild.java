package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Wiki's Guild tab data: the five Guild Village tiers (building grid and recommended upgrade path) and the structure
 * catalogue, as the DRT webapp's Guild Village page shows them. Built into the jar (assets/drtcompanion/wiki/guild.json,
 * written by scripts/wiki/gen_guild.py from the webapp's public API; the mod itself makes no web request). Pure data and
 * the webapp's own rules (building kinds, grid centring, build order, time and limit text); {@code GuiWiki} draws it and
 * {@code WikiGuildLines} writes its text.
 */
public final class WikiGuild {

    /** A building on a tier's grid: its cell (x, y) and size (w, h) in cells, and the tier it is built at. */
    public record Building(String id, String name, int x, int y, int w, int h, int tier) {}

    /** One row of a tier's upgrade path: action is build, upgrade or build_upgrade; newCount of the count are new. */
    public record Step(String name, int count, int newCount, int tier, String action) {}

    public record Tier(
            int tier,
            String label,
            int minX,
            int minY,
            int maxX,
            int maxY,
            List<Building> buildings,
            List<Step> path) {}

    public record Cost(String material, int amount) {}

    /** A storage requirement: {@code count} x {@code name} at {@code level}. */
    public record Require(String name, int level, int count) {}

    /** One tier row of a structure; the nullable numbers are boxed (null = the API had none). */
    public record Level(
            int level,
            List<Cost> costs,
            List<Require> requires,
            Integer buildSeconds,
            Integer maxBuilds,
            Double collector,
            String effect) {}

    public record Perk(String name, int level, String value, int cost) {}

    public record Structure(
            int id,
            String name,
            String type,
            String dimensions,
            String description,
            String functionality,
            boolean levelSynced,
            boolean hqBasis,
            List<Level> levels,
            List<Perk> perks) {}

    /** The Rations speed-up constants: minutes one ration skips, bread one costs, the HQ tier it unlocks at. */
    public record Config(int minutesPer, int breadCost, int unlockHqTier) {}

    public record Data(Config config, List<Tier> tiers, List<Structure> structures) {}

    /** The structure types in the webapp's order (its sub-filter bar). */
    public static final List<String> TYPES =
            List.of("Headquarters", "Functionality", "Material Storage", "Material Related", "Miscellaneous");

    private static Data data;

    public static synchronized Data data() {
        if (data != null) return data;
        // A broken resource leaves the tab empty rather than breaking the game.
        data = BundledJson.read(
                "/assets/drtcompanion/wiki/guild.json",
                t -> parse(new StringReader(t)),
                new Data(new Config(30, 10000, 4), List.of(), List.of()));
        return data;
    }

    public static List<Tier> tiers() {
        return data().tiers();
    }

    public static List<Structure> structures() {
        return data().structures();
    }

    /** The tier's data, or null when the file has none. */
    public static Tier tier(int n) {
        for (Tier t : tiers()) if (t.tier() == n) return t;
        return null;
    }

    public static Data parse(Reader r) {
        JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
        JsonObject c = root.getAsJsonObject("config");
        List<Tier> tiers = new ArrayList<>();
        for (JsonElement te : root.getAsJsonArray("tiers")) {
            JsonObject t = te.getAsJsonObject();
            List<Building> bs = new ArrayList<>();
            for (JsonElement be : t.getAsJsonArray("buildings")) {
                JsonObject b = be.getAsJsonObject();
                bs.add(new Building(
                        b.get("id").getAsString(),
                        b.get("name").getAsString(),
                        b.get("x").getAsInt(),
                        b.get("y").getAsInt(),
                        b.get("w").getAsInt(),
                        b.get("h").getAsInt(),
                        b.get("tier").getAsInt()));
            }
            List<Step> ss = new ArrayList<>();
            for (JsonElement se : t.getAsJsonArray("path")) {
                JsonObject s = se.getAsJsonObject();
                ss.add(new Step(
                        s.get("name").getAsString(),
                        s.get("count").getAsInt(),
                        s.get("newCount").getAsInt(),
                        s.get("tier").getAsInt(),
                        s.get("action").getAsString()));
            }
            tiers.add(new Tier(
                    t.get("tier").getAsInt(),
                    t.get("label").getAsString(),
                    t.get("minX").getAsInt(),
                    t.get("minY").getAsInt(),
                    t.get("maxX").getAsInt(),
                    t.get("maxY").getAsInt(),
                    bs,
                    ss));
        }
        List<Structure> structures = new ArrayList<>();
        for (JsonElement se : root.getAsJsonArray("structures")) {
            JsonObject s = se.getAsJsonObject();
            structures.add(new Structure(
                    s.get("id").getAsInt(),
                    s.get("name").getAsString(),
                    s.get("type").getAsString(),
                    s.get("dimensions").getAsString(),
                    s.get("description").getAsString(),
                    s.get("functionality").getAsString(),
                    s.get("levelSynced").getAsBoolean(),
                    s.get("hqBasis").getAsBoolean(),
                    levels(s.getAsJsonArray("levels")),
                    perks(s.getAsJsonArray("perks"))));
        }
        return new Data(
                new Config(
                        c.get("rationMinutesPer").getAsInt(),
                        c.get("rationBreadCost").getAsInt(),
                        c.get("rationUnlockHqTier").getAsInt()),
                tiers,
                structures);
    }

    private static List<Level> levels(JsonArray a) {
        List<Level> out = new ArrayList<>();
        for (JsonElement e : a) {
            JsonObject l = e.getAsJsonObject();
            List<Cost> costs = new ArrayList<>();
            for (JsonElement ce : l.getAsJsonArray("costs")) {
                JsonObject c = ce.getAsJsonObject();
                costs.add(new Cost(
                        c.get("material").getAsString(), c.get("amount").getAsInt()));
            }
            List<Require> req = new ArrayList<>();
            for (JsonElement re : l.getAsJsonArray("requires")) {
                JsonObject q = re.getAsJsonObject();
                req.add(new Require(
                        q.get("name").getAsString(),
                        q.get("level").getAsInt(),
                        q.get("count").getAsInt()));
            }
            out.add(new Level(
                    l.get("level").getAsInt(),
                    costs,
                    req,
                    l.has("buildSeconds") ? l.get("buildSeconds").getAsInt() : null,
                    l.has("maxBuilds") ? l.get("maxBuilds").getAsInt() : null,
                    l.has("collector") ? l.get("collector").getAsDouble() : null,
                    l.has("effect") ? l.get("effect").getAsString() : null));
        }
        return out;
    }

    private static List<Perk> perks(JsonArray a) {
        List<Perk> out = new ArrayList<>();
        for (JsonElement e : a) {
            JsonObject p = e.getAsJsonObject();
            out.add(new Perk(
                    p.get("name").getAsString(),
                    p.get("level").getAsInt(),
                    p.get("value").getAsString(),
                    p.get("cost").getAsInt()));
        }
        return out;
    }

    // ------------------------------------------------------------------ the webapp's rules

    /** The kinds of building the webapp colours differently (getBuildingType). */
    public enum Kind {
        HQ,
        FUNCTIONAL,
        ROAD,
        STORAGE,
        HOUSE,
        RIVER,
        OTHER
    }

    private static final List<String> FUNCTIONAL = List.of(
            "weaponsmith",
            "armorsmith",
            "headhunter hq",
            "enchanter",
            "bakery",
            "masonry",
            "refinery",
            "university",
            "arena",
            "ceramic workshop",
            "stable",
            "lumber mill",
            "transportation pad");

    private static final List<String> STORAGE = List.of(
            "storage",
            "clay yard",
            "lumber yard",
            "logging camp",
            "farm",
            "quarry",
            "grain silo",
            "stone yard",
            "timber yard",
            "ceramic yard",
            "stone brick yard",
            "marketplace");

    public static Kind kind(String building) {
        String l = building.toLowerCase(Locale.ROOT);
        switch (l) {
            case "hq":
                return Kind.HQ;
            case "road":
                return Kind.ROAD;
            case "house":
                return Kind.HOUSE;
            case "river":
                return Kind.RIVER;
            default:
                break;
        }
        for (String f : FUNCTIONAL) if (l.contains(f)) return Kind.FUNCTIONAL;
        for (String s : STORAGE) if (l.contains(s)) return Kind.STORAGE;
        return Kind.OTHER;
    }

    /** The webapp's key for matching a grid building with a path row: lower case, single spaces. */
    public static String norm(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /** The grid's cells: the tier re-centred on the HQ (it sits dead centre) and padded to an odd size; the raw bounds without an HQ. */
    public record Grid(int minX, int minY, int cols, int rows) {}

    public static Grid grid(Tier t) {
        Building hq = null;
        for (Building b : t.buildings()) {
            String n = norm(b.name());
            if (n.equals("hq") || n.equals("headquarters")) {
                hq = b;
                break;
            }
        }
        if (hq == null) return new Grid(t.minX(), t.minY(), t.maxX() - t.minX() + 1, t.maxY() - t.minY() + 1);
        int cx = hq.x() + hq.w() / 2, cy = hq.y() + hq.h() / 2;
        int halfX = Math.max(cx - t.minX(), t.maxX() - cx), halfY = Math.max(cy - t.minY(), t.maxY() - cy);
        return new Grid(cx - halfX, cy - halfY, 2 * halfX + 1, 2 * halfY + 1);
    }

    /** A path row's place in the build order: n (1-based, the number on the grid), its action and its counts. */
    public record Order(int n, String action, int count, int newCount) {}

    /** The build order of a tier: each path row by building, "Storage" (a placeholder) and rows with count 0 left out. */
    public static Map<String, Order> order(Tier t) {
        Map<String, Order> m = new HashMap<>();
        int n = 0;
        for (Step s : t.path()) {
            if (s.name().equals("Storage") || s.count() == 0) continue;
            m.put(norm(s.name()), new Order(++n, s.action(), s.count(), s.newCount()));
        }
        return m;
    }

    /** What happens to this copy of a building: "upgrade" or "build". In a build_upgrade row the higher-numbered copies are the new ones. */
    public static String actionOf(Order o, String instanceId) {
        if (!o.action().equals("build_upgrade")) return o.action().equals("upgrade") ? "upgrade" : "build";
        int i = instanceId.lastIndexOf('_');
        int inst = 1;
        if (i >= 0) {
            try {
                inst = Integer.parseInt(instanceId.substring(i + 1));
            } catch (NumberFormatException e) {
                inst = 1;
            }
        }
        return inst > o.count() - o.newCount() ? "build" : "upgrade";
    }

    /** The name as the webapp prints it on a tile (formatBuildingName): words capitalised, "HQ" upper case. */
    public static String display(String raw) {
        if (raw == null || raw.isEmpty() || raw.equals("Empty")) return raw;
        StringBuilder b = new StringBuilder();
        for (String w : raw.split("\\s+")) {
            String l = w.toLowerCase(Locale.ROOT);
            if (b.length() > 0) b.append(' ');
            if (l.equals("hq") || l.matches("t[1-5]")) b.append(w.toUpperCase(Locale.ROOT));
            else b.append(Character.toUpperCase(w.charAt(0))).append(l.substring(1));
        }
        return b.toString();
    }

    /** 7200 -> "2h", 5400 -> "1h 30m", 45 -> "45s", 0 -> "instant"; null for none (the webapp's formatBuildTime). */
    public static String buildTime(Integer seconds) {
        if (seconds == null || seconds < 0) return null;
        if (seconds == 0) return "instant";
        int h = seconds / 3600, m = seconds % 3600 / 60, s = seconds % 60;
        List<String> parts = new ArrayList<>();
        if (h > 0) parts.add(h + "h");
        if (m > 0) parts.add(m + "m");
        if (s > 0 && h == 0) parts.add(s + "s");
        return parts.isEmpty() ? "0s" : String.join(" ", parts);
    }

    /** -1 -> "∞", 0 -> "n/a", n -> "n"; null for none (formatBuildLimit). */
    public static String buildLimit(Integer max) {
        if (max == null) return null;
        if (max == -1) return "∞";
        if (max == 0) return "n/a";
        return String.valueOf(max);
    }

    /** The Rations that skip a build time and their bread: ceil(seconds / (minutes * 60)) rations; null when there is nothing to skip. */
    public record Ration(int rations, long bread) {}

    public static Ration ration(Integer seconds, Config c) {
        if (seconds == null || seconds <= 0) return null;
        int block = c.minutesPer() * 60;
        int n = (seconds + block - 1) / block;
        return new Ration(n, (long) n * c.breadCost());
    }

    /** 12345 -> "12,345" (the webapp's toLocaleString). */
    public static String num(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    /** 1.5 -> "1.5", 1.25 -> "1.25", 2.0 -> "2". */
    public static String multiplier(double d) {
        String s = String.format(Locale.ROOT, "%.3f", d);
        s = s.replaceAll("0+$", "");
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    private WikiGuild() {}
}
