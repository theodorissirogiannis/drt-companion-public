package com.drtheory.companion.feature.map;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The captures on disk: {@code <root>/<world>/<yyyy-MM-dd_HH-mm-ss>/} with {@code tiles/}, {@code capture.json} (only once
 * finished) and {@code observations/} (copied at Finish). Names sort in time order, so newest = last by name. Small
 * directory listings, main thread.
 */
public final class CaptureIndex {

    /** One capture folder; {@code meta} is null while it has no (readable) capture.json, i.e. never finished. */
    public record Info(String world, String name, Path dir, CaptureMeta meta) {
        /** The tile root: tiles of this capture are {@code tiles/<world>/<layer>/r.x.z.png}. */
        public Path tilesDir() {
            return dir.resolve(TILES);
        }
    }

    public static final String TILES = "tiles", META = "capture.json", OBSERVATIONS = "observations";

    /** The captures of a world, newest first (folders without a tiles directory are not captures). */
    public static List<Info> list(Path root, String world) {
        List<Info> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(root.resolve(world))) {
            for (Path p : ds) {
                if (!Files.isDirectory(p.resolve(TILES))) continue;
                out.add(new Info(world, p.getFileName().toString(), p, readMeta(p.resolve(META))));
            }
        } catch (IOException | RuntimeException ignored) {
            // no folder: no captures
        }
        out.sort(Comparator.comparing(Info::name).reversed());
        return out;
    }

    public static Info newest(Path root, String world) {
        List<Info> l = list(root, world);
        return l.isEmpty() ? null : l.get(0);
    }

    private static CaptureMeta readMeta(Path f) {
        try {
            return Files.isRegularFile(f) ? CaptureMeta.fromJson(Files.readString(f, StandardCharsets.UTF_8)) : null;
        } catch (IOException e) {
            return null;
        }
    }

    private CaptureIndex() {}
}
