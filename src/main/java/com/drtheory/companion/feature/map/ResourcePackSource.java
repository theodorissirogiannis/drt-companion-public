package com.drtheory.companion.feature.map;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * A pack read from the game's resources: every file under {@code assets/drtcompanion/mappack/} of any loaded resource pack or mod jar
 * (the "DRT Companion Map" download is a data-only mod). The entries are listed once, when the resources reload; each file is read
 * lazily through its {@link Resource}. Nothing is held open, so {@link #close} has nothing to release.
 */
final class ResourcePackSource implements PackSource {

    static final String NAMESPACE = "drtcompanion";
    static final String ROOT = "mappack";
    private static final String PREFIX = ROOT + "/";

    private final Map<String, Resource> files = new HashMap<>();

    ResourcePackSource(ResourceManager rm) {
        rm.listResources(ROOT, id -> id.getNamespace().equals(NAMESPACE)).forEach((id, res) -> {
            String path = id.getPath();
            if (path.startsWith(PREFIX)) files.put(path.substring(PREFIX.length()), res);
        });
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
