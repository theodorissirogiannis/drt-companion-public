package com.drtheory.companion.core.io;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.zip.GZIPInputStream;

/**
 * The one way the mod reads and appends JSON-lines files (UTF-8).
 *
 * <p>Reading never throws for what is in the file: a byte that is not UTF-8 reads as U+FFFD, and a line that is not a JSON object
 * (a line cut off by a crash, say) is skipped, so one damaged row never empties the list. Appending goes through one lock per file,
 * so two writers on one file never split each other's rows, and a file whose last line was cut off gets its newline first, so the
 * next row starts on its own line.
 */
public final class Jsonl {

    private static final ConcurrentMap<Path, Object> LOCKS = new ConcurrentHashMap<>();

    /** The monitor every append to {@code file} holds; one per file, however many writers it has. */
    public static Object lockFor(Path file) {
        return LOCKS.computeIfAbsent(file.toAbsolutePath().normalize(), p -> new Object());
    }

    /** The object a line holds, or null when it is blank, cut off or not an object. Never throws. */
    public static JsonObject object(String line) {
        try {
            JsonElement e = JsonParser.parseString(line);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The lines of the file as they are (blank ones too); empty when there is none. A read failure is logged and the lines read so far are kept. */
    public static List<String> lines(Path file) {
        List<String> out = new ArrayList<>();
        each(file, out::add);
        return out;
    }

    /** The lines of the file as they are; empty when there is none. Unlike {@link #lines}, a malformed byte or a read failure throws, so a caller that must not lose a row can refuse to go on. */
    public static List<String> linesStrict(Path file) throws IOException {
        List<String> out = new ArrayList<>();
        eachStrict(file, out::add, true);
        return out;
    }

    /**
     * Hands each line of the file to {@code line}, one at a time; a read failure is logged once and the lines before it were handed over.
     * A line {@code line} throws a {@link RuntimeException} on is skipped (logged once for the file), so one row that does not fit never
     * stops the rows after it.
     */
    public static void each(Path file, Consumer<String> line) {
        try {
            eachStrict(
                    file,
                    s -> {
                        try {
                            line.accept(s);
                        } catch (RuntimeException e) {
                            Failures.skipped(file.toAbsolutePath() + ": a row that cannot be read", e);
                        }
                    },
                    false);
        } catch (IOException e) {
            Failures.io(file, e);
        }
    }

    /** With {@code strict}, a malformed byte throws a CharacterCodingException; otherwise it reads as U+FFFD. */
    private static void eachStrict(Path file, Consumer<String> line, boolean strict) throws IOException {
        Path src = source(file);
        if (src == null) return;
        CharsetDecoder dec = StandardCharsets.UTF_8.newDecoder();
        if (!strict) dec.onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
        try (BufferedReader in = new BufferedReader(new InputStreamReader(open(src), dec))) {
            for (String s; (s = in.readLine()) != null; ) line.accept(s);
        }
    }

    /** The bytes of a log, decompressed when it is a {@code .gz}. */
    public static InputStream open(Path src) throws IOException {
        InputStream raw = Files.newInputStream(src);
        if (!isGzip(src)) return raw;
        try {
            return new GZIPInputStream(raw, 1 << 16);
        } catch (IOException | RuntimeException e) {
            raw.close();
            throw e;
        }
    }

    /** The extension of a closed log that was compressed ({@code entities.jsonl.gz}, see {@link LogCompress}). */
    public static final String GZ = ".gz";

    private static boolean isGzip(Path p) {
        return p.getFileName().toString().endsWith(GZ);
    }

    /**
     * The file a reader of {@code file} opens: {@code file} itself, else {@code file + ".gz"} (the log after it was compressed), else null. A path that already
     * ends in {@code .gz} is itself. So a reader that names {@code entities.jsonl} keeps working after the file was compressed.
     */
    public static Path source(Path file) {
        if (Files.isRegularFile(file)) return file;
        if (isGzip(file)) return null;
        Path gz = file.resolveSibling(file.getFileName() + GZ);
        return Files.isRegularFile(gz) ? gz : null;
    }

    /** Whether {@code file} exists as it is or compressed. */
    public static boolean exists(Path file) {
        return source(file) != null;
    }

    /** The rows of the file with item references resolved ({@link ItemRefs}), for the files that store items by reference. */
    public static List<JsonObject> readResolved(Path file) {
        ItemRefs.Resolver r = new ItemRefs.Resolver();
        List<JsonObject> out = new ArrayList<>();
        each(file, line -> {
            JsonObject o = object(line);
            if (o != null) out.add(r.resolve(o));
        });
        return out;
    }

    /**
     * Replaces the file with the lines {@code edit} makes of its lines (atomically, holding {@link #lockFor} so no append lands in between). A file that cannot be read whole is left as it
     * is (logged once), so an edit never cuts a log short; this includes a file with a malformed byte, which is never rewritten with U+FFFD in its place (reading for display stays lenient). Nothing is done
     * when there is no file, and a file whose lines {@code edit} leaves as they are is not written.
     */
    public static void rewrite(File file, UnaryOperator<List<String>> edit) {
        Path p = file.toPath();
        synchronized (lockFor(p)) { // an append cannot land between the read and the write, and be lost
            if (!Files.isRegularFile(p)) return; // a compressed log is closed: it is not edited
            List<String> lines = new ArrayList<>();
            try {
                eachStrict(p, lines::add, true);
            } catch (IOException e) {
                Failures.io(p, e);
                return;
            }
            List<String> edited = edit.apply(new ArrayList<>(lines));
            if (edited.equals(lines)) return; // nothing changed: the file is not rewritten
            AtomicFiles.tryWriteLines(file, edited);
        }
    }

    /** The rows of the lines: {@code row} turns each object into a row, or null to leave it out; a line it throws on is skipped. */
    public static <T> List<T> parse(Iterable<String> lines, Function<JsonObject, T> row) {
        List<T> out = new ArrayList<>();
        for (String line : lines) {
            JsonObject o = object(line);
            if (o == null) continue;
            try {
                T r = row.apply(o);
                if (r != null) out.add(r);
            } catch (RuntimeException e) {
                // a row that does not fit its type is skipped, like a cut-off one
            }
        }
        return out;
    }

    /** The rows of the file, see {@link #parse}. */
    public static <T> List<T> read(Path file, Function<JsonObject, T> row) {
        return parse(lines(file), row);
    }

    /** The objects of the file's lines, in file order. */
    public static List<JsonObject> read(Path file) {
        return read(file, o -> o);
    }

    /** Appends one row (a newline is added). */
    public static void append(Path file, String row) {
        append(file, List.of(row));
    }

    /** Appends the rows in one write; a failure is logged once ({@link Failures#io}) and dropped rows are not retried. */
    public static void append(Path file, Iterable<String> rows) {
        if (Failures.paused()) return;
        StringBuilder b = new StringBuilder();
        for (String r : rows) b.append(r).append('\n');
        synchronized (lockFor(file)) {
            try {
                appendBytes(file, b.toString().getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                Failures.io(file, e);
            }
        }
    }

    /** Appends whole rows in one write, after a newline when the file ends without one; the caller holds {@link #lockFor}. */
    public static void appendBytes(Path file, byte[] rows) throws IOException {
        byte[] out = rows;
        if (!endsLine(file)) {
            byte[] sep = System.lineSeparator().getBytes(StandardCharsets.UTF_8);
            out = new byte[sep.length + rows.length];
            System.arraycopy(sep, 0, out, 0, sep.length);
            System.arraycopy(rows, 0, out, sep.length, rows.length);
        }
        Path parent = file.getParent();
        if (parent != null) Files.createDirectories(parent); // a module's folder exists from its first write
        Files.write(file, out, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** False when the file has bytes and the last one is not a newline: its last line was cut off. */
    static boolean endsLine(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return true;
        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.READ)) {
            long size = ch.size();
            if (size == 0) return true;
            ByteBuffer b = ByteBuffer.allocate(1);
            ch.read(b, size - 1);
            return b.get(0) == '\n';
        }
    }

    private Jsonl() {}
}
