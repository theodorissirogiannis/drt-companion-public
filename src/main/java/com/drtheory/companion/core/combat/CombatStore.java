package com.drtheory.companion.core.combat;

import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.Workers;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * {@code combat.jsonl} in the data folder: the rows of {@link CombatRecord}, appended on one background thread (so a row never waits for
 * the disk on the game thread). A record is written again while it grows; reading keeps the last row of each id. {@link #prune} drops the
 * records that ended more than {@link #KEEP_DAYS} days ago and the superseded rows. Minecraft-free.
 */
public final class CombatStore {

    public static final String FILE = "combat.jsonl";

    /** Days a record is kept unless the player keeps them all. */
    public static final int KEEP_DAYS = 7;

    private static final ExecutorService IO =
            Workers.register("drt-combat", "combat", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-combat");
                t.setDaemon(true);
                return t;
            }));

    private CombatStore() {}

    static File file(File base) {
        return new File(base, FILE);
    }

    /** The size of the file in bytes (0 when there is none). */
    public static long sizeOnDisk(File base) {
        return file(base).length();
    }

    /** Appends a row, on the background thread. */
    public static void append(File base, JsonObject row) {
        String line = row.toString();
        IO.execute(() -> {
            try {
                Jsonl.append(file(base).toPath(), line);
            } catch (RuntimeException ignored) {
                // a row that cannot be written is only missing from the list
            }
        });
    }

    /** The records, the latest row of each id, newest first (by their end). */
    public static List<CombatRecord> load(File base) {
        Map<String, CombatRecord> byId = new LinkedHashMap<>();
        File f = file(base);
        if (!f.isFile()) return List.of();
        for (CombatRecord r : Jsonl.read(f.toPath(), CombatRecord::parse)) {
            byId.remove(r.id); // the id moves to the end: a later row replaces an earlier one
            byId.put(r.id, r);
        }
        List<CombatRecord> out = new ArrayList<>(byId.values());
        out.sort(Comparator.comparingLong((CombatRecord r) -> r.end).reversed());
        return out;
    }

    /** Deletes the records that ended before {@code cutoffMs} and the rows an id's later row replaced, on the background thread. */
    public static Future<?> prune(File base, long cutoffMs) {
        return IO.submit(() -> Jsonl.rewrite(file(base), lines -> {
            Map<String, String> last = new LinkedHashMap<>();
            for (String line : lines) {
                JsonObject o = Jsonl.object(line);
                CombatRecord r = o == null ? null : CombatRecord.parse(o);
                if (r == null) continue; // a row that is not a record (or cut off) goes
                if (r.end < cutoffMs) {
                    last.remove(r.id);
                    continue;
                }
                last.remove(r.id);
                last.put(r.id, line);
            }
            return new ArrayList<>(last.values());
        }));
    }

    /** Deletes the rows of one record, on the background thread. */
    public static Future<?> delete(File base, String id) {
        return IO.submit(() -> Jsonl.rewrite(file(base), lines -> {
            List<String> keep = new ArrayList<>();
            for (String line : lines) {
                JsonObject o = Jsonl.object(line);
                CombatRecord r = o == null ? null : CombatRecord.parse(o);
                if (r == null || !r.id.equals(id)) keep.add(line);
            }
            return keep;
        }));
    }

    /** Deletes the records of one play session (every kind), on the background thread. */
    public static Future<?> deleteSession(File base, long session) {
        return IO.submit(() -> Jsonl.rewrite(file(base), lines -> {
            List<String> keep = new ArrayList<>();
            for (String line : lines) {
                JsonObject o = Jsonl.object(line);
                CombatRecord r = o == null ? null : CombatRecord.parse(o);
                if (r == null || r.session != session) keep.add(line);
            }
            return keep;
        }));
    }

    /** Deletes the file, on the background thread. */
    public static Future<?> clear(File base) {
        return IO.submit(() -> file(base).delete());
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
