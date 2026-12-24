package com.drtheory.companion.core.wipe;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Moves the rows of a wipe out of the live files into {@code archive/<wipe>/} and back. The rows, the side files and the folders
 * that belong to them ({@link Kind}) move together, and every step is safe to stop at (a crash, a failed write, the game closed):
 *
 * <p><b>Archive.</b> (1) the journal {@code archive-move.json} is written with state {@code copying}; (2) each file's moved rows are
 * written to {@code archive/<wipe>/<file>.part} and read back, and must equal what was selected; (3) state {@code copied}; (4) each
 * live file is rewritten without exactly the lines of its part file (so doing it twice changes nothing, and a row appended meanwhile
 * stays), the run folders are renamed into the archive; (5) state {@code removed}; (6) each part file is renamed to its final name,
 * {@code wipes.json} records the wipe as archived, and the journal is deleted. Until step 3 nothing live has changed, so a move that
 * stops before it is rolled back (the parts and the journal are deleted); from step 3 on it is finished.
 *
 * <p><b>Restore.</b> (1) journal with state {@code merging}; (2) each live file is rewritten with the archived rows merged in by
 * time, skipping a row that is already there (so doing it twice adds nothing), and checked; (3) state {@code merged}; (4) the run
 * folders are renamed back, the archive files are deleted, {@code wipes.json} is cleared and the journal deleted. The archive is
 * never touched before the live files hold every row, so a restore that stops is always finished.
 *
 * <p>{@link #recover} runs at launch (and before every move) and does whichever applies. A file that cannot be read whole (a byte
 * that is not UTF-8) makes the move refuse before it starts, so a row is never dropped for being unreadable.
 */
public final class WipeMove {

    public static final String JOURNAL = "archive-move.json";
    public static final String ARCHIVE = "archive";
    public static final Schema SCHEMA = Schema.of(1);
    private static final String PART = ".part";
    /** One move at a time in this process, however many screens ask. */
    private static final Object ONE = new Object();

    /** Called at every named step; tests make it throw to stop the move there. */
    @FunctionalInterface
    public interface Hook {
        void at(String point);
    }

    public record Outcome(boolean ok, String message) {
        static Outcome ok(String m) {
            return new Outcome(true, m);
        }

        static Outcome fail(String m) {
            return new Outcome(false, m);
        }
    }

    private final File dir;
    private final ZoneId zone;
    private final Hook hook;
    private final Consumer<File> beforeFolderMove;

    /**
     * @param beforeFolderMove told which run folder is about to be renamed, so a writer that still has a file open in it lets go
     */
    public WipeMove(File dir, ZoneId zone, Hook hook, Consumer<File> beforeFolderMove) {
        this.dir = dir;
        this.zone = zone;
        this.hook = hook;
        this.beforeFolderMove = beforeFolderMove;
    }

    public WipeMove(File dir, ZoneId zone) {
        this(dir, zone, p -> {}, f -> {});
    }

    /** Every module folder's {@code archive/<wipe>} folder of the lists a wipe moves. */
    private List<File> archiveDirs(String wipeId) {
        List<File> out = new ArrayList<>();
        for (String o : DataLayout.archiveOwners()) out.add(DataLayout.archiveDir(dir, o, wipeId));
        return out;
    }

    private File live(String name) {
        return DataLayout.live(dir, name);
    }

    private File arch(String wipeId, String name) {
        return DataLayout.archived(dir, wipeId, name);
    }

    private File journalFile() {
        return DataLayout.live(dir, JOURNAL);
    }

    /** True when a move was interrupted and {@link #recover} has something to do. */
    public boolean pending() {
        return journalFile().isFile();
    }

    // ------------------------------------------------------------------ archive

    /** Moves the rows before the wipe's date, back to the previous wipe's date, out of the live files. {@code now} is recorded as when. */
    public Outcome archive(String wipeId, long now) {
        synchronized (ONE) {
            Outcome rec = recover();
            if (!rec.ok()) return rec;
            List<Wipe> all = Wipes.read(dir);
            Wipe w = Wipes.find(all, wipeId);
            if (w == null) return Outcome.fail("Unknown wipe");
            if (w.isArchived()) return Outcome.fail("\"" + w.name() + "\" is already archived");
            for (File t : archiveDirs(wipeId)) {
                String[] there = t.list();
                if (there != null && there.length > 0) return Outcome.fail("archive/" + wipeId + " is not empty");
            }
            long[] range = Wipes.range(all, w, zone);
            try {
                List<Plan> plans = plan(range[0], range[1]);
                JsonObject j = SCHEMA.header();
                j.addProperty("op", "archive");
                j.addProperty("state", "copying");
                j.addProperty("wipe", wipeId);
                j.addProperty("at", now);
                if (range[0] != Wipe.Archived.NO_BOUND) j.addProperty("from", range[0]);
                j.addProperty("to", range[1]);
                JsonObject counts = new JsonObject();
                Set<String> folders = new java.util.LinkedHashSet<>();
                for (Plan p : plans) {
                    counts.addProperty(p.kind.file(), p.moved.size());
                    folders.addAll(p.folders);
                }
                j.add("counts", counts);
                j.add("folders", strings(folders));
                writeJournal(j);
                hook.at("archive:journal");
                for (Plan p : plans) writeParts(wipeId, p);
                for (Plan p : plans) verifyParts(wipeId, p);
                setState(j, "copied");
                hook.at("archive:copied");
                finishArchive(j);
                return Outcome.ok("Archived \"" + w.name() + "\"");
            } catch (IOException | RuntimeException e) {
                return Outcome.fail("Could not archive: " + e.getMessage());
            }
        }
    }

    private record Plan(Kind kind, List<String> moved, Map<Kind.Side, JsonObject> sideMoved, List<String> folders) {}

    private List<Plan> plan(long from, long to) throws IOException {
        List<Plan> out = new ArrayList<>();
        for (Kind k : Kind.ALL) {
            List<String> keep = new ArrayList<>(), moved = new ArrayList<>();
            for (String line : Jsonl.linesStrict(live(k.file()).toPath())) {
                long t = k.timeOf(line);
                (t >= 0 && t >= from && t < to ? moved : keep).add(line);
            }
            Set<String> ids = new HashSet<>(), keepIds = new HashSet<>();
            for (String l : moved) addId(ids, k.idOf(l));
            for (String l : keep) addId(keepIds, k.idOf(l));
            Map<Kind.Side, JsonObject> sides = new LinkedHashMap<>();
            for (Kind.Side s : k.maps()) {
                JsonObject live = readMap(live(s.file()));
                JsonObject part = new JsonObject();
                for (Map.Entry<String, JsonElement> e : live.entrySet())
                    if (ids.contains(e.getKey()) && !(s.onlyIfUnused() && keepIds.contains(e.getKey())))
                        part.add(e.getKey(), e.getValue());
                sides.put(s, part);
            }
            List<String> folders = new ArrayList<>();
            if (k.folder() != null)
                for (String id : ids) if (safeName(id) && new File(live(k.folder()), id).isDirectory()) folders.add(id);
            folders.sort(null);
            out.add(new Plan(k, moved, sides, folders));
        }
        return out;
    }

    private static void addId(Set<String> into, String id) {
        if (id != null) into.add(id);
    }

    private static boolean safeName(String id) {
        return !id.isEmpty() && !id.equals(".") && !id.equals("..") && id.indexOf('/') < 0 && id.indexOf('\\') < 0;
    }

    private void writeParts(String wipe, Plan p) throws IOException {
        if (!p.moved.isEmpty()) {
            AtomicFiles.writeLines(arch(wipe, p.kind.file() + PART), p.moved);
            hook.at("archive:part:" + p.kind.file());
        }
        for (Map.Entry<Kind.Side, JsonObject> e : p.sideMoved.entrySet()) {
            if (e.getValue().size() == 0) continue;
            AtomicFiles.write(arch(wipe, e.getKey().file() + PART), text(e.getKey(), e.getValue()));
            hook.at("archive:part:" + e.getKey().file());
        }
    }

    private void verifyParts(String wipe, Plan p) throws IOException {
        if (!p.moved.isEmpty()) {
            List<String> back =
                    Jsonl.linesStrict(arch(wipe, p.kind.file() + PART).toPath());
            if (!back.equals(p.moved)) throw new IOException(p.kind.file() + ": the copy does not match");
        }
        for (Map.Entry<Kind.Side, JsonObject> e : p.sideMoved.entrySet()) {
            if (e.getValue().size() == 0) continue;
            if (!readMap(arch(wipe, e.getKey().file() + PART)).equals(e.getValue()))
                throw new IOException(e.getKey().file() + ": the copy does not match");
        }
    }

    /** Steps 4 to 6, from a journal in state {@code copied}; also what recovery does. */
    private void finishArchive(JsonObject j) throws IOException {
        String id = j.get("wipe").getAsString();
        if (state(j).equals("copied")) {
            for (Kind k : Kind.ALL) {
                File part = arch(id, k.file() + PART);
                if (part.isFile()) {
                    removeLines(live(k.file()), new HashSet<>(Jsonl.linesStrict(part.toPath())));
                    hook.at("archive:live:" + k.file());
                }
                for (Kind.Side s : k.maps()) {
                    File sp = arch(id, s.file() + PART);
                    if (!sp.isFile()) continue;
                    JsonObject live = readMap(live(s.file()));
                    for (String key : readMap(sp).keySet()) live.remove(key);
                    AtomicFiles.write(live(s.file()), text(s, live));
                    hook.at("archive:live:" + s.file());
                }
                if (k.folder() != null)
                    for (JsonElement f : j.getAsJsonArray("folders")) {
                        String name = f.getAsString();
                        moveFolder(new File(live(k.folder()), name), new File(arch(id, k.folder()), name));
                        hook.at("archive:folder:" + name);
                    }
            }
            setState(j, "removed");
            hook.at("archive:removed");
        }
        for (Kind k : Kind.ALL) {
            rename(id, k.file());
            for (Kind.Side s : k.maps()) rename(id, s.file());
        }
        for (File t : archiveDirs(id)) Files.createDirectories(t.toPath());
        JsonObject c = j.getAsJsonObject("counts");
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : c.entrySet())
            counts.put(e.getKey(), e.getValue().getAsInt());
        Wipes.setArchived(
                dir,
                id,
                new Wipe.Archived(
                        j.get("at").getAsLong(),
                        j.has("from") ? j.get("from").getAsLong() : Wipe.Archived.NO_BOUND,
                        j.get("to").getAsLong(),
                        counts));
        hook.at("archive:wipes");
        Files.deleteIfExists(journalFile().toPath());
    }

    private void rename(String wipe, String name) throws IOException {
        File part = arch(wipe, name + PART);
        if (!part.isFile()) return;
        AtomicFiles.commit(part.toPath(), arch(wipe, name).toPath());
        hook.at("archive:rename:" + name);
    }

    /** Rewrites {@code live} without the lines in {@code gone}; checks that none is left. */
    private void removeLines(File live, Set<String> gone) throws IOException {
        if (!live.isFile()) return;
        Jsonl.rewrite(live, lines -> {
            lines.removeIf(gone::contains);
            return lines;
        });
        for (String l : Jsonl.linesStrict(live.toPath()))
            if (gone.contains(l)) throw new IOException(live.getName() + ": a moved row is still there");
    }

    // ------------------------------------------------------------------ restore

    /** Moves the wipe's archived rows back into the live files, in time order. */
    public Outcome restore(String wipeId) {
        synchronized (ONE) {
            Outcome rec = recover();
            if (!rec.ok()) return rec;
            Wipe w = Wipes.find(Wipes.read(dir), wipeId);
            if (w == null || !w.isArchived()) return Outcome.fail("That wipe is not archived");
            try {
                for (Kind k : Kind.ALL) {
                    Jsonl.linesStrict(arch(wipeId, k.file()).toPath());
                    Jsonl.linesStrict(live(k.file()).toPath());
                    for (Kind.Side s : k.maps()) {
                        readMap(arch(wipeId, s.file()));
                        readMap(live(s.file()));
                    }
                }
                JsonObject j = SCHEMA.header();
                j.addProperty("op", "restore");
                j.addProperty("state", "merging");
                j.addProperty("wipe", wipeId);
                List<String> folders = new ArrayList<>();
                for (Kind k : Kind.ALL)
                    if (k.folder() != null) {
                        String[] kids = arch(wipeId, k.folder()).list();
                        if (kids != null) for (String s : kids) if (!folders.contains(s)) folders.add(s);
                    }
                folders.sort(null);
                j.add("folders", strings(folders));
                writeJournal(j);
                hook.at("restore:journal");
                finishRestore(j);
                return Outcome.ok("Restored \"" + w.name() + "\"");
            } catch (IOException | RuntimeException e) {
                return Outcome.fail("Could not restore: " + e.getMessage());
            }
        }
    }

    private void finishRestore(JsonObject j) throws IOException {
        String id = j.get("wipe").getAsString();
        if (state(j).equals("merging")) {
            for (Kind k : Kind.ALL) {
                List<String> moved = Jsonl.linesStrict(arch(id, k.file()).toPath());
                if (!moved.isEmpty()) {
                    mergeLines(live(k.file()), k, moved);
                    hook.at("restore:rows:" + k.file());
                }
                for (Kind.Side s : k.maps()) {
                    File sf = arch(id, s.file());
                    if (!sf.isFile()) continue;
                    JsonObject live = readMap(live(s.file()));
                    for (Map.Entry<String, JsonElement> e : readMap(sf).entrySet()) {
                        JsonElement have = live.get(e.getKey());
                        if (have == null || (s.maxMerge() && e.getValue().getAsLong() > have.getAsLong()))
                            live.add(e.getKey(), e.getValue());
                    }
                    AtomicFiles.write(live(s.file()), text(s, live));
                    hook.at("restore:map:" + s.file());
                }
            }
            setState(j, "merged");
            hook.at("restore:merged");
        }
        for (Kind k : Kind.ALL) {
            if (k.folder() != null)
                for (JsonElement f : j.getAsJsonArray("folders")) {
                    String name = f.getAsString();
                    moveFolder(new File(arch(id, k.folder()), name), new File(live(k.folder()), name));
                    hook.at("restore:folder:" + name);
                }
        }
        for (Kind k : Kind.ALL) {
            Files.deleteIfExists(arch(id, k.file()).toPath());
            for (Kind.Side s : k.maps()) Files.deleteIfExists(arch(id, s.file()).toPath());
        }
        hook.at("restore:emptied");
        for (File from : archiveDirs(id)) {
            deleteEmptyDirs(from);
            File parent = from.getParentFile();
            String[] left = parent.list();
            if (left != null && left.length == 0) Files.delete(parent.toPath());
        }
        Wipes.setArchived(dir, id, null);
        hook.at("restore:wipes");
        Files.deleteIfExists(journalFile().toPath());
    }

    /** Puts {@code moved} into {@code live} by time; a line that is already there (counting duplicates) is not added again, so a repeat adds nothing. */
    private void mergeLines(File live, Kind kind, List<String> moved) throws IOException {
        Path p = live.toPath();
        synchronized (Jsonl.lockFor(p)) {
            List<String> lines = Jsonl.linesStrict(p);
            List<String> merged = merge(kind, lines, moved);
            if (!merged.equals(lines)) AtomicFiles.writeLines(live, merged);
            Map<String, Integer> have = new HashMap<>();
            for (String l : Jsonl.linesStrict(p)) have.merge(l, 1, Integer::sum);
            for (String l : moved)
                if (have.merge(l, -1, Integer::sum) < 0) throw new IOException(live.getName() + ": a row is missing");
        }
    }

    /** {@code live} with the lines of {@code moved} added in time order (stable); lines without a time stay where they are. */
    static List<String> merge(Kind kind, List<String> live, List<String> moved) {
        Map<String, Integer> have = new HashMap<>();
        for (String l : live) have.merge(l, 1, Integer::sum);
        List<String> add = new ArrayList<>();
        for (String m : moved) {
            Integer c = have.get(m);
            if (c != null && c > 0) have.put(m, c - 1);
            else add.add(m);
        }
        add.sort(Comparator.comparingLong(kind::timeOf));
        List<String> out = new ArrayList<>(live.size() + add.size());
        int i = 0;
        for (String l : live) {
            long t = kind.timeOf(l);
            if (t >= 0) while (i < add.size() && kind.timeOf(add.get(i)) < t) out.add(add.get(i++));
            out.add(l);
        }
        while (i < add.size()) out.add(add.get(i++));
        return out;
    }

    // ------------------------------------------------------------------ recovery

    /** Finishes or rolls back a move that was interrupted; nothing to do (and ok) when there is none. */
    public Outcome recover() {
        synchronized (ONE) {
            File jf = journalFile();
            if (!jf.isFile()) return Outcome.ok("");
            JsonObject j = AtomicFiles.load(jf, t -> JsonParser.parseString(t).getAsJsonObject(), JsonObject::new);
            try {
                if (!j.has("op") || !j.has("wipe") || !j.has("state"))
                    return Outcome.fail("archive-move.json is unreadable");
                String op = j.get("op").getAsString();
                if (op.equals("archive") && state(j).equals("copying")) {
                    rollBackArchive(j);
                    return Outcome.ok("An unfinished archive was rolled back");
                }
                if (op.equals("archive")) finishArchive(j);
                else finishRestore(j);
                return Outcome.ok("An unfinished " + op + " was finished");
            } catch (IOException | RuntimeException e) {
                return Outcome.fail("Could not finish the interrupted move: " + e.getMessage());
            }
        }
    }

    private void rollBackArchive(JsonObject j) throws IOException {
        for (File target : archiveDirs(j.get("wipe").getAsString())) {
            File[] kids = target.listFiles();
            if (kids != null) for (File f : kids) if (f.getName().endsWith(PART)) Files.deleteIfExists(f.toPath());
            deleteEmptyDirs(target);
        }
        Files.deleteIfExists(journalFile().toPath());
    }

    // ------------------------------------------------------------------ helpers

    private static String state(JsonObject j) {
        return j.get("state").getAsString();
    }

    private void setState(JsonObject j, String state) throws IOException {
        j.addProperty("state", state);
        writeJournal(j);
    }

    private void writeJournal(JsonObject j) throws IOException {
        AtomicFiles.write(journalFile(), Gsons.PRETTY.toJson(j));
    }

    private static JsonArray strings(Iterable<String> it) {
        JsonArray a = new JsonArray();
        for (String s : it) a.add(s);
        return a;
    }

    private static String text(Kind.Side s, JsonObject o) {
        return s.pretty() ? Gsons.PRETTY.toJson(o) : o.toString();
    }

    /** The object in a map file; empty when there is none; throws when it is not an object or has a malformed byte. */
    private static JsonObject readMap(File f) throws IOException {
        if (!f.isFile()) return new JsonObject();
        String text = StandardCharsets.UTF_8
                .newDecoder()
                .decode(java.nio.ByteBuffer.wrap(Files.readAllBytes(f.toPath())))
                .toString();
        try {
            return JsonParser.parseString(text).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException(f.getName() + " is not a JSON object");
        }
    }

    private void moveFolder(File from, File to) throws IOException {
        if (!from.isDirectory() || to.exists()) return;
        beforeFolderMove.accept(from);
        Files.createDirectories(to.toPath().getParent());
        try {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(from.toPath(), to.toPath());
        }
    }

    /** Deletes the folder and the folders in it that are empty; a folder that still has a file is left. */
    private static void deleteEmptyDirs(File d) throws IOException {
        if (!d.isDirectory()) return;
        File[] kids = d.listFiles(File::isDirectory);
        if (kids != null) for (File k : kids) deleteEmptyDirs(k);
        try (Stream<Path> s = Files.list(d.toPath())) {
            if (s.findAny().isEmpty()) Files.delete(d.toPath());
        }
    }
}
