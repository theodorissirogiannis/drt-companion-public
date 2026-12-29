package com.drtheory.companion.feature.map.packs;

import com.drtheory.companion.api.v0.MapPackSource;
import com.drtheory.companion.core.diag.Diag;
import com.drtheory.companion.core.diag.Severity;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.LogTag;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import org.jspecify.annotations.Nullable;
import org.slf4j.LoggerFactory;

/** Picks the pack to load: the first source, in precedence order, that holds one. */
final class PackLoader {

    /**
     * What a load found.
     *
     * @param store the pack, or null when no source holds one
     * @param from the source it was read from, or null
     * @param failed a source that exists could not be read: the caller keeps the pack it has
     */
    record Result(@Nullable PackStore store, @Nullable MapPackSource from, boolean failed) {}

    private PackLoader() {}

    /**
     * Tries {@code sources} in order. A source that cannot be read ends the load as failed (a zip still being copied
     * must not fall through to the resources) and is reported once: {@code reported} remembers the ids already
     * reported, so a later reload of the same broken source adds nothing.
     */
    static Result load(List<MapPackSource> sources, ExecutorService io, int maxTiles, Set<Id> reported) {
        for (MapPackSource source : sources) {
            MapPackSource.Opened opened = null;
            try {
                opened = source.open();
                if (opened == null) continue;
                return new Result(PackStore.of(opened, io, maxTiles), source, false); // the store owns it now
            } catch (IOException | RuntimeException e) {
                if (opened != null) opened.close();
                report(source, e, reported);
                return new Result(null, source, true);
            }
        }
        return new Result(null, null, false);
    }

    private static void report(MapPackSource source, Exception e, Set<Id> reported) {
        if (!reported.add(source.id())) return;
        LoggerFactory.getLogger("DRT Companion map")
                .warn(LogTag.MAP + "Map pack source {} unreadable: {}", source.id(), e.toString());
        Diag.emit(
                Id.of("map"),
                Severity.WARN,
                "io",
                "pack.unreadable",
                "Map pack source {} unreadable: {}",
                e,
                source.id(),
                e.toString());
    }
}
