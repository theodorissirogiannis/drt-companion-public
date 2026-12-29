package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.run.RunRows;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.CaptureRows;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.RoutedWriter;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.feature.capture.dashboard.api.PanelSource;
import com.drtheory.companion.feature.capture.model.RunBadges;
import com.drtheory.companion.platform.run.RunLog;
import com.drtheory.companion.platform.session.Session;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads finished runs (runs.jsonl), the live run, dungeon records (dungeons.jsonl) and user-given run names
 * (run_names.json — kept separate so runs.jsonl stays append-only).
 */
public final class RunStore {

    public static final class Entry {
        public final JsonObject row;
        public final String id;
        public final boolean live;
        /** The archived wipe this run was read from, or null for a run in the live files. */
        public final String archivedIn;

        private final String archivedName;

        public Entry(JsonObject row, boolean live) {
            this(row, live, null, null);
        }

        public Entry(JsonObject row, boolean live, String archivedIn, String archivedName) {
            this.row = row;
            this.live = live;
            this.archivedIn = archivedIn;
            this.archivedName = archivedName;
            this.id = row.has("runId") ? row.get("runId").getAsString() : "?";
        }

        public long startedAt() {
            return row.has("startedAt") ? row.get("startedAt").getAsLong() : 0;
        }
    }

    private static File file(String name) {
        File root = Session.baseDir();
        return DataLayout.ownerOf(name) != null ? DataLayout.live(root, name) : new File(root, name);
    }

    /** Newest first; the live run (if any) on top. Corrupt / truncated lines are skipped. */
    public static List<Entry> load() {
        List<Entry> out = loadFinished();
        RunTracker.Run cur = RunTracker.current();
        if (cur != null) {
            try {
                out.add(
                        0,
                        new Entry(
                                JsonParser.parseString(RunTracker.summary(cur, "in_progress"))
                                        .getAsJsonObject(),
                                true));
            } catch (Exception err) {
                Failures.skipped("RunStore.load", err);
            }
        }
        return out;
    }

    static List<Entry> loadFinished() {
        List<Entry> out = new ArrayList<>();
        JsonObject deleted = readObject(file("deleted_runs.json"));
        for (JsonObject o : CaptureRows.read(file("runs.jsonl").toPath())) {
            if ("run_summary".equals(str(o, "event")) && !deleted.has(str(o, "runId"))) out.add(new Entry(o, false));
        }
        Collections.sort(out, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return Long.compare(b.startedAt(), a.startedAt());
            }
        });
        return out;
    }

    /** Reads each dungeon file once for the past-key list, including the legacy shared log. */
    static List<RunLog.DungeonEntry> dungeonHistory() {
        if (Session.baseDir() == null) return List.of();
        Map<String, List<JsonObject>> legacy = new HashMap<>();
        for (JsonObject row : CaptureRows.read(file("dungeons.jsonl").toPath())) {
            String id = str(row, "run");
            if (id != null) legacy.computeIfAbsent(id, key -> new ArrayList<>()).add(row);
        }
        List<RunLog.DungeonEntry> history = new ArrayList<>();
        for (Entry entry : loadFinished()) {
            List<JsonObject> rows = CaptureRows.read(new File(file("runs/" + entry.id), "dungeons.jsonl").toPath());
            for (JsonObject row : rows) history.add(new RunLog.DungeonEntry(entry.startedAt(), row));
            for (JsonObject row : legacy.getOrDefault(entry.id, List.of()))
                history.add(new RunLog.DungeonEntry(entry.startedAt(), row));
        }
        return history;
    }

    /**
     * The runs of an archived wipe, newest first, read from {@code archive/<wipe>/} (its own {@code deleted_runs.json} hides the runs
     * deleted before it was archived). Their folders are found in the archive from then on ({@link #runDir}).
     */
    public static List<Entry> loadArchived(String wipeId) {
        File dir = Session.baseDir();
        List<Entry> out = new ArrayList<>();
        if (dir == null) return out;
        JsonObject deleted = readObject(ArchiveView.file(dir, wipeId, "deleted_runs.json"));
        JsonObject names = readObject(ArchiveView.file(dir, wipeId, "run_names.json"));
        for (JsonObject o :
                CaptureRows.read(ArchiveView.file(dir, wipeId, "runs.jsonl").toPath())) {
            String id = str(o, "runId");
            if (!"run_summary".equals(str(o, "event")) || deleted.has(id)) continue;
            String name = names.has(id) && names.get(id).isJsonPrimitive()
                    ? names.get(id).getAsString()
                    : null;
            out.add(new Entry(o, false, wipeId, name));
            ARCHIVED.put(id, wipeId);
        }
        out.sort((a, b) -> Long.compare(b.startedAt(), a.startedAt()));
        return out;
    }

    /** Run id to the archived wipe it was loaded from, so its files are read from the archive. */
    private static final Map<String, String> ARCHIVED = new ConcurrentHashMap<>();

    private record BinScope(String player, boolean testShard) {}

    private static final Map<BinScope, java.util.concurrent.CompletableFuture<DungeonBinReplay>> BIN_REPLAY =
            new HashMap<>();

    public static List<JsonObject> dungeonsFor(String runId) {
        if (ARCHIVED.containsKey(runId) || Session.baseDir() == null) return rowsFor(runId, "dungeons.jsonl");
        return rowsFor(runId, "dungeons.jsonl").stream().map(RunStore::withBin).toList();
    }

    private static JsonObject withBin(JsonObject row) {
        String player = str(row, "player");
        if (player == null) return row;
        BinScope scope = new BinScope(player, RunHistory.shardMatches(row, true));
        File capture = DataLayout.live(Session.baseDir(), "runs.jsonl").getParentFile();
        var index = BIN_REPLAY.computeIfAbsent(
                scope,
                key -> java.util.concurrent.CompletableFuture.supplyAsync(() -> DungeonBinReplay.load(
                        RunHistory.runFolders(capture), key.player(), Long.MAX_VALUE, key.testShard())));
        DungeonBinReplay ready = index.getNow(null);
        return ready == null ? row : ready.enrich(row);
    }

    /** kills.jsonl rows of one run (a mob's death with its name, level, tier and time {@code t}). */
    public static List<JsonObject> killsFor(String runId) {
        return rowsFor(runId, "kills.jsonl");
    }

    /** Badges of runs whose summary has none (from before 3.1.2), computed once on first listing. */
    private static final Map<String, RunBadges> BADGES = new ConcurrentHashMap<>();

    /** The icons of the run's row: the summary's {@code badges}, else computed from its counters and {@code drops.jsonl} once per session. */
    public static RunBadges badges(Entry e) {
        RunBadges kept = RunBadges.read(e.row);
        if (kept != null) return kept;
        return BADGES.computeIfAbsent(e.id, id -> RunBadges.compute(e.row, dropsFor(id)));
    }

    /** drops.jsonl rows of one run (gear exactly as it dropped). */
    public static List<JsonObject> dropsFor(String runId) {
        return rowsFor(runId, "drops.jsonl");
    }

    /** events.jsonl rows of one run with this event name ("gateway_result", "rift_titan" …). */
    public static List<JsonObject> eventsFor(String runId, String event) {
        List<JsonObject> out = new ArrayList<>();
        for (JsonObject o : rowsFor(runId, "events.jsonl")) if (event.equals(str(o, "event"))) out.add(o);
        return out;
    }

    /** Altar rituals of one run (events.jsonl "altar" rows): offered items, outcome, reward, particles. */
    public static List<JsonObject> altarsFor(String runId) {
        List<JsonObject> out = new ArrayList<>();
        for (JsonObject o : rowsFor(runId, "events.jsonl")) if ("altar".equals(str(o, "event"))) out.add(o);
        return out;
    }

    /** Per-run file reads, cached until the run history is reopened (the screen asks every frame). */
    private static final Map<String, List<JsonObject>> CACHE = new HashMap<>();

    /** Run folder sizes, cached with the file reads. */
    private static final Map<String, Long> FOLDER_BYTES = new HashMap<>();

    public static void collectionBinChanged() {
        BIN_REPLAY.clear();
    }

    public static void clearCache() {
        CACHE.clear();
        collectionBinChanged();
        FOLDER_BYTES.clear();
        ARCHIVED.clear(); // an archived run registers again when its group is opened
    }

    /** The run's own file (runs/<id>/<name>), plus matching rows of the old shared file from before the split. */
    private static List<JsonObject> rowsFor(String runId, String name) {
        String key = runId + "|" + name;
        List<JsonObject> hit = CACHE.get(key);
        if (hit != null) return hit;
        List<JsonObject> out = new ArrayList<>(CaptureRows.read(new File(runDir(runId), name).toPath()));
        for (JsonObject o : CaptureRows.read(file(name).toPath())) if (runId.equals(str(o, "run"))) out.add(o);
        CACHE.put(key, out);
        return out;
    }

    // ------------------------------------------------------------------ files on disk

    /** Legacy shared logs written before files were split per run. */
    private static final String[] LEGACY = {
        "items.jsonl",
        "snapshots.jsonl",
        "kills.jsonl",
        "events.jsonl",
        "chat.jsonl",
        "dungeons.jsonl",
        "drops.jsonl",
        "debug"
    };

    public static File runDir(String runId) {
        String wipe = ARCHIVED.get(runId);
        if (wipe != null && Session.baseDir() != null)
            return ArchiveView.file(Session.baseDir(), wipe, "runs/" + runId);
        return file("runs/" + runId);
    }

    public static long sizeOf(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long n = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) n += sizeOf(k);
        return n;
    }

    /** Bytes of the run's data: its own folder + its rows in the legacy shared logs (runs from before the split). */
    public static long runSize(String runId) {
        Long legacy = LEGACY_BYTES.get(runId);
        return FOLDER_BYTES.computeIfAbsent(runId, id -> sizeOf(runDir(id))) + (legacy == null ? 0 : legacy);
    }

    /** Run id → bytes of its rows in the legacy shared logs; filled by a background scan (big files). */
    private static final Map<String, Long> LEGACY_BYTES = new ConcurrentHashMap<>();

    private static volatile boolean legacyScanned = false;
    private static final Pattern RUN_FIELD = Pattern.compile("\"run\":\"([^\"]+)\"");

    /** Lets a test start the scan again (another test may have opened a screen that started it). */
    static void resetLegacyScan() {
        legacyScanned = false;
        LEGACY_BYTES.clear();
    }

    /** Start the legacy scan once per game session (after a clean-up the files are gone and nothing is left to scan). */
    public static void scanLegacyAsync() {
        if (legacyScanned) return;
        legacyScanned = true;
        // The files are resolved here, on the calling thread: the scan thread gets only this immutable list.
        List<File> files = new ArrayList<>();
        for (String name : LEGACY) files.add(file(name));
        List<File> snapshot = List.copyOf(files);
        Thread t = new Thread(
                () -> {
                    for (File f : snapshot) {
                        if (!f.isFile()) continue;
                        Jsonl.each(f.toPath(), line -> {
                            Matcher m = RUN_FIELD.matcher(line);
                            if (m.find()) LEGACY_BYTES.merge(m.group(1), (long) line.length() + 1, Long::sum);
                        });
                    }
                },
                "drt-legacy-size-scan");
        t.setDaemon(true);
        t.start();
    }

    /** Data not owned by any listed run: outside-runs/ (except today's, still being written) + legacy shared logs. */
    public static long otherSize() {
        long n = 0;
        for (File f : cleanupTargets()) n += sizeOf(f);
        return n;
    }

    private static List<File> cleanupTargets() {
        List<File> out = new ArrayList<>();
        File today = Session.dataDir();
        File[] days = file("outside-runs").listFiles();
        if (days != null) for (File d : days) if (!d.equals(today)) out.add(d);
        for (String l : LEGACY) {
            if (l.equals("debug")) {
                // debug/ now holds the session folders (own list in HUD settings); only the loose files of the old
                // shared debug log (pre per-run split) are legacy.
                File[] loose = file("debug").listFiles(File::isFile);
                if (loose != null) Collections.addAll(out, loose);
            } else if (file(l).exists()) out.add(file(l));
        }
        return out;
    }

    /** Delete a finished run: its folder and its entry in the list (runs.jsonl stays append-only; ids are hidden). */
    public static void delete(String runId) {
        File dir = runDir(runId);
        for (RoutedWriter w : Session.routedWriters()) w.releaseIfIn(dir);
        deleteTree(dir);
        JsonObject deleted = readObject(file("deleted_runs.json"));
        deleted.addProperty(runId, System.currentTimeMillis());
        writeObject(file("deleted_runs.json"), deleted);
        JsonObject names = names();
        if (names.has(runId)) rename(runId, null);
    }

    /** Delete outside-run logs (older days) and the legacy shared logs. Returns bytes freed. */
    public static long cleanUp() {
        LEGACY_BYTES.clear();
        long freed = 0;
        for (File f : cleanupTargets()) {
            freed += sizeOf(f);
            deleteTree(f);
        }
        return freed;
    }

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }

    /** "3.4 MB", "820 KB", "12 B". */
    public static String human(long bytes) {
        return com.drtheory.companion.core.text.ByteSize.human(bytes);
    }

    /** The object in the file (a byte that is not UTF-8 reads as U+FFFD, as it always did); empty when there is none, and when it is not JSON (kept as {@code .bad-<epoch>}). */
    private static JsonObject readObject(File f) {
        return AtomicFiles.loadLenient(f, text -> JsonParser.parseString(text).getAsJsonObject(), JsonObject::new);
    }

    private static void writeObject(File f, JsonObject o) {
        AtomicFiles.tryWrite(f, Gsons.PRETTY.toJson(o));
    }

    public static String nameOf(Entry e) {
        if (e.archivedIn != null) {
            if (e.archivedName != null) return e.archivedName;
            return "Run #" + (e.row.has("runNumber") ? e.row.get("runNumber").getAsInt() : 0);
        }
        JsonObject names = names();
        if (names.has(e.id)) return names.get(e.id).getAsString();
        return "Run #" + (e.row.has("runNumber") ? e.row.get("runNumber").getAsInt() : 0);
    }

    /** The name given to a run (by the user or "<dungeon> #n"), null when it has none. */
    public static String customName(String runId) {
        JsonObject n = names();
        return n.has(runId) && n.get(runId).isJsonPrimitive() ? n.get(runId).getAsString() : null;
    }

    public static boolean hasCustomName(Entry e) {
        if (e.archivedIn != null) return e.archivedName != null;
        return names().has(e.id);
    }

    public static void rename(String runId, String name) {
        JsonObject names = names();
        boolean remove = name == null || name.trim().isEmpty();
        if (remove && !names.has(runId)) return;
        if (remove) names.remove(runId);
        else names.addProperty(runId, name.trim());
        AtomicFiles.tryWrite(file("run_names.json"), Gsons.PRETTY.toJson(names));
    }

    /** Every run name given (by the user or automatically), for numbering "<dungeon> #n". */
    public static List<String> runNames() {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : names().entrySet()) {
            if (e.getValue().isJsonPrimitive()) out.add(e.getValue().getAsString());
        }
        return out;
    }

    /** The names file, empty when there is none, and when it cannot be read (kept as {@code run_names.json.bad-<epoch>}). */
    private static JsonObject names() {
        return readObject(file("run_names.json"));
    }

    public static String str(JsonObject o, String k) {
        return RunRows.str(o, k);
    }

    /** counters[cat][key] as a long (0 when missing). */
    public static long c(JsonObject row, String cat, String key) {
        return RunRows.c(row, cat, key);
    }

    /** A finished run's counters as a StatPanel source (same numbers the HUD showed). */
    public static PanelSource source(final JsonObject row) {
        return new PanelSource() {
            @Override
            public long get(String cat, String key) {
                return c(row, cat, key);
            }

            @Override
            public long total(String cat) {
                long t = 0;
                for (Long v : map(cat).values()) t += v;
                return t;
            }

            @Override
            public Map<String, Long> map(String cat) {
                return all(row, cat);
            }
        };
    }

    /** Every entry of counters[cat] (including "_" keys), as the live Counters.map does. */
    static Map<String, Long> all(JsonObject row, String cat) {
        Map<String, Long> out = new TreeMap<>();
        try {
            JsonObject cs = row.getAsJsonObject("counters").getAsJsonObject(cat);
            if (cs != null)
                for (Map.Entry<String, JsonElement> e : cs.entrySet())
                    out.put(e.getKey(), e.getValue().getAsLong());
        } catch (Exception err) {
            Failures.skipped("RunStore.all", err);
        }
        return out;
    }

    /** Non-zero entries of counters[cat], biggest first, keys starting with "_" skipped. */
    static List<Map.Entry<String, Long>> nonZero(JsonObject row, String cat) {
        return RunRows.nonZero(row, cat);
    }

    private RunStore() {}
}
