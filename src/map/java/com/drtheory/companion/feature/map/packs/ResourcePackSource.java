package com.drtheory.companion.feature.map.packs;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * A pack read from the game's resources: every file under {@code assets/drtcompanion/mappack/} of the "DRT Companion Map" mod jar
 * (mod id {@value #MAP_MOD_ID}, a data-only mod). Files of any other source (a resource pack, also one a server sends, or another
 * mod) are ignored, so files of two sources never mix. The entries are listed once, when the resources reload; each file is read
 * lazily through its {@link Resource}. Nothing is held open, so {@link #close} has nothing to release.
 */
final class ResourcePackSource implements PackSource {

    /** The one mod a pack is read from. */
    static final String MAP_MOD_ID = "drtcompanionmap";

    static final String NAMESPACE = "drtcompanion";
    static final String ROOT = "mappack";
    private static final String PREFIX = ROOT + "/";

    private final Map<String, Resource> files = new HashMap<>();

    ResourcePackSource(ResourceManager rm) {
        rm.listResources(ROOT, id -> id.getNamespace().equals(NAMESPACE)).forEach((id, res) -> {
            if (!fromMapJar(res.sourcePackId())) return;
            String path = id.getPath();
            if (path.startsWith(PREFIX)) files.put(path.substring(PREFIX.length()), res);
        });
    }

    /** Whether a resource whose source pack has this id comes from the Map jar (a mod's built-in pack is named by its mod id). */
    static boolean fromMapJar(String sourcePackId) {
        return MAP_MOD_ID.equals(sourcePackId) || sourcePackId.startsWith(MAP_MOD_ID + ":");
    }

    @Override
    public List<String> names() {
        return new ArrayList<>(files.keySet());
    }

    @Override
    public byte[] read(String name) throws IOException {
        Resource r = files.get(name);
        if (r == null) return null;
        try (InputStream in = r.open()) {
            return in.readAllBytes();
        }
    }

    @Override
    public void close() {
        // nothing is held open
    }
}
