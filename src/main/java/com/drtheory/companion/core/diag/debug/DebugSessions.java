package com.drtheory.companion.core.diag.debug;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.JsonlWriter;
import com.drtheory.companion.core.io.Schema;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Debug sessions: one folder {@code <root>/<yyyy-MM-dd_HH-mm-ss>/} per stretch of debug capture, independent of farming
 * runs (a run starting or ending never changes where debug rows go; rows keep their {@code run} field to be matched
 * later). A session holds its jsonl files plus a {@code session.json} (start, end, server, player, mod version).
 * Free of Minecraft classes — the clock and the metadata come in through small interfaces — so the lifecycle and the
 * folder naming are unit-tested.
 */
public final class DebugSessions {

    /** {@code session.json}: version 1; files from before the version have none and read as version 0 with the same content. */
    public static final Schema SCHEMA = Schema.of(1);

    /** Facts written to session.json when a session starts. */
    public interface Meta {
        String server();

        String player();

        String modVersion();
    }

    /** A listed session folder. {@code endMs} is 0 while unknown (still active, or the game crashed before the end). */
    public record Info(String name, long startMs, long endMs, long bytes) {}

    /** The session files whose rows hold full items: each stores an item once and refers to it afterwards ({@link com.drtheory.companion.core.io.ItemRefs}). */
    private static final java.util.Set<String> STORES_ITEMS_ONCE = java.util.Set.of("containers.jsonl");

    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    /** What a session folder is called: the start second, and {@code -<n>} when that second was taken. */
    private static final Pattern SESSION_NAME = Pattern.compile("\\d{4}-\\d\\d-\\d\\d_\\d\\d-\\d\\d-\\d\\d(-\\d+)?");

    private static final Pattern END = Pattern.compile("\"endedAt\":(\\d+)");
    private static final Pattern START = Pattern.compile("\"startedAt\":(\\d+)");

    /** One open session: a fixed folder with lazily opened writers. */
    public static final class Session {
        private final File dir;
        private final String name;
        private final long startMs;
        private final Meta meta;
        private final LongSupplier clock;
        private final Map<String, JsonlWriter> writers = new HashMap<>();
        private boolean ended;
        private String wroteServer, wrotePlayer, wroteVersion;

        private Session(File dir, long startMs, Meta meta, LongSupplier clock) {
            this.dir = dir;
            this.name = dir.getName();
            this.startMs = startMs;
            this.meta = meta;
            this.clock = clock;
            writeMeta(0);
        }

        public String name() {
            return name;
        }

        public File dir() {
            return dir;
        }

        public synchronized boolean ended() {
            return ended;
        }

        /** The session's file, e.g. "entities.jsonl" (opened on first use, so unused files never exist). */
        public synchronized void write(String file, String json) {
            if (ended) return;
            JsonlWriter w = writers.get(file);
            if (w == null) {
                w = new JsonlWriter(new File(dir, file), STORES_ITEMS_ONCE.contains(file));
                writers.put(file, w);
            }
            w.write(json);
        }

        public synchronized void flush() {
            for (JsonlWriter w : writers.values()) w.flush();
        }

        /** Close the files and stamp the end time into session.json. */
        public synchronized void end() {
            if (ended) return;
            ended = true;
            for (JsonlWriter w : writers.values()) w.close();
            writers.clear();
            writeMeta(clock.getAsLong());
        }

        /**
         * Rewrites session.json when the server, player or mod version differ from what it holds (a session started
         * before joining a world only learns them later). {@code startedAt} stays. Cheap to call every tick.
         */
        public synchronized void refreshMeta() {
            if (ended) return;
            if (Objects.equals(wroteServer, meta.server())
                    && Objects.equals(wrotePlayer, meta.player())
                    && Objects.equals(wroteVersion, meta.modVersion())) return;
            writeMeta(0);
        }

        private void writeMeta(long endMs) {
            wroteServer = meta.server();
            wrotePlayer = meta.player();
            wroteVersion = meta.modVersion();
            Json j = Json.obj()
                    .put(Schema.KEY, SCHEMA.current())
                    .put("startedAt", startMs)
                    .put("server", wroteServer)
                    .put("player", wrotePlayer)
                    .put("modVersion", wroteVersion);
            if (endMs > 0) j.put("endedAt", endMs);
            AtomicFiles.tryWrite(new File(dir, "session.json"), j + "\n");
        }
    }

    private final File root;
    private final LongSupplier clock;
    private final Meta meta;
    private final ZoneId zone;
    private Session current;

    public DebugSessions(File root, LongSupplier clock, Meta meta, ZoneId zone) {
        this.root = root;
        this.clock = clock;
        this.meta = meta;
        this.zone = zone;
    }

    /** Folder name of a session starting at {@code ms}: {@code yyyy-MM-dd_HH-mm-ss} in the given zone. */
    public static String folderName(long ms, ZoneId zone) {
        return NAME.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zone));
    }

    /**
     * Start time of a session folder read from its name (the "-2" suffix of a same-second clash is ignored); 0 when it isn't one (the whole name must match, listing and deletion alike). Only a
     * fallback for a folder without a readable {@code session.json}: the name is local time, so another zone reads it shifted.
     */
    static long startOf(String folder, ZoneId zone) {
        if (!SESSION_NAME.matcher(folder).matches())
            return 0; // "2026-11-01_10-00-00 keep" is somebody's folder, not a session
        try {
            String base = folder.length() > 19 ? folder.substring(0, 19) : folder;
            return LocalDateTime.parse(base, NAME).atZone(zone).toInstant().toEpochMilli();
        } catch (DateTimeParseException e) {
            return 0;
        }
    }

    public synchronized Session current() {
        return current != null && !current.ended() ? current : null;
    }

    /** The running session, or a new one (new folder) when none runs. */
    public synchronized Session start() {
        Session c = current();
        if (c != null) return c;
        current = open();
        return current;
    }

    /** End the current session (no-op when none). */
    public synchronized void end() {
        if (current != null) current.end();
        current = null;
    }

    private Session open() {
        long now = clock.getAsLong();
        String base = folderName(now, zone);
        File dir = new File(root, base);
        for (int n = 2; dir.exists(); n++) dir = new File(root, base + "-" + n);
        dir.mkdirs();
        return new Session(dir, now, meta, clock);
    }

    /** Session folders, newest first. */
    public List<Info> list() {
        return listIn(root, zone);
    }

    /** The session folders directly under {@code root} ({@code debug/}, or the {@code debug/} of an outside-runs day), newest first. */
    static List<Info> listIn(File root, ZoneId zone) {
        List<Info> out = new ArrayList<>();
        File[] kids = root.listFiles(File::isDirectory);
        if (kids == null) return out;
        for (File k : kids) {
            long named = startOf(k.getName(), zone);
            if (named == 0) continue; // not a session folder, whatever it holds
            long start = startedAt(k);
            if (start == 0) start = named;
            out.add(new Info(k.getName(), start, endOf(k), sizeOf(k)));
        }
        out.sort(Comparator.comparingLong(Info::startMs)
                .reversed()
                .thenComparing(Info::name, Comparator.reverseOrder()));
        return out;
    }

    /** Delete a finished session folder; the active one is refused. Returns whether it is gone. */
    public synchronized boolean delete(String name) {
        Session c = current();
        if (c != null && c.name().equals(name)) return false;
        if (name.contains("/") || name.contains("\\") || name.startsWith(".")) return false;
        if (!SESSION_NAME.matcher(name).matches()) return false; // only what this class makes is deleted
        File dir = new File(root, name);
        if (!dir.isDirectory()) return false;
        deleteTree(dir);
        return !dir.exists();
    }

    private static long endOf(File dir) {
        return metaTime(dir, END);
    }

    /** The start stored in {@code session.json}, cut to the second like the folder name; 0 when absent. */
    private static long startedAt(File dir) {
        return metaTime(dir, START) / 1000 * 1000;
    }

    private static long metaTime(File dir, Pattern key) {
        try {
            Matcher m = key.matcher(Files.readString(new File(dir, "session.json").toPath(), StandardCharsets.UTF_8));
            return m.find() ? Long.parseLong(m.group(1)) : 0;
        } catch (IOException | NumberFormatException e) {
            return 0;
        }
    }

    /** Bytes in a file or folder; a link counts as itself, never as what it points at (a link loop is harmless); 0 when it does not exist. */
    static long sizeOf(File f) {
        long[] n = {0};
        try {
            Files.walkFileTree(f.toPath(), new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes a) {
                    if (a.isRegularFile() || a.isSymbolicLink()) n[0] += a.size();
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            // what could not be read is not counted
        }
        return n[0];
    }

    /** Deletes a folder with what is in it; a link inside it is removed, never followed. */
    private static void deleteTree(File dir) {
        try {
            Files.walkFileTree(dir.toPath(), new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                    if (e != null) throw e;
                    Files.delete(d);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            // the caller reports whether the folder is gone
        }
    }
}
