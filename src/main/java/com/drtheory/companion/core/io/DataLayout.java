package com.drtheory.companion.core.io;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Where every file of the data folder lives since 3.2.0: in the folder of the module that owns it
 * ({@code drt-companion/<module>/...}), the base files in {@code drt-companion/core/}. Before 3.2.0 the files sat at the
 * root, in {@code state/}, {@code runs/}, {@code outside-runs/}, {@code archive/<wipe>/} and {@code chat/}. This table is the one
 * place that knows both: the writers and readers use {@link #live}, {@link #archived} and {@link #stateDir}, and the
 * {@code core/data-layout} migration step uses {@link #target}.
 *
 * <p>Kept where they were: {@code upgrade.json} (the migration framework's own record, in the data root), {@code debug/},
 * {@code map/}, {@code core/} and {@code chat/} (the chat history, a top-level folder of its own: the 3.2.0 test jars
 * had it in {@code hud/chat/}, the {@code core/chat-folder} step moves it back).
 */
public final class DataLayout {

    public static final String CORE = "core";
    /** The chat history folder: top-level, not a module's. */
    public static final String CHAT = "chat";

    public static final String CAPTURE = "capture";
    public static final String MAP = "map";
    public static final String HUD = "hud";
    public static final String AUGMENT = "augment";
    public static final String ORBING = "orbing";
    public static final String SHOPPING = "shopping";
    public static final String PROTECTION = "protection";
    public static final String QOL = "qol";
    public static final String DRY = "dry";
    public static final String STATISTICS = "statistics";
    public static final String COMBAT = "combat";
    public static final String DUNGEON = "dungeon";

    /** The framework's own record: stays in the data root. */
    public static final String UPGRADE_FILE = "upgrade.json";

    /** The note left in the data root and in each old folder the move emptied. */
    public static final String MOVED_MARKER = "MOVED-TO-3.2.0.txt";

    public static final String ARCHIVE = "archive";
    public static final String STATE = "state";

    /** A file of the old data root to the module that owns it. */
    private static final Map<String, String> ROOT = new LinkedHashMap<>();
    /** A file of the old {@code state/} to the module that owns it. */
    private static final Map<String, String> STATE_FILES = new LinkedHashMap<>();
    /** A folder of the old data root to the module that owns it (moved whole). */
    private static final Map<String, String> FOLDERS = new LinkedHashMap<>();

    static {
        for (String f : List.of(
                "wipes.json",
                "archive-move.json",
                "session.jsonl",
                "nbt_keys.json",
                "migrations.json",
                "wiki-elites.json")) ROOT.put(f, CORE);
        for (String f : List.of(
                "runs.jsonl",
                "run_current.json",
                "run_names.json",
                "deleted_runs.json",
                "upgrades.jsonl",
                "profile.jsonl",
                "finds.json")) ROOT.put(f, CAPTURE);
        ROOT.put("waypoints.json", MAP);
        ROOT.put("augments.jsonl", AUGMENT);
        ROOT.put("orbing.jsonl", ORBING);
        for (String f : List.of(
                "shops.jsonl",
                "shop_trades.jsonl",
                "shops_seen.json",
                "shop_places.json",
                "shops_ignored.json",
                "shop_flags.json",
                "shop_markers.json")) ROOT.put(f, SHOPPING);
        ROOT.put("protected.json", PROTECTION);
        ROOT.put("tierlock.json", HUD);
        ROOT.put("headhunter.json", HUD);
        ROOT.put("deaths.json", QOL);
        ROOT.put("dry.json", DRY);
        ROOT.put("statistics.json", STATISTICS);
        ROOT.put("combat.jsonl", COMBAT);
        ROOT.put("keys.json", DUNGEON);
        ROOT.put("storage.json", DUNGEON);

        for (String f :
                List.of("trinkets", "trinket-buffs", "fish-buffs", "cooldowns", "crossbows", "hearth", "player"))
            STATE_FILES.put(f + ".json", CORE);
        STATE_FILES.put("joined-events.json", HUD);
        STATE_FILES.put("augment-costs.json", AUGMENT);
        STATE_FILES.put("orbing.json", ORBING);
        STATE_FILES.put("named-elites.json", MAP);
        STATE_FILES.put("refinery.json", HUD);
        STATE_FILES.put("chat-channel.json", HUD);

        FOLDERS.put("runs", CAPTURE);
        FOLDERS.put("outside-runs", CAPTURE);
    }

    private DataLayout() {}

    /** The module folders that can hold an {@code archive/<wipe>/} (the lists a wipe moves). */
    public static List<String> archiveOwners() {
        return List.of(CAPTURE, AUGMENT, ORBING, SHOPPING);
    }

    /** Every module folder name the layout uses, for code that visits all of them. */
    public static Set<String> owners() {
        Set<String> out = new java.util.TreeSet<>(ROOT.values());
        out.addAll(STATE_FILES.values());
        out.addAll(FOLDERS.values());
        out.add(CHAT);
        return out;
    }

    /** The old root files, by name, with their owner. */
    public static Map<String, String> rootFiles() {
        return java.util.Collections.unmodifiableMap(ROOT);
    }

    /** The old {@code state/} files, by name, with their owner. */
    public static Map<String, String> stateFiles() {
        return java.util.Collections.unmodifiableMap(STATE_FILES);
    }

    /** The old root folders that move whole, with their owner. */
    public static Map<String, String> folders() {
        return java.util.Collections.unmodifiableMap(FOLDERS);
    }

    private static final Pattern BASE = Pattern.compile("^(.*?\\.(?:jsonl?|txt|bin))(\\..*)?$");

    /** The name without a copy suffix ({@code .gz}, {@code .part}, {@code .bad-<epoch>}, {@code .v2.bak}): {@code shops.jsonl.gz} is {@code shops.jsonl}. */
    static String baseName(String name) {
        Matcher m = BASE.matcher(name);
        return m.matches() ? m.group(1) : name;
    }

    /**
     * The module that owns the old-root name {@code rel} ({@code runs.jsonl}, {@code runs/<id>}, {@code shops_seen.json.part}): by its first
     * segment for a folder, by its base name for a file. Null for a name the layout does not know.
     */
    public static @Nullable String ownerOf(String rel) {
        int slash = rel.indexOf('/');
        if (slash >= 0) return FOLDERS.get(rel.substring(0, slash));
        if (FOLDERS.containsKey(rel)) return FOLDERS.get(rel);
        String o = ROOT.get(rel);
        return o != null ? o : ROOT.get(baseName(rel));
    }

    /** A module's folder under {@code root}. */
    public static File dir(File root, String owner) {
        return new File(root, owner);
    }

    /** The folder of the base files, {@code <root>/core}. */
    public static File coreDir(File root) {
        return dir(root, CORE);
    }

    /** The live place of the old-root name {@code rel}: {@code <root>/<owner>/<rel>}. */
    public static File live(File root, String rel) {
        String owner = ownerOf(rel);
        if (owner == null) throw new IllegalArgumentException("no owner for " + rel);
        return new File(dir(root, owner), rel);
    }

    /** The archived place of the old-root name {@code rel} in wipe {@code wipeId}: {@code <root>/<owner>/archive/<wipe>/<rel>}. */
    public static File archived(File root, String wipeId, String rel) {
        return new File(archiveDir(root, ownerOf(rel), wipeId), rel);
    }

    /** {@code <root>/<owner>/archive/<wipe>}. */
    public static File archiveDir(File root, String owner, String wipeId) {
        return new File(new File(dir(root, owner), ARCHIVE), wipeId);
    }

    /** The folder of a module's state files, {@code <root>/<owner>/state}. */
    public static File stateDir(File root, String owner) {
        return new File(dir(root, owner), STATE);
    }

    /** The module that owns the old {@code state/<name>}. */
    public static String stateOwner(String fileName) {
        String o = STATE_FILES.get(fileName);
        return o == null ? CORE : o;
    }

    /**
     * Where an old path (relative to the data root, {@code /}-separated) goes, relative to the data root; null when it stays or the
     * layout does not know it. Used by the migration step only.
     */
    public static @Nullable String target(String oldRel) {
        int slash = oldRel.indexOf('/');
        String first = slash < 0 ? oldRel : oldRel.substring(0, slash);
        String rest = slash < 0 ? "" : oldRel.substring(slash + 1);
        if (oldRel.equals(UPGRADE_FILE) || oldRel.equals(MOVED_MARKER)) return null;
        switch (first) {
            case "debug", "map", CORE, CHAT -> {
                return null;
            }
            case STATE -> {
                String o = STATE_FILES.get(baseName(rest));
                return o == null || rest.isEmpty() ? null : o + "/" + STATE + "/" + rest;
            }
            case ARCHIVE -> {
                int s2 = rest.indexOf('/');
                if (s2 < 0) return null;
                String wipe = rest.substring(0, s2);
                String name = rest.substring(s2 + 1);
                String o = ownerOf(name);
                return o == null ? null : o + "/" + ARCHIVE + "/" + wipe + "/" + name;
            }
            default -> {
                if (slash < 0 && !FOLDERS.containsKey(first)) {
                    String o = ownerOf(first);
                    return o == null ? null : o + "/" + first;
                }
                String o = FOLDERS.get(first);
                return o == null ? null : o + "/" + oldRel;
            }
        }
    }
}
