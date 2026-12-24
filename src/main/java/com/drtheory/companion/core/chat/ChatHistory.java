package com.drtheory.companion.core.chat;

import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.RowUpcasters;
import com.drtheory.companion.core.io.Workers;
import com.google.gson.JsonObject;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The main chat and the guild, party and messages sections kept between relogs: one JSONL file per local day, {@code <yyyy-mm-dd>.jsonl} in the {@code chat/} folder of the data
 * folder (its own top-level folder), a row {@code {"v":1,"t":<epoch ms>,"ch":"main"|"guild"|"party"|"messages","raw":"<§-coded text>","item":"<SNBT>"?}} ({@code item} is the hover item
 * a guild, party or messages line carries). The EXP, DMG and DRT sections are not kept. Appends and deletions run on one background thread, so chat
 * arriving on the game thread never waits for the disk; they run in the order they were asked. Days older than {@link #KEEP_DAYS}
 * are deleted by {@link #prune} unless the player keeps the chat until they clear it. Minecraft-free.
 */
public final class ChatHistory {

    public static final String EXT = ".jsonl";
    public static final String MAIN = "main", GUILD = "guild", PARTY = "party", MESSAGES = "messages";

    /** Days of history kept unless the player keeps it all. */
    public static final int KEEP_DAYS = 7;

    /** The row version; the rows have had no other. */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 1, 1, 1, List.of());

    /** One kept line. */
    public record Entry(
            long t, String channel, String raw, @Nullable String item) {}

    private static final ExecutorService IO =
            Workers.register("drt-chat-history", "chat", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-chat-history");
                t.setDaemon(true);
                return t;
            }));

    private ChatHistory() {}

    /** The history folder: {@code base} is {@code DataDirs.of(DataLayout.CHAT)}. */
    static File dir(File base) {
        return base;
    }

    /** The file of the local day of {@code epochMs}. */
    static Path file(File base, long epochMs, ZoneId zone) {
        return dir(base)
                .toPath()
                .resolve(Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate() + EXT);
    }

    static String render(Entry e) {
        JsonObject o = new JsonObject();
        o.addProperty("v", ROWS.current());
        o.addProperty("t", e.t());
        o.addProperty("ch", e.channel());
        o.addProperty("raw", e.raw());
        if (e.item() != null && !e.item().isEmpty()) o.addProperty("item", e.item());
        return o.toString();
    }

    static @Nullable Entry parse(JsonObject row) {
        JsonObject o = ROWS.current(row);
        if (!o.has("t") || !o.has("ch") || !o.has("raw")) return null;
        try {
            String item =
                    o.has("item") && !o.get("item").isJsonNull() ? o.get("item").getAsString() : null;
            return new Entry(
                    o.get("t").getAsLong(),
                    o.get("ch").getAsString(),
                    o.get("raw").getAsString(),
                    item);
        } catch (RuntimeException notTheRightTypes) {
            return null;
        }
    }

    /** Appends a line to its day's file, on the background thread. */
    public static void append(File base, Entry e, ZoneId zone) {
        String row = render(e);
        IO.execute(() -> {
            try {
                Path f = file(base, e.t(), zone);
                Files.createDirectories(f.getParent());
                Jsonl.append(f, row);
            } catch (IOException | RuntimeException ignored) {
                // a line that cannot be written is only missing from the history
            }
        });
    }

    /**
     * The newest {@code max} lines of a channel, oldest first, read from the day files newest day first (older days are not opened once
     * there are enough lines). Files whose name is not a date, and rows that do not parse, are skipped.
     */
    public static List<Entry> load(File base, String channel, int max) {
        Deque<Entry> out = new ArrayDeque<>();
        for (Path f : dayFiles(base, true)) {
            List<Entry> day = new ArrayList<>();
            Jsonl.each(f, line -> {
                JsonObject o = Jsonl.object(line);
                Entry e = o == null ? null : parse(o);
                if (e != null && channel.equals(e.channel())) day.add(e);
            });
            day.sort(Comparator.comparingLong(Entry::t));
            for (int i = day.size() - 1; i >= 0 && out.size() < max; i--) out.addFirst(day.get(i));
            if (out.size() >= max) break;
        }
        return new ArrayList<>(out);
    }

    /** The day files, newest day first or oldest first; a file whose name is not {@code <date>.jsonl} is left out. */
    static List<Path> dayFiles(File base, boolean newestFirst) {
        File d = dir(base);
        if (!d.isDirectory()) return List.of();
        List<Path> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(d.toPath())) {
            s.filter(p -> dayOf(p) != null).forEach(out::add);
        } catch (IOException e) {
            return List.of();
        }
        out.sort(Comparator.comparing(ChatHistory::dayOf));
        if (newestFirst) java.util.Collections.reverse(out);
        return out;
    }

    static @Nullable LocalDate dayOf(Path file) {
        String n = file.getFileName().toString();
        if (!n.endsWith(EXT)) return null;
        try {
            return LocalDate.parse(n.substring(0, n.length() - EXT.length()));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Deletes the day files older than {@code keepDays} days before {@code today} (the file of the day {@code keepDays} ago stays), on the
     * background thread. Returns the future of the deletion.
     */
    public static Future<?> prune(File base, LocalDate today, int keepDays) {
        return IO.submit(() -> {
            LocalDate oldest = today.minusDays(keepDays);
            for (Path f : dayFiles(base, false)) {
                LocalDate day = dayOf(f);
                if (day != null && day.isBefore(oldest)) deleteQuietly(f);
            }
        });
    }

    /** Deletes every day file, on the background thread (lines appended after this call are kept). */
    public static Future<?> clear(File base) {
        return IO.submit(() -> {
            for (Path f : dayFiles(base, false)) deleteQuietly(f);
        });
    }

    private static void deleteQuietly(Path f) {
        try {
            Files.deleteIfExists(f);
        } catch (IOException ignored) {
            // kept: the next prune or clear tries again
        }
    }

    /** Waits (up to 10 s) until everything asked so far is on disk (the tests and the game's exit). */
    public static void await() {
        try {
            IO.submit(() -> {}).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException ignored) {
            // nothing more to wait for
        }
    }
}
