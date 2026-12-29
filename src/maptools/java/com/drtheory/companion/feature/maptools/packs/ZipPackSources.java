package com.drtheory.companion.feature.maptools.packs;

import com.drtheory.companion.api.v0.MapPackSource;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.packs.api.MapPacks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import java.util.zip.ZipFile;
import org.jspecify.annotations.Nullable;

/**
 * The map pack in the config folder ({@code drt-map-pack.zip}), which only the maptools dev jar reads: a pack source ahead of the Map
 * jar's resources, and a watcher that loads the pack again when the file is dropped in or replaced.
 */
public final class ZipPackSources {

    private static final long PACK_WATCH_MS = 2000L;

    private static long packStamp, packSeen, lastPackCheck;

    private static boolean started;

    private ZipPackSources() {}

    /** At registration: the zip source ({@link #tick} is called from the module's tick). */
    public static void register(ModuleContext ctx) {
        ctx.mapPacks().source(MapPacks.ZIP_ORDER, zip(MapPacks::zipPath));
    }

    /** {@code <config dir>/drt-map-pack.zip}: absent is "no pack", a file that is not a readable zip throws. */
    static MapPackSource zip(Supplier<Path> file) {
        return new MapPackSource() {
            @Override
            public Id id() {
                return MapPacks.ZIP_ID;
            }

            @Override
            public @Nullable Opened open() throws IOException {
                Path f = file.get();
                if (f == null || !Files.isRegularFile(f)) return null;
                return new ZipPackSource(new ZipFile(f.toFile()));
            }
        };
    }

    /** Every tick: the watcher. */
    public static void tick() {
        watch(System.currentTimeMillis());
    }

    /** The pack file's size and modified time as one number (0 = no file). */
    static long stampOf(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.getLastModifiedTime(file).toMillis() * 31 + Files.size(file) : 0;
        } catch (IOException e) {
            return 0;
        }
    }

    /**
     * Reloads the pack when the file changed (dropped in by a player, or replaced): checked every {@value #PACK_WATCH_MS} ms, and only
     * once the file has stayed the same for two checks, so a copy in progress is not read half-written.
     */
    private static void watch(long now) {
        if (now - lastPackCheck < PACK_WATCH_MS) return;
        lastPackCheck = now;
        long stamp = stampOf(MapPacks.zipPath());
        if (!started) { // the file present at start was loaded with the pack
            started = true;
            packStamp = stamp;
            packSeen = stamp;
            return;
        }
        if (stamp == packStamp) {
            packSeen = stamp;
            return;
        }
        if (stamp != packSeen) {
            packSeen = stamp;
            return;
        } // changed since the last check: wait for it to settle
        packStamp = stamp;
        MapPacks.reload();
    }
}
