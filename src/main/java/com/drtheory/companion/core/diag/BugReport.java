package com.drtheory.companion.core.diag;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;

/**
 * The local bug-report bundle: a zip the player saves and sends themselves. Nothing is uploaded. The files are built in memory
 * ({@link #build}), shown in a preview exactly as they will be written, and scrubbed before they exist: the own name is
 * {@code <self>}, other players {@code <player#n>}, addresses {@code <ip>}, UUIDs {@code <uuid#n>}, the server address
 * {@code <server>}, home folders {@code ~}. Chat is left out unless the player ticks "include chat"; then it is scrubbed too.
 */
public final class BugReport {

    /** The most characters of the clipboard summary (fits one Discord message). */
    public static final int SUMMARY_MAX = 1_800;

    /** How many reports are kept; older ones are deleted when a new one is saved. */
    public static final int KEEP = 5;

    /** What replaces the server address. */
    public static final String SERVER = "<server>";

    private static final int TOP_PERF = 5, TOP_FILE = 10, TOP_COPY = 3, LINES_COPY = 12;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private BugReport() {}

    /**
     * What the app knows and the core does not: all text, nothing live.
     *
     * @param facts labelled facts in order (mod, api, game, loader, Fabric API, Java, OS, jar shape ...)
     * @param modules one line per module ({@code hud: active})
     * @param issues one line per open issue
     * @param config the config file's text, or null
     * @param debugTail the last lines of the last debug session, or an empty list (the Debug module is absent)
     * @param chat the recent chat lines, asked only when chat is included
     * @param hosts the server address(es) to hide
     */
    public record Input(
            Map<String, String> facts,
            List<String> modules,
            List<String> issues,
            @Nullable String config,
            Supplier<List<String>> debugTail,
            Supplier<List<String>> chat,
            List<String> hosts) {}

    /** The files of one bundle (name to text) and the short summary for the clipboard. */
    public record Bundle(Map<String, String> files, String summary, boolean includesChat) {

        /** Everything the zip will hold, as the player reads it before saving. */
        public String preview() {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> f : files.entrySet())
                sb.append("=== ")
                        .append(f.getKey())
                        .append(" ===\n")
                        .append(f.getValue())
                        .append("\n\n");
            return sb.toString();
        }
    }

    /** Builds the bundle from {@code diag}'s rings and {@code in}, with a fresh redactor so tokens start at 1. */
    public static Bundle build(Diag diag, Input in, boolean includeChat) {
        Redactor r = diag.redactor().forBundle(includeChat);
        Cleaner c = new Cleaner(r, in.hosts());
        Map<String, String> files = new LinkedHashMap<>();
        Map<String, Integer> top = diag.fingerprintCounts();
        files.put("summary.txt", summary(diag, in, c, top, TOP_FILE, Integer.MAX_VALUE));
        files.put("events.jsonl", events(diag, r, c, includeChat));
        if (in.config() != null) files.put("config.json", config(in.config(), c));
        List<String> tail = in.debugTail().get();
        if (!tail.isEmpty()) files.put("debug-tail.txt", lines(tail, c::clean));
        if (includeChat) files.put("chat.txt", lines(in.chat().get(), s -> c.clean(r.chat(s))));
        String copy = summary(diag, in, c, top, TOP_COPY, LINES_COPY);
        if (copy.length() > SUMMARY_MAX) copy = copy.substring(0, SUMMARY_MAX - 3) + "...";
        return new Bundle(files, copy, includeChat);
    }

    /** Writes {@code b} as {@code report-<stamp>.zip} in {@code dir}, then keeps the newest {@link #KEEP}; returns the zip. */
    public static Path write(Bundle b, Path dir, long nowMs) throws IOException {
        Files.createDirectories(dir);
        String stamp = STAMP.format(Instant.ofEpochMilli(nowMs));
        Path zip = dir.resolve("report-" + stamp + ".zip");
        for (int n = 2; Files.exists(zip); n++) zip = dir.resolve("report-" + stamp + "-" + n + ".zip");
        Path tmp = dir.resolve(zip.getFileName() + ".tmp");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(tmp))) {
            for (Map.Entry<String, String> f : b.files().entrySet()) {
                out.putNextEntry(new ZipEntry(f.getKey()));
                out.write(f.getValue().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        Files.move(tmp, zip);
        prune(dir);
        return zip;
    }

    /** Deletes all but the newest {@link #KEEP} reports of {@code dir}. */
    static void prune(Path dir) throws IOException {
        List<Path> zips;
        try (Stream<Path> s = Files.list(dir)) {
            zips = s.filter(p -> p.getFileName().toString().matches("report-.*\\.zip"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString())
                            .reversed())
                    .toList();
        }
        for (int i = KEEP; i < zips.size(); i++) Files.deleteIfExists(zips.get(i));
    }

    private static String summary(Diag diag, Input in, Cleaner c, Map<String, Integer> top, int topN, int maxLines) {
        List<String> out = new ArrayList<>();
        out.add("DRT Companion bug report");
        in.facts().forEach((k, v) -> out.add(k + ": " + c.clean(v)));
        out.add("launch: " + diag.ids().launch());
        String session = diag.ids().session();
        out.add("session: " + (session == null ? "none" : session));
        section(out, "modules", in.modules(), c, maxLines);
        section(out, "issues", in.issues(), c, maxLines);
        List<String> fp = top.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue()
                        .reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(topN)
                .map(e -> e.getKey() + " x" + e.getValue())
                .toList();
        section(out, "top failures", fp, c, Integer.MAX_VALUE);
        List<String> perf = Perf.top(TOP_PERF, true).stream()
                .map(r -> r.key().label() + " p95 " + Math.round(r.p95Ms() * 100) / 100.0 + " ms x" + r.calls())
                .toList();
        if (!perf.isEmpty()) section(out, "slowest contributions (p95)", perf, c, Integer.MAX_VALUE);
        return String.join("\n", out) + "\n";
    }

    private static void section(List<String> out, String head, List<String> items, Cleaner c, int max) {
        out.add(head + ":");
        if (items.isEmpty()) out.add("  none");
        for (int i = 0; i < items.size() && i < max; i++) out.add("  " + c.clean(items.get(i)));
        if (items.size() > max) out.add("  ... " + (items.size() - max) + " more");
    }

    private static String events(Diag diag, Redactor r, Cleaner c, boolean includeChat) {
        List<DiagEvent> all = new ArrayList<>(diag.recent());
        for (DiagEvent e : diag.recentErrors()) if (!all.contains(e)) all.add(e);
        all.sort(Comparator.comparingLong(DiagEvent::ts));
        StringBuilder sb = new StringBuilder();
        for (DiagEvent e : all) {
            JsonObject o = e.toJson(r);
            if ("chat".equals(e.kind()) && !includeChat) {
                o.addProperty("msg", Redactor.CHAT_OMITTED);
                JsonArray a = new JsonArray();
                for (int i = 0; i < e.args().size(); i++) a.add(Redactor.CHAT_OMITTED);
                o.add("args", a);
            }
            sb.append(c.clean(GSON.toJson(o))).append('\n');
        }
        return sb.toString();
    }

    private static String config(String text, Cleaner c) {
        try {
            return GSON.toJson(scrubStrings(JsonParser.parseString(text), c)) + "\n";
        } catch (RuntimeException e) {
            return "<the config could not be read>\n";
        }
    }

    private static JsonElement scrubStrings(JsonElement e, Cleaner c) {
        if (e.isJsonObject()) {
            JsonObject o = new JsonObject();
            e.getAsJsonObject().entrySet().forEach(k -> o.add(c.clean(k.getKey()), scrubStrings(k.getValue(), c)));
            return o;
        }
        if (e.isJsonArray()) {
            JsonArray a = new JsonArray();
            e.getAsJsonArray().forEach(x -> a.add(scrubStrings(x, c)));
            return a;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString())
            return new com.google.gson.JsonPrimitive(c.clean(e.getAsString()));
        return e;
    }

    private static String lines(List<String> in, java.util.function.UnaryOperator<String> f) {
        return in.stream().map(f).collect(Collectors.joining("\n")) + "\n";
    }

    /** The server address first (a name and a port as one), then the redactor. */
    private record Cleaner(Redactor r, List<String> hosts) {
        String clean(String s) {
            String t = s;
            for (String h : hosts) {
                if (h == null || h.isBlank()) continue;
                t = t.replaceAll("(?i)" + java.util.regex.Pattern.quote(h) + "(:\\d{1,5})?", SERVER);
            }
            return r.scrub(t);
        }
    }
}
