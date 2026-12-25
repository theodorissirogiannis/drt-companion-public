package com.drtheory.companion.core.config;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.ReadableJson;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Settings, persisted as JSON in config/drtcompanion.json (Fabric has no Forge config system). Categories mirror the
 * 1.12.2 version: capture / runs / ui, plus hud_layout (section / item visibility). Only the player's choices are here: what the mod learns is in {@link GameState}.
 */
public final class CompanionConfig {

    /** DR item types that are never loot (re-given on summon/teleport, bought or account-bound). */
    private static final Set<String> NON_LOOT_TYPES =
            Set.of("MOUNT_SUMMON", "JOURNAL", "PORTAL_RUNE", "PICKAXE", "FISHING_ROD", "LIGHTNING_WAND");

    /** Whether a DR item type is never loot. */
    public static boolean isNonLoot(String type) {
        return NON_LOOT_TYPES.contains(type);
    }

    /** Named elites (from the named_elites table) as "Name:tier". A portal-shard / "has been killed" message
     *  naming one of these counts as a named-elite kill; any other bold name counts as an elite/special kill. */
    private static final Map<String, Integer> NAMED_ELITES = new HashMap<>();

    private static final Map<String, Integer> NAMED_ELITES_VIEW = Collections.unmodifiableMap(NAMED_ELITES);

    /** The named elites and their tiers (read-only view; it follows {@link #sync()}). */
    public static Map<String, Integer> namedElites() {
        return NAMED_ELITES_VIEW;
    }

    /** Replaces the named elites (tests). */
    public static void setNamedElites(Map<String, Integer> elites) {
        Map<String, Integer> copy = new HashMap<>(elites);
        NAMED_ELITES.clear();
        NAMED_ELITES.putAll(copy);
    }

    /** Adds or changes one named elite (tests). */
    public static void putNamedElite(String name, int tier) {
        NAMED_ELITES.put(name, tier);
    }

    /** Removes one named elite (tests). */
    public static void removeNamedElite(String name) {
        NAMED_ELITES.remove(name);
    }

    /**
     * A part of the config that belongs to a feature (the map's marker filters and ranges): the feature reads its own keys
     * when the file is loaded and again on every sync, so the config knows nothing of the features. The composition root
     * registers them before the first {@link #load}.
     */
    public interface Extension {
        /** The file was read (or seeded), before the first sync: {@code root} is the whole document. */
        default void loaded(JsonObject root) {}

        /** After {@link Settings#syncAll}: every value is (re)read. */
        default void synced() {}
    }

    private static final List<Extension> EXTENSIONS = new ArrayList<>();

    /** Registers a feature's part of the config (once; registering the same one again does nothing). */
    public static void extend(Extension e) {
        if (!EXTENSIONS.contains(e)) EXTENSIONS.add(e);
    }

    /**
     * Registers a feature's part of the config from a module that starts after the file was read: the extension gets the
     * {@link Extension#loaded} and {@link Extension#synced} calls it missed (once; registering the same one again does nothing).
     */
    public static void extendLoaded(Extension e) {
        if (EXTENSIONS.contains(e)) return;
        EXTENSIONS.add(e);
        if (file == null) return; // not read yet: load() calls it
        e.loaded(root);
        e.synced();
    }

    /** Whether {@code e} is registered (the wiring test). */
    public static boolean extended(Extension e) {
        return EXTENSIONS.contains(e);
    }

    /** The config's file version; a file without one is version 0. */
    public static final int VERSION = 5;

    /**
     * Step 0 to 1: the old "Pending chests" layer switch {@code map["markers.ov_pending"]} becomes the leaf switch
     * {@code map["markers.chests.pending"]} (the map's marker filter, {@code MarkerFilter.CHESTS_PENDING}), only when switched off and
     * when the leaf is not set yet. The old key stays, so an older jar reads the file as before.
     */
    static final Schema SCHEMA = Schema.of(
            VERSION,
            new Schema.Migration(0, 1, CompanionConfig::pendingChestsLeaf),
            new Schema.Migration(1, 2, CompanionConfig::minimapAnchorMarker),
            new Schema.Migration(2, 3, CompanionConfig::hudStep3),
            new Schema.Migration(3, 4, CompanionConfig::procsToEffects),
            new Schema.Migration(4, 5, CompanionConfig::professionFromPlayer));

    /** The profession bar sat on the player frame's last row, about this far under the frame's top (Move HUD ids). */
    private static final int PROFESSION_BELOW_FRAME_TOP = 64;

    /**
     * Step 4 to 5: the profession bar was drawn inside the HP / EXP frame's element and moved and scaled with it. The new {@code profession}
     * element gets the frame's offset and scale and the shift its own pivot needs (like {@link #buffsFromPlayer}), so it starts where it was;
     * only when {@code profession} has no saved value.
     */
    private static JsonObject professionFromPlayer(JsonObject root) {
        return fromPlayer(root, "profession", PROFESSION_BELOW_FRAME_TOP);
    }

    /**
     * Step 3 to 4: the Procs tab became Effects. Every {@code procs.*} value is copied to {@code effects.*} (an {@code effects} value that is
     * already there wins) and the {@code procs} category is removed, so no choice is lost.
     */
    private static JsonObject procsToEffects(JsonObject root) {
        if (!root.has("procs") || !root.get("procs").isJsonObject()) return root;
        JsonObject old = root.getAsJsonObject("procs");
        if (!root.has("effects") || !root.get("effects").isJsonObject()) root.add("effects", new JsonObject());
        JsonObject now = root.getAsJsonObject("effects");
        for (Map.Entry<String, JsonElement> e : old.entrySet())
            if (!now.has(e.getKey())) now.add(e.getKey(), e.getValue());
        root.remove("procs");
        return root;
    }

    /** Step 2 to 3 has two parts: the buffs element starts where the buffs were ({@link #buffsFromPlayer}), then the off-screen markers. */
    private static JsonObject hudStep3(JsonObject root) {
        return offscreenOffsetMarkers(buffsFromPlayer(root));
    }

    /** The buffs sat inside the player frame's element, drawn at its offset and scale; the new "buffs" element starts there (Move HUD ids). */
    private static final int BUFFS_BELOW_FRAME_TOP = 44;

    /**
     * The timed buffs (fish, beacon, bakery) were drawn inside the HP / EXP frame's element and moved and scaled with it. The new
     * {@code buffs} element gets the frame's offset and scale and the extra shift its own pivot needs (the rows sit about 44 px under the frame's
     * top, and a scale pivots on the element's top-left), so it starts where the buffs were; only when {@code buffs} has no saved value.
     */
    private static JsonObject buffsFromPlayer(JsonObject root) {
        return fromPlayer(root, "buffs", BUFFS_BELOW_FRAME_TOP);
    }

    /** The element {@code id} gets the player frame's offset and scale, shifted for a part {@code below} px under the frame's top. */
    private static JsonObject fromPlayer(JsonObject root, String id, int below) {
        if (!root.has("hud_offsets") || !root.get("hud_offsets").isJsonObject()) return root;
        JsonObject o = root.getAsJsonObject("hud_offsets");
        if (o.has(id + ".x") || o.has(id + ".y") || o.has(id + ".scale") || o.has(id + ".chatOnly")) return root;
        try {
            int px = o.has("player.x") ? o.get("player.x").getAsInt() : 0;
            int py = o.has("player.y") ? o.get("player.y").getAsInt() : 0;
            int pct = o.has("player.scale") ? o.get("player.scale").getAsInt() : 100;
            int chat = o.has("player.chatOnly") ? o.get("player.chatOnly").getAsInt() : 0;
            o.addProperty(id + ".x", px);
            o.addProperty(id + ".y", py + (int) Math.round((pct / 100.0 - 1) * below));
            o.addProperty(id + ".scale", pct);
            o.addProperty(id + ".chatOnly", chat);
        } catch (RuntimeException notANumber) {
            // a player value that is not a number never counted: the element stays at its default
        }
        return root;
    }

    /**
     * Step 2 to 3 (second part): a saved HUD offset can leave an element off screen after a release moves its default spot or resizes it, and whether
     * it does depends on the GUI size, which a file cannot tell (so the offsets are not clamped here: at the smallest GUI size a valid
     * offset of a larger screen would be cut). The step leaves the marker {@code hud_offsets["<id>.settle"] = 1} for every element with a
     * non-zero offset; the element adds the shift that brings it inside the screen to its offset the first time it is drawn
     * (the UI host's layout), then clears the marker. The offsets themselves are never changed here.
     */
    private static JsonObject offscreenOffsetMarkers(JsonObject root) {
        if (!root.has("hud_offsets") || !root.get("hud_offsets").isJsonObject()) return root;
        JsonObject offsets = root.getAsJsonObject("hud_offsets");
        List<String> ids = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : offsets.entrySet()) {
            String k = e.getKey();
            if (!k.endsWith(".x") && !k.endsWith(".y")) continue;
            if (!e.getValue().isJsonPrimitive()
                    || !e.getValue().getAsJsonPrimitive().isNumber()) continue;
            if (e.getValue().getAsDouble() == 0) continue;
            String id = k.substring(0, k.length() - 2);
            if (!ids.contains(id)) ids.add(id);
        }
        for (String id : ids) offsets.addProperty(id + ".settle", 1);
        return root;
    }

    /**
     * Step 1 to 2: the minimap no longer sits below the run stats panel by default. The offset in {@code hud_offsets} is relative to the
     * default spot, and where the old spot was depends on the panel's size on screen, which a file cannot tell. The step only leaves the
     * marker {@code hud_offsets["minimap.legacyAnchor"] = 1}; the minimap adds the old spot's distance to its offset the first time it is
     * drawn (the offset is never changed here, so nothing is lost if the game is closed before that).
     */
    private static JsonObject minimapAnchorMarker(JsonObject root) {
        if (!root.has("hud_offsets")) root.add("hud_offsets", new JsonObject());
        if (!root.get("hud_offsets").isJsonObject()) return root;
        root.getAsJsonObject("hud_offsets").addProperty("minimap.legacyAnchor", 1);
        return root;
    }

    private static JsonObject pendingChestsLeaf(JsonObject root) {
        if (root.has("map") && root.get("map").isJsonObject()) {
            JsonObject map = root.getAsJsonObject("map");
            try {
                if (!map.has("markers.chests.pending")
                        && map.has("markers.ov_pending")
                        && !map.get("markers.ov_pending").getAsBoolean())
                    map.addProperty("markers.chests.pending", false);
            } catch (RuntimeException notABoolean) {
                // the old switch is not a boolean: it never counted, and the leaf stays at its default
            }
        }
        return root;
    }

    private static File file;

    /** Whether a config was loaded (a module that registers a setting later reads it at once). */
    static boolean loaded() {
        return file != null;
    }

    private static JsonObject root = new JsonObject();

    /** A new document that starts with {@code version}: the key comes first, the others keep their order. */
    private static JsonObject versionFirst(JsonObject o, int version) {
        JsonObject out = new JsonObject();
        out.addProperty(Schema.KEY, version);
        o.entrySet().stream()
                .filter(e -> !e.getKey().equals(Schema.KEY))
                .forEach(e -> out.add(e.getKey(), e.getValue()));
        return out;
    }

    private static volatile boolean createdThisLaunch;
    private static volatile boolean newerFile;

    /** Whether the file read last was written by a newer jar and is read-only this session (the Diagnostics issue follows it). */
    public static boolean newerFile() {
        return newerFile;
    }

    /** For tests: the file is an ordinary one again. */
    public static void resetNewerFileNotice() {
        newerFile = false;
    }

    /** Reads the config; the game data stays in memory only (tests that have no data folder). */
    public static void load(File configFile) {
        load(configFile, null);
    }

    /**
     * Reads the config, then opens the game data in {@code <dataDir>/state} ({@link GameState#open}), which on the first launch of 3.1.3
     * copies what older jars kept in the config. A null folder leaves the game data in memory.
     */
    public static void load(File configFile, @Nullable File dataDir) {
        file = configFile;
        newerFile = false;
        if (dataDir == null) GameState.unbindAll(); // memory only, and empty: one load is one fresh start
        boolean fresh = !file.exists();
        boolean unreadable = false;
        try {
            if (!fresh) {
                String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                Schema.Upgraded up = SCHEMA.upgrade(text);
                root = JsonParser.parseString(up.text()).getAsJsonObject();
                if (up.newer()) {
                    AtomicFiles.freeze(file, up.from()); // a newer jar's file: read-only this session
                    newerFile = true;
                } else {
                    if (up.rewrites()) AtomicFiles.keepVersionBackup(file, up.from()); // drtcompanion.json.v0.bak, once
                    root = versionFirst(root, VERSION);
                    root.remove("profXpMax"); // the learned profession XP totals of before the wipe were wrong; none is
                    // kept now
                }
            } else root = versionFirst(new JsonObject(), VERSION);
        } catch (Exception e) {
            AtomicFiles.quarantine(file, e); // the player's file is kept as drtcompanion.json.bad-<epoch>
            root = versionFirst(new JsonObject(), VERSION);
            fresh = true;
            unreadable = true;
        }
        createdThisLaunch = fresh && !unreadable;
        if (fresh) seedFresh();
        if (dataDir != null) {
            GameState.open(dataDir, file, fresh ? null : root, !unreadable);
            ReadableJson.run(dataDir);
        }
        AdvancedMapSettings.reload(); // the cached map switches read the new file
        MiniMapConfig.reload();
        for (Extension e : EXTENSIONS) e.loaded(root);
        sync();
        if (!unreadable) save(); // writes defaults for anything missing; never over a file that could not be read
    }

    /** A config that does not exist yet starts with the built-in HUD layout and display defaults ({@link FreshDefaults}); an existing one is never touched. */
    private static void seedFresh() {
        for (Map.Entry<String, Map<String, Object>> cat : FreshDefaults.table().entrySet()) {
            JsonObject o = cat(cat.getKey());
            for (Map.Entry<String, Object> e : cat.getValue().entrySet()) {
                Object v = e.getValue();
                if (v instanceof Boolean b) o.addProperty(e.getKey(), b);
                else if (v instanceof Number n) o.addProperty(e.getKey(), n);
                else o.addProperty(e.getKey(), String.valueOf(v));
            }
        }
    }

    /** (Re)read every value; missing keys get the current default written back. */
    public static void sync() {
        Settings.syncAll();
        for (Extension e : EXTENSIONS) e.synced();
        NamedElites.load(NAMED_ELITES);
    }

    public static void save() {
        if (file == null) return;
        AtomicFiles.tryWrite(file, Gsons.PRETTY.toJson(root));
    }

    // ---- sharing: export, import with a backup, restore ----

    /** The start of an exported file's name ({@code drtcompanion-settings-2026-12-24.json}). */
    public static final String EXPORT_PREFIX = "drtcompanion-settings-";

    /** The copy of the settings an import replaced, next to the config; "Restore previous" reads it back. */
    public static final String BEFORE_IMPORT = "drtcompanion.json.before-import";

    /** What an import or a restore did. */
    public enum Transfer {
        DONE,
        /** Not a settings file: not JSON, not an object, or no {@code version}. */
        NOT_SETTINGS,
        /** Written by a newer jar than this one. */
        NEWER,
        /** No file to read (a restore with no import before it). */
        MISSING,
        /** The config is read-only this session (a newer jar's file) or could not be written. */
        FAILED
    }

    /**
     * Writes the settings as they are now to {@code dir/drtcompanion-settings-<day>.json} ({@code -2}, {@code -3}, ... when that name is
     * taken) and returns the file, or null when it could not be written.
     */
    public static @Nullable File exportTo(File dir, java.time.LocalDate day) {
        String base = EXPORT_PREFIX + day;
        File out = new File(dir, base + ".json");
        for (int n = 2; out.exists(); n++) out = new File(dir, base + "-" + n + ".json");
        return AtomicFiles.tryWrite(out, Gsons.PRETTY.toJson(root)) ? out : null;
    }

    /**
     * Replaces the settings with those of {@code src}: the current ones are kept first as {@link #BEFORE_IMPORT} next to the config
     * (one copy, replaced by the next import or restore). An older file is upgraded like one loaded at launch; keys the file lacks get
     * their defaults. Game data ({@code state/}) is not touched.
     */
    public static Transfer importFrom(File src) {
        if (file == null || newerFile) return Transfer.FAILED;
        String text = AtomicFiles.readText(src);
        if (text == null) return Transfer.MISSING;
        JsonObject next;
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has(Schema.KEY)) return Transfer.NOT_SETTINGS;
            Schema.Upgraded up = SCHEMA.upgrade(text);
            if (up.newer()) return Transfer.NEWER;
            next = versionFirst(JsonParser.parseString(up.text()).getAsJsonObject(), VERSION);
        } catch (RuntimeException e) {
            return Transfer.NOT_SETTINGS;
        }
        File backup = new File(file.getParentFile(), BEFORE_IMPORT);
        if (!AtomicFiles.tryWrite(backup, Gsons.PRETTY.toJson(root))) return Transfer.FAILED;
        root = next;
        AdvancedMapSettings.reload();
        MiniMapConfig.reload();
        for (Extension e : EXTENSIONS) e.loaded(root);
        sync();
        save();
        return Transfer.DONE;
    }

    /** Puts back the settings the last import (or restore) replaced; the ones now in use become the new {@link #BEFORE_IMPORT}. */
    public static Transfer restoreBeforeImport() {
        if (file == null) return Transfer.FAILED;
        return importFrom(new File(file.getParentFile(), BEFORE_IMPORT));
    }

    /** Whether there is a copy to restore. */
    public static boolean canRestore() {
        return file != null && new File(file.getParentFile(), BEFORE_IMPORT).isFile();
    }

    /** Set a boolean (used by the HUD settings page), persist and re-sync. */
    public static void setBool(String cat, String key, boolean v) {
        cat(cat).addProperty(key, v);
        save();
        sync();
    }

    /** Sets a typed setting (clamped), persists and re-syncs: the typed form of the {@code setBool/setInt} calls. */
    public static <T> void update(Setting<T> setting, T v) {
        setting.set(v);
        save();
        sync();
    }

    /** Raw int with a default, written back if missing (HUD offsets, learned timings). */
    public static int getInt(String cat, String key, int def) {
        return num(cat, key, def);
    }

    public static void setInt(String cat, String key, int v) {
        cat(cat).addProperty(key, v);
        save();
        sync();
    }

    /** Many booleans in one write (HUD presets). */
    public static void setBools(String cat, Map<String, Boolean> values) {
        for (Map.Entry<String, Boolean> e : values.entrySet()) cat(cat).addProperty(e.getKey(), e.getValue());
        save();
        sync();
    }

    /** Several ints in one write (dragging a HUD element). */
    public static void setInts(String cat, String k1, int v1, String k2, int v2) {
        cat(cat).addProperty(k1, v1);
        cat(cat).addProperty(k2, v2);
        save();
    }

    /** Several ints in one write, and {@code removed} dropped: a HUD offset settled and its unchecked marker cleared. */
    public static void setIntsRemoving(String cat, String k1, int v1, String k2, int v2, String removed) {
        cat(cat).addProperty(k1, v1);
        cat(cat).addProperty(k2, v2);
        cat(cat).remove(removed);
        save();
    }

    /** Whether the category holds the key. */
    public static boolean hasKey(String cat, String key) {
        return cat(cat).has(key);
    }

    /** Raw boolean with a default, written back if missing (hud_layout switches). */
    public static boolean getBool(String cat, String key, boolean def) {
        return bool(cat, key, def);
    }

    /** Raw string with a default, written back if missing (active HUD preset). */
    /** Whether this launch created the config file (a new install), not an existing player's file. */
    public static boolean createdThisLaunch() {
        return createdThisLaunch;
    }

    /** A string value without writing a default: null when the key is absent or not a string. */
    public static @Nullable String peekString(String cat, String key) {
        JsonObject o = cat(cat);
        try {
            return o.has(key) ? o.get(key).getAsString() : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static String getString(String cat, String key, String def) {
        return str(cat, key, def);
    }

    public static void setString(String cat, String key, String v) {
        cat(cat).addProperty(key, v);
        save();
    }

    /** The category's JSON object, or null when the file has none (a read that must not create it). */
    public static @Nullable JsonObject peek(String name) {
        return root.has(name) && root.get(name).isJsonObject() ? root.getAsJsonObject(name) : null;
    }

    /** The category's JSON object, created when missing. */
    public static JsonObject cat(String name) {
        if (!root.has(name) || !root.get(name).isJsonObject()) root.add(name, new JsonObject());
        return root.getAsJsonObject(name);
    }

    /** Stores one map-marker filter switch ({@code map.markers.<key>}: a group id, t1..t5 or ore.<type>) and saves the config. */
    public static void setMapMarker(String key, boolean on) {
        cat("map").addProperty("markers." + key, on);
        save();
    }

    /** Stores one switch of the map section ({@code map.<key>}) and saves the config, without re-reading it (the region button's filters). */
    public static void setMapKey(String key, boolean on) {
        cat("map").addProperty(key, on);
        save();
    }

    /** The stored switch (before module gating) — what the settings page shows. */
    public static boolean raw(String c, String k, boolean d) {
        return bool(c, k, d);
    }

    private static boolean bool(String c, String k, boolean d) {
        JsonObject o = cat(c);
        if (!o.has(k)) o.addProperty(k, d);
        try {
            return o.get(k).getAsBoolean();
        } catch (Exception e) {
            return d;
        }
    }

    private static int num(String c, String k, int d) {
        JsonObject o = cat(c);
        if (!o.has(k)) o.addProperty(k, d);
        try {
            return o.get(k).getAsInt();
        } catch (Exception e) {
            return d;
        }
    }

    private static String str(String c, String k, String d) {
        JsonObject o = cat(c);
        if (!o.has(k)) o.addProperty(k, d);
        try {
            return o.get(k).getAsString();
        } catch (Exception e) {
            return d;
        }
    }

    private CompanionConfig() {}
}
